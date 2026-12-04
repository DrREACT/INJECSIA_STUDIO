package injecsia.pro.advanced.audiobook

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.AudiobookBookmark
import injecsia.pro.core.model.AudiobookChapter
import injecsia.pro.core.model.AudiobookItem
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.data.local.AudiobookBookmarkEntity
import injecsia.pro.data.local.AudiobookChapterEntity
import injecsia.pro.data.local.AudiobookDao
import injecsia.pro.data.local.AudiobookEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class AudiobookRepository(
    context: Context,
    private val audiobookDao: AudiobookDao,
) {
    private val appContext = context.applicationContext

    val allAudiobooks: Flow<List<AudiobookItem>> = audiobookDao.observeAllAudiobooks().map { list ->
        list.map { it.toDomain() }
    }

    val allBookmarks: Flow<List<AudiobookBookmark>> = audiobookDao.observeAllBookmarks().map { list ->
        list.map { it.toDomain() }
    }

    fun observeChapters(audiobookId: Long): Flow<List<AudiobookChapter>> {
        return audiobookDao.observeChapters(audiobookId).map { list -> list.map { it.toDomain() } }
    }

    fun observeBookmarks(audiobookId: Long): Flow<List<AudiobookBookmark>> {
        return audiobookDao.observeBookmarks(audiobookId).map { list -> list.map { it.toDomain() } }
    }

    suspend fun getChaptersOnce(audiobookId: Long): List<AudiobookChapter> {
        return audiobookDao.getChaptersOnce(audiobookId).map { it.toDomain() }
    }

    suspend fun getAudiobookById(id: Long): AudiobookItem? {
        return audiobookDao.getAudiobookById(id)?.toDomain()
    }

    suspend fun importAudiobookFile(
        uri: Uri,
        category: String = "Ümumi",
    ): Result<AudiobookItem> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val meta = probeAudioMetadata(uri)
            val now = System.currentTimeMillis()
            val existing = audiobookDao.getAudiobookBySourceUri(uri.toString())
            val entity = AudiobookEntity(
                id = existing?.id ?: 0L,
                title = meta.title.ifBlank { existing?.title ?: "Audiokitab" },
                author = meta.author.ifBlank { existing?.author ?: "Naməlum müəllif" },
                narrator = existing?.narrator ?: "",
                category = existing?.category ?: category,
                sourceUri = uri.toString(),
                folderKey = "file",
                coverUri = existing?.coverUri,
                totalDurationMs = meta.durationMs,
                currentChapterIndex = existing?.currentChapterIndex ?: 0,
                lastPositionMs = existing?.lastPositionMs ?: 0L,
                playbackSpeed = existing?.playbackSpeed ?: 1.0f,
                lastPlayedAtMillis = existing?.lastPlayedAtMillis,
                createdAtMillis = existing?.createdAtMillis ?: now,
            )
            val bookId = audiobookDao.upsertAudiobook(entity).let { inserted ->
                if (entity.id > 0L) entity.id else inserted
            }
            val existingChapters = audiobookDao.getChaptersOnce(bookId)
            if (existingChapters.isEmpty()) {
                audiobookDao.replaceChapters(
                    bookId,
                    listOf(
                        AudiobookChapterEntity(
                            audiobookId = bookId,
                            chapterIndex = 0,
                            title = "Fəsil 1 — ${entity.title}",
                            sourceUri = uri.toString(),
                            startMs = 0L,
                            endMs = meta.durationMs.takeIf { it > 0L },
                            durationMs = meta.durationMs,
                        ),
                    ),
                )
            }
            audiobookDao.getAudiobookById(bookId)!!.toDomain()
        }
    }

    suspend fun importAudiobookFolder(
        treeUri: Uri,
        category: String = "Ümumi",
    ): Result<AudiobookItem> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val rootName = resolveDisplayName(rootUri)

            data class SafAudioChild(val uri: Uri, val name: String)
            val audioFiles = mutableListOf<SafAudioChild>()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    val docId = cursor.getString(idCol).orEmpty()
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    if (isSupportedAudioName(name, mime)) {
                        audioFiles.add(
                            SafAudioChild(
                                uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                                name = name,
                            ),
                        )
                    }
                }
            }
            audioFiles.sortBy { it.name.lowercase() }
            if (audioFiles.isEmpty()) {
                error("Seçilmiş qovluqda audio fəsillər tapılmadı.")
            }

            val firstMeta = probeAudioMetadata(audioFiles.first().uri)
            val folderTitle = rootName?.takeIf { it.isNotBlank() } ?: firstMeta.album.ifBlank { "Audiokitab" }
            val chapters = audioFiles.mapIndexed { idx, file ->
                val meta = probeAudioMetadata(file.uri)
                AudiobookChapterEntity(
                    audiobookId = 0L,
                    chapterIndex = idx,
                    title = meta.title.ifBlank { file.name.substringBeforeLast('.').ifBlank { "Fəsil ${idx + 1}" } },
                    sourceUri = file.uri.toString(),
                    startMs = 0L,
                    endMs = meta.durationMs.takeIf { it > 0L },
                    durationMs = meta.durationMs,
                )
            }
            val totalDuration = chapters.sumOf { it.durationMs.coerceAtLeast(0L) }
            val existing = audiobookDao.getAudiobookBySourceUri(treeUri.toString())
            val bookEntity = AudiobookEntity(
                id = existing?.id ?: 0L,
                title = existing?.title ?: folderTitle,
                author = existing?.author ?: firstMeta.author.ifBlank { "Naməlum müəllif" },
                narrator = existing?.narrator ?: "",
                category = existing?.category ?: category,
                sourceUri = treeUri.toString(),
                folderKey = rootName ?: "audiobook",
                coverUri = existing?.coverUri,
                totalDurationMs = totalDuration,
                currentChapterIndex = existing?.currentChapterIndex ?: 0,
                lastPositionMs = existing?.lastPositionMs ?: 0L,
                playbackSpeed = existing?.playbackSpeed ?: 1.0f,
                lastPlayedAtMillis = existing?.lastPlayedAtMillis,
                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
            )
            val bookId = audiobookDao.upsertAudiobook(bookEntity).let { inserted ->
                if (bookEntity.id > 0L) bookEntity.id else inserted
            }
            audiobookDao.replaceChapters(bookId, chapters)
            audiobookDao.getAudiobookById(bookId)!!.toDomain()
        }
    }

    suspend fun addChapterSplit(
        audiobook: AudiobookItem,
        title: String,
        startMs: Long,
        endMs: Long?,
    ) = withContext(Dispatchers.IO) {
        val current = audiobookDao.getChaptersOnce(audiobook.id).toMutableList()
        val newEntry = AudiobookChapterEntity(
            audiobookId = audiobook.id,
            chapterIndex = current.size,
            title = title.ifBlank { "Fəsil ${current.size + 1}" },
            sourceUri = current.firstOrNull()?.sourceUri ?: audiobook.sourceUri,
            startMs = startMs.coerceAtLeast(0L),
            endMs = endMs,
            durationMs = if (endMs != null) (endMs - startMs).coerceAtLeast(0L) else 0L,
        )
        current.add(newEntry)
        val sorted = current.sortedBy { it.startMs }.mapIndexed { idx, ch ->
            ch.copy(chapterIndex = idx)
        }
        audiobookDao.replaceChapters(audiobook.id, sorted)
    }

    suspend fun addBookmark(
        audiobookId: Long,
        chapterIndex: Int,
        chapterTitle: String,
        positionMs: Long,
        name: String,
        note: String = "",
    ): Long {
        return audiobookDao.insertBookmark(
            AudiobookBookmarkEntity(
                audiobookId = audiobookId,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                positionMs = positionMs.coerceAtLeast(0L),
                name = name.ifBlank { "Əlfəcin" },
                note = note.trim(),
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteBookmark(bookmarkId: Long) {
        audiobookDao.deleteBookmark(bookmarkId)
    }

    suspend fun updateProgress(audiobookId: Long, chapterIndex: Int, positionMs: Long) {
        audiobookDao.updatePlaybackProgress(
            audiobookId = audiobookId,
            chapterIndex = chapterIndex.coerceAtLeast(0),
            positionMs = positionMs.coerceAtLeast(0L),
            playedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun updatePlaybackSpeed(audiobookId: Long, speed: Float) {
        audiobookDao.updatePlaybackSpeed(audiobookId, speed.coerceIn(0.5f, 3.0f))
    }

    suspend fun updateCategoryAndDetails(
        audiobook: AudiobookItem,
        title: String,
        author: String,
        narrator: String,
        category: String,
    ) {
        val existing = audiobookDao.getAudiobookById(audiobook.id) ?: return
        audiobookDao.updateAudiobook(
            existing.copy(
                title = title.ifBlank { existing.title },
                author = author.ifBlank { existing.author },
                narrator = narrator,
                category = category.ifBlank { "Ümumi" },
            ),
        )
    }

    suspend fun deleteAudiobook(audiobookId: Long) {
        audiobookDao.deleteAudiobook(audiobookId)
    }

    fun toPlayableTracks(
        audiobook: AudiobookItem,
        chapters: List<AudiobookChapter>,
    ): List<AudioTrack> {
        val effectiveChapters = chapters.ifEmpty {
            listOf(
                AudiobookChapter(
                    id = 0L,
                    audiobookId = audiobook.id,
                    chapterIndex = 0,
                    title = audiobook.title,
                    sourceUri = audiobook.sourceUri,
                    startMs = 0L,
                    endMs = audiobook.totalDurationMs.takeIf { it > 0L },
                    durationMs = audiobook.totalDurationMs,
                ),
            )
        }
        return effectiveChapters.map { ch ->
            AudioTrack(
                id = "audiobook://${audiobook.id}#ch=${ch.chapterIndex}",
                contentUri = ch.sourceUri,
                title = ch.title,
                artist = audiobook.author,
                album = audiobook.title,
                albumArtist = audiobook.narrator.ifBlank { audiobook.author },
                genre = audiobook.category,
                durationMillis = ch.durationMs,
                fileSizeBytes = 0L,
                mimeType = "audio/*",
                displayName = ch.title,
                dateAddedSeconds = audiobook.createdAtMillis / 1000L,
                trackNumber = ch.chapterIndex + 1,
                folderName = audiobook.title,
                folderKey = "audiobook_${audiobook.id}",
                sourceType = AudioSourceType.SAF,
                sourceRootUri = audiobook.sourceUri,
                clipStartMs = ch.startMs.takeIf { it > 0L || (ch.endMs != null && chapters.size > 1 && effectiveChapters.all { it.sourceUri == ch.sourceUri }) },
                clipEndMs = ch.endMs.takeIf { chapters.size > 1 && effectiveChapters.all { it.sourceUri == ch.sourceUri } },
                mediaCategory = MediaItemCategory.AUDIOBOOK,
                chapterIndex = ch.chapterIndex,
                sourceEntityId = audiobook.id,
            )
        }
    }

    private data class ProbedMeta(
        val title: String,
        val author: String,
        val album: String,
        val durationMs: Long,
    )

    private fun probeAudioMetadata(uri: Uri): ProbedMeta {
        val displayName = resolveDisplayName(uri)?.substringBeforeLast('.').orEmpty()
        var title = displayName
        var author = ""
        var album = ""
        var duration = 0L

        val mmr = MediaMetadataRetriever()
        runCatching {
            mmr.setDataSource(appContext, uri)
            title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: title
            author = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?: ""
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }
        runCatching { mmr.release() }
        return ProbedMeta(title, author, album, duration)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun isSupportedAudioName(name: String, mime: String): Boolean {
        if (mime.startsWith("audio/", ignoreCase = true)) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("mp3", "m4b", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "aiff")
    }

    private fun AudiobookEntity.toDomain() = AudiobookItem(
        id = id,
        title = title,
        author = author,
        narrator = narrator,
        category = category,
        sourceUri = sourceUri,
        folderKey = folderKey,
        coverUri = coverUri,
        totalDurationMs = totalDurationMs,
        currentChapterIndex = currentChapterIndex,
        lastPositionMs = lastPositionMs,
        playbackSpeed = playbackSpeed,
        lastPlayedAtMillis = lastPlayedAtMillis,
        createdAtMillis = createdAtMillis,
    )

    private fun AudiobookChapterEntity.toDomain() = AudiobookChapter(
        id = id,
        audiobookId = audiobookId,
        chapterIndex = chapterIndex,
        title = title,
        sourceUri = sourceUri,
        startMs = startMs,
        endMs = endMs,
        durationMs = durationMs,
    )

    private fun AudiobookBookmarkEntity.toDomain() = AudiobookBookmark(
        id = id,
        audiobookId = audiobookId,
        chapterIndex = chapterIndex,
        chapterTitle = chapterTitle,
        positionMs = positionMs,
        name = name,
        note = note,
        createdAtMillis = createdAtMillis,
    )
}
