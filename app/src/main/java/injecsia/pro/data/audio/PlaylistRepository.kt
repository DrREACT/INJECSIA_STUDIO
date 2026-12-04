package injecsia.pro.data.audio

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaylistImportReport
import injecsia.pro.core.model.PlaylistTrackEntry
import injecsia.pro.core.model.SmartConditionField
import injecsia.pro.core.model.SmartPlaylistCombinator
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.SmartPlaylistLimit
import injecsia.pro.core.model.SmartPlaylistRule
import injecsia.pro.core.model.SmartSortOrder
import injecsia.pro.core.model.UserPlaylist
import injecsia.pro.data.local.PlaylistDao
import injecsia.pro.data.local.PlaylistEntity
import injecsia.pro.data.local.PlaylistTrackEntity
import injecsia.pro.data.local.SmartPlaylistDao
import injecsia.pro.data.local.SmartPlaylistEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale

class PlaylistRepository(
    context: Context,
    private val playlistDao: PlaylistDao,
    private val smartPlaylistDao: SmartPlaylistDao,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val collectionRepository: MusicCollectionRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val playlists: StateFlow<List<UserPlaylist>> = combine(
        playlistDao.observeAllPlaylists(),
        playlistDao.observeAllPlaylistTracks(),
        mediaLibraryRepository.allTracks,
    ) { entities, allEntries, libraryTracks ->
        val trackMap = libraryTracks.associateBy { it.contentUri }
        val entriesByPlaylist = allEntries.groupBy { it.playlistId }
        entities.map { entity ->
            val items = entriesByPlaylist[entity.id].orEmpty()
            var unavailable = 0
            var totalDur = 0L
            var firstAvailableUri: String? = null
            for (item in items) {
                val resolved = trackMap[item.trackUri]
                if (resolved == null) {
                    unavailable++
                    totalDur += item.durationMillisSnapshot.coerceAtLeast(0L)
                } else {
                    if (firstAvailableUri == null) firstAvailableUri = resolved.contentUri
                    totalDur += resolved.durationMillis.coerceAtLeast(0L)
                }
            }
            UserPlaylist(
                id = entity.id,
                name = entity.name,
                description = entity.description,
                coverUri = entity.coverUri ?: firstAvailableUri,
                allowDuplicates = entity.allowDuplicates,
                trackCount = items.size,
                totalDurationMillis = totalDur,
                unavailableCount = unavailable,
                createdAtMillis = entity.createdAtMillis,
                updatedAtMillis = entity.updatedAtMillis,
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val smartPlaylists: StateFlow<List<SmartPlaylistDefinition>> =
        smartPlaylistDao.observeAllSmartPlaylists()
            .map { list -> list.map(::toSmartDomain) }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun observePlaylist(playlistId: Long): Flow<UserPlaylist?> {
        return playlists.map { list -> list.firstOrNull { it.id == playlistId } }
    }

    fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistTrackEntry>> {
        return combine(
            playlistDao.observeTracksForPlaylist(playlistId),
            mediaLibraryRepository.allTracks,
        ) { entries, libraryTracks ->
            val trackMap = libraryTracks.associateBy { it.contentUri }
            entries.map { row ->
                val resolved = trackMap[row.trackUri]
                PlaylistTrackEntry(
                    entryId = row.id,
                    playlistId = row.playlistId,
                    position = row.position,
                    trackUri = row.trackUri,
                    track = resolved,
                    titleSnapshot = resolved?.title ?: row.titleSnapshot,
                    artistSnapshot = resolved?.artist ?: row.artistSnapshot,
                    albumSnapshot = resolved?.album ?: row.albumSnapshot,
                    durationMillisSnapshot = resolved?.durationMillis ?: row.durationMillisSnapshot,
                    displayNameSnapshot = resolved?.displayName ?: row.displayNameSnapshot,
                    isAvailable = resolved != null,
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    fun observeSmartPlaylist(smartPlaylistId: Long): Flow<SmartPlaylistDefinition?> {
        return smartPlaylists.map { list -> list.firstOrNull { it.id == smartPlaylistId } }
    }

    fun observeSmartPlaylistTracks(smartPlaylistId: Long): Flow<List<AudioTrack>> {
        return combine(
            observeSmartPlaylist(smartPlaylistId),
            mediaLibraryRepository.allTracks,
            collectionRepository.favoriteUris,
            collectionRepository.trackStatsByUri,
            collectionRepository.ratingsByUri,
        ) { def, tracks, favs, stats, ratings ->
            if (def == null) {
                emptyList()
            } else {
                SmartPlaylistEvaluator.evaluate(
                    definition = def,
                    tracks = tracks,
                    favorites = favs,
                    statsMap = stats,
                    ratingsMap = ratings,
                )
            }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        allowDuplicates: Boolean = false,
        initialTracks: List<AudioTrack> = emptyList(),
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim().ifBlank { "Yeni Playlist" },
                description = description.trim(),
                coverUri = initialTracks.firstOrNull()?.contentUri,
                allowDuplicates = allowDuplicates,
                createdAtMillis = now,
                updatedAtMillis = now,
            ),
        )
        if (initialTracks.isNotEmpty()) {
            val entities = initialTracks.mapIndexed { idx, track ->
                track.toPlaylistTrackEntity(playlistId = id, position = idx, nowMillis = now)
            }
            playlistDao.appendTracksToPlaylist(id, entities, allowDuplicates, now)
        }
        id
    }

    fun updatePlaylistDetails(
        playlistId: Long,
        name: String,
        description: String,
        allowDuplicates: Boolean,
    ) {
        scope.launch {
            val existing = playlistDao.getPlaylistById(playlistId) ?: return@launch
            playlistDao.updatePlaylist(
                existing.copy(
                    name = name.trim().ifBlank { existing.name },
                    description = description.trim(),
                    allowDuplicates = allowDuplicates,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun setPlaylistCover(playlistId: Long, coverUri: String?) {
        scope.launch {
            val existing = playlistDao.getPlaylistById(playlistId) ?: return@launch
            playlistDao.updatePlaylist(
                existing.copy(
                    coverUri = coverUri,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch {
            playlistDao.deletePlaylist(playlistId)
        }
    }

    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<AudioTrack>): Int =
        withContext(Dispatchers.IO) {
            if (tracks.isEmpty()) return@withContext 0
            val playlist = playlistDao.getPlaylistById(playlistId) ?: return@withContext 0
            val now = System.currentTimeMillis()
            val entities = tracks.mapIndexed { idx, track ->
                track.toPlaylistTrackEntity(playlistId = playlistId, position = idx, nowMillis = now)
            }
            playlistDao.appendTracksToPlaylist(
                playlistId = playlistId,
                entries = entities,
                allowDuplicates = playlist.allowDuplicates,
                nowMillis = now,
            )
        }

    fun removeEntryFromPlaylist(playlistId: Long, entryId: Long) {
        scope.launch {
            playlistDao.removeEntryAndReindex(playlistId, entryId, System.currentTimeMillis())
        }
    }

    fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        scope.launch {
            playlistDao.reorderPlaylistTrack(playlistId, fromIndex, toIndex, System.currentTimeMillis())
        }
    }

    suspend fun relinkUnavailableEntries(playlistId: Long): Int = withContext(Dispatchers.IO) {
        val libraryTracks = mediaLibraryRepository.allTracks.value
        val byUri = libraryTracks.associateBy { it.contentUri }
        val byFileName = libraryTracks.groupBy { it.displayName.lowercase(Locale.US) }
        val byTitleArtist = libraryTracks.groupBy {
            "${it.title.trim().lowercase(Locale.US)}|${it.artist.trim().lowercase(Locale.US)}"
        }

        val entries = playlistDao.getTracksForPlaylist(playlistId)
        var relinked = 0
        for (entry in entries) {
            if (byUri.containsKey(entry.trackUri)) continue
            val matchByName = entry.displayNameSnapshot
                .takeIf { it.isNotBlank() }
                ?.let { byFileName[it.lowercase(Locale.US)]?.firstOrNull() }
            val matchByTags = byTitleArtist[
                "${entry.titleSnapshot.trim().lowercase(Locale.US)}|${entry.artistSnapshot.trim().lowercase(Locale.US)}"
            ]?.firstOrNull()
            val candidate = matchByName ?: matchByTags ?: continue
            playlistDao.relinkPlaylistTrack(
                entryId = entry.id,
                newUri = candidate.contentUri,
                title = candidate.title,
                artist = candidate.artist,
                album = candidate.album,
                durationMillis = candidate.durationMillis,
                displayName = candidate.displayName,
            )
            relinked++
        }
        if (relinked > 0) {
            playlistDao.touchPlaylistUpdatedAt(playlistId, System.currentTimeMillis())
        }
        relinked
    }

    suspend fun exportPlaylistToUri(playlistId: Long, destinationUri: Uri): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val playlist = playlistDao.getPlaylistById(playlistId)
                    ?: error("Playlist tapılmadı.")
                val libraryMap = mediaLibraryRepository.allTracks.value.associateBy { it.contentUri }
                val rawEntries = playlistDao.getTracksForPlaylist(playlistId).map { row ->
                    val resolved = libraryMap[row.trackUri]
                    PlaylistTrackEntry(
                        entryId = row.id,
                        playlistId = row.playlistId,
                        position = row.position,
                        trackUri = row.trackUri,
                        track = resolved,
                        titleSnapshot = resolved?.title ?: row.titleSnapshot,
                        artistSnapshot = resolved?.artist ?: row.artistSnapshot,
                        albumSnapshot = resolved?.album ?: row.albumSnapshot,
                        durationMillisSnapshot = resolved?.durationMillis ?: row.durationMillisSnapshot,
                        displayNameSnapshot = resolved?.displayName ?: row.displayNameSnapshot,
                        isAvailable = resolved != null,
                    )
                }
                val content = M3uPlaylistCodec.exportM3uContent(playlist.name, rawEntries)
                appContext.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Fayla yazmaq mümkün olmadı.")
                rawEntries.size
            }
        }

    suspend fun importPlaylistFromUri(sourceUri: Uri): PlaylistImportReport =
        withContext(Dispatchers.IO) {
            runCatching {
                val lines = mutableListOf<String>()
                appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                        var line = reader.readLine()
                        while (line != null && lines.size < 10_500) {
                            lines.add(line)
                            line = reader.readLine()
                        }
                    }
                } ?: error("M3U/M3U8 faylı açılmadı.")

                val parsed = M3uPlaylistCodec.parseM3uLines(lines)
                val fallbackName = sourceUri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringAfterLast(':')
                    ?.substringBeforeLast('.')
                    ?.ifBlank { "İmport edilmiş playlist" }
                    ?: "İmport edilmiş playlist"
                val finalName = parsed.playlistNameHint ?: fallbackName
                val now = System.currentTimeMillis()
                val newPlaylistId = playlistDao.insertPlaylist(
                    PlaylistEntity(
                        name = finalName,
                        description = "M3U/M3U8 import",
                        coverUri = null,
                        allowDuplicates = false,
                        createdAtMillis = now,
                        updatedAtMillis = now,
                    ),
                )

                val (entities, report) = M3uPlaylistCodec.matchAndBuildEntities(
                    playlistId = newPlaylistId,
                    parsedEntries = parsed.entries,
                    libraryTracks = mediaLibraryRepository.allTracks.value,
                    nowMillis = now,
                )
                if (entities.isNotEmpty()) {
                    playlistDao.appendTracksToPlaylist(
                        playlistId = newPlaylistId,
                        entries = entities,
                        allowDuplicates = true,
                        nowMillis = now,
                    )
                }
                report.copy(playlistName = finalName)
            }.getOrElse { error ->
                PlaylistImportReport(
                    importedPlaylistId = null,
                    playlistName = "",
                    totalEntries = 0,
                    matchedCount = 0,
                    relinkedCount = 0,
                    unavailableCount = 0,
                    errorMessage = error.localizedMessage ?: "M3U import zamanı xəta baş verdi.",
                )
            }
        }

    suspend fun backupAllPlaylistsToFolder(treeUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val all = playlists.value
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            var exportedCount = 0
            for (playlist in all) {
                val safeFileName = playlist.name
                    .replace(Regex("[^a-zA-Z0-9_\\-əıöüşçğƏİÖÜŞÇĞ ]"), "_")
                    .trim()
                    .ifBlank { "playlist_${playlist.id}" } + ".m3u8"
                val createdUri = DocumentsContract.createDocument(
                    appContext.contentResolver,
                    parentDocUri,
                    "audio/x-mpegurl",
                    safeFileName,
                ) ?: continue
                if (exportPlaylistToUri(playlist.id, createdUri).isSuccess) {
                    exportedCount++
                }
            }
            exportedCount
        }
    }

    suspend fun saveSmartPlaylist(definition: SmartPlaylistDefinition): Long =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val entity = SmartPlaylistEntity(
                id = definition.id,
                name = definition.name.trim().ifBlank { "Ağıllı Playlist" },
                description = definition.description.trim(),
                combinator = definition.combinator.name,
                rulesJson = SmartPlaylistEvaluator.serializeRules(definition.rules),
                maxResults = definition.limit.maxItems,
                sortOrder = definition.sortOrder.name,
                createdAtMillis = if (definition.id == 0L) now else definition.createdAtMillis,
                updatedAtMillis = now,
            )
            if (definition.id == 0L) {
                smartPlaylistDao.insertSmartPlaylist(entity)
            } else {
                smartPlaylistDao.updateSmartPlaylist(entity)
                definition.id
            }
        }

    fun deleteSmartPlaylist(id: Long) {
        scope.launch {
            smartPlaylistDao.deleteSmartPlaylist(id)
        }
    }

    private fun AudioTrack.toPlaylistTrackEntity(
        playlistId: Long,
        position: Int,
        nowMillis: Long,
    ): PlaylistTrackEntity {
        return PlaylistTrackEntity(
            playlistId = playlistId,
            trackUri = contentUri,
            position = position,
            titleSnapshot = title,
            artistSnapshot = artist,
            albumSnapshot = album,
            durationMillisSnapshot = durationMillis,
            displayNameSnapshot = displayName,
            addedAtMillis = nowMillis,
        )
    }

    private fun toSmartDomain(entity: SmartPlaylistEntity): SmartPlaylistDefinition {
        val combinator = runCatching { SmartPlaylistCombinator.valueOf(entity.combinator) }
            .getOrDefault(SmartPlaylistCombinator.AND)
        val limit = SmartPlaylistLimit.entries.firstOrNull { it.maxItems == entity.maxResults }
            ?: SmartPlaylistLimit.UNLIMITED
        val sortOrder = runCatching { SmartSortOrder.valueOf(entity.sortOrder) }
            .getOrDefault(SmartSortOrder.TITLE_ASC)
        return SmartPlaylistDefinition(
            id = entity.id,
            name = entity.name,
            description = entity.description,
            combinator = combinator,
            rules = SmartPlaylistEvaluator.deserializeRules(entity.rulesJson),
            limit = limit,
            sortOrder = sortOrder,
            createdAtMillis = entity.createdAtMillis,
            updatedAtMillis = entity.updatedAtMillis,
        )
    }
}
