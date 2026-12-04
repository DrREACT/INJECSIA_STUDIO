package injecsia.pro.advanced.cue

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.CueSheetDocument
import injecsia.pro.core.model.CueTrackEntry
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.local.CueSheetDao
import injecsia.pro.data.local.CueSheetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class CueRepository(
    context: Context,
    private val cueSheetDao: CueSheetDao,
    private val mediaLibraryRepository: MediaLibraryRepository,
) {
    private val appContext = context.applicationContext

    val allCueSheets: Flow<List<CueSheetDocument>> = cueSheetDao.observeAllCueSheets().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun importCueFile(cueUri: Uri): Result<CueSheetDocument> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    cueUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val displayName = resolveDisplayName(cueUri) ?: "album.cue"
            val text = appContext.contentResolver.openInputStream(cueUri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("CUE faylı oxuna bilmədi.")
            if (text.isBlank()) error("CUE faylı boşdur.")

            val preliminary = CueParserAndSerializer.parse(
                sourceUri = cueUri.toString(),
                displayName = displayName,
                rawText = text,
            )

            // Match referenced audio file against indexed library tracks
            val matchedAudio = matchAudioTrack(preliminary.audioFileReference)
            val finalized = CueParserAndSerializer.parse(
                sourceUri = cueUri.toString(),
                displayName = displayName,
                rawText = text,
                audioDurationMs = matchedAudio?.durationMillis ?: 0L,
                resolvedAudioFileUri = matchedAudio?.contentUri,
            )

            val existing = cueSheetDao.getCueSheetBySourceUri(finalized.sourceUri)
            val savedId = cueSheetDao.upsertCueSheet(finalized.copy(id = existing?.id ?: 0L).toEntity())
            finalized.copy(id = if (existing != null) existing.id else savedId)
        }
    }

    suspend fun linkAudioFileToCue(cueId: Long, audioUri: Uri): Result<CueSheetDocument> = withContext(Dispatchers.IO) {
        runCatching {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    audioUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val entity = cueSheetDao.getCueSheetById(cueId) ?: error("CUE sənədi tapılmadı.")
            val doc = entity.toDomain()
            val matchedTrack = mediaLibraryRepository.allTracks.value.firstOrNull {
                it.contentUri == audioUri.toString()
            }
            val fileName = matchedTrack?.displayName ?: resolveDisplayName(audioUri) ?: doc.audioFileReference
            val durationMs = matchedTrack?.durationMillis ?: doc.audioDurationMs

            val updatedTracks = CueParserAndSerializer.recomputeTrackBoundaries(
                tracks = doc.tracks,
                audioDurationMs = durationMs,
                albumTitle = doc.title,
                albumPerformer = doc.performer,
                fileRef = fileName,
            )
            val updated = doc.copy(
                audioFileReference = fileName,
                audioFileUri = audioUri.toString(),
                audioDurationMs = durationMs,
                tracks = updatedTracks,
                updatedAtMillis = System.currentTimeMillis(),
            )
            cueSheetDao.upsertCueSheet(updated.toEntity())
            updated
        }
    }

    suspend fun saveEditedCueSheet(document: CueSheetDocument): CueSheetDocument = withContext(Dispatchers.IO) {
        val recomputed = CueParserAndSerializer.recomputeTrackBoundaries(
            tracks = document.tracks,
            audioDurationMs = document.audioDurationMs,
            albumTitle = document.title,
            albumPerformer = document.performer,
            fileRef = document.audioFileReference,
        )
        val updated = document.copy(
            tracks = recomputed,
            updatedAtMillis = System.currentTimeMillis(),
        )
        val id = cueSheetDao.upsertCueSheet(updated.toEntity())
        updated.copy(id = if (document.id > 0L) document.id else id)
    }

    suspend fun deleteCueSheet(cueId: Long) = cueSheetDao.deleteCueSheet(cueId)

    suspend fun exportCueToUri(document: CueSheetDocument, targetUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val serialized = CueParserAndSerializer.serialize(document)
            appContext.contentResolver.openOutputStream(targetUri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(serialized)
                it.flush()
            } ?: error("İxrac faylı açıla bilmədi.")
        }
    }

    fun toVirtualAudioTracks(document: CueSheetDocument): List<AudioTrack> {
        val audioUri = document.audioFileUri?.takeIf { it.isNotBlank() } ?: return emptyList()
        val backingTrack = mediaLibraryRepository.allTracks.value.firstOrNull { it.contentUri == audioUri }
        return document.tracks.map { entry ->
            val endMs = entry.endMs
            val dur = entry.effectiveDurationMs ?: 0L
            AudioTrack(
                id = "cue://${document.id}#track=${entry.trackNumber}",
                contentUri = audioUri,
                title = "${"%02d".format(entry.trackNumber)}. ${entry.title}",
                artist = entry.performer.ifBlank { document.performer },
                album = entry.album.ifBlank { document.title },
                albumArtist = document.performer,
                genre = document.genre.ifBlank { "CUE Album" },
                durationMillis = dur,
                fileSizeBytes = backingTrack?.fileSizeBytes ?: 0L,
                mimeType = backingTrack?.mimeType ?: "audio/*",
                displayName = document.audioFileReference,
                dateAddedSeconds = document.updatedAtMillis / 1000L,
                trackNumber = entry.trackNumber,
                folderName = "CUE: ${document.title}",
                folderKey = "cue_${document.id}",
                albumId = backingTrack?.albumId,
                sourceType = backingTrack?.sourceType ?: AudioSourceType.SAF,
                sourceRootUri = document.sourceUri,
                year = document.date.toIntOrNull() ?: 0,
                clipStartMs = entry.index01Ms,
                clipEndMs = endMs,
                mediaCategory = MediaItemCategory.CUE_TRACK,
                chapterIndex = entry.trackNumber,
                sourceEntityId = document.id,
            )
        }
    }

    private fun matchAudioTrack(audioFileRef: String): AudioTrack? {
        if (audioFileRef.isBlank()) return null
        val targetName = audioFileRef.substringAfterLast('/').substringAfterLast('\\').trim()
        val libraryTracks = mediaLibraryRepository.allTracks.value
        return libraryTracks.firstOrNull { it.displayName.equals(targetName, ignoreCase = true) }
            ?: libraryTracks.firstOrNull {
                it.displayName.substringBeforeLast('.').equals(targetName.substringBeforeLast('.'), ignoreCase = true)
            }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun CueSheetEntity.toDomain(): CueSheetDocument {
        val arr = runCatching { JSONArray(tracksSerialized) }.getOrNull() ?: JSONArray()
        val entries = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    CueTrackEntry(
                        trackNumber = obj.optInt("trackNumber", i + 1),
                        title = obj.optString("title"),
                        performer = obj.optString("performer"),
                        album = obj.optString("album"),
                        fileName = obj.optString("fileName"),
                        trackType = obj.optString("trackType", "AUDIO"),
                        index00Ms = if (obj.has("index00Ms") && !obj.isNull("index00Ms")) obj.getLong("index00Ms") else null,
                        index01Ms = obj.optLong("index01Ms", 0L),
                        pregapMs = if (obj.has("pregapMs") && !obj.isNull("pregapMs")) obj.getLong("pregapMs") else null,
                        postgapMs = if (obj.has("postgapMs") && !obj.isNull("postgapMs")) obj.getLong("postgapMs") else null,
                        endMs = if (obj.has("endMs") && !obj.isNull("endMs")) obj.getLong("endMs") else null,
                    ),
                )
            }
        }
        return CueSheetDocument(
            id = id,
            sourceUri = sourceUri,
            displayName = displayName,
            title = title,
            performer = performer,
            genre = genre,
            date = date,
            audioFileReference = audioFileReference,
            audioFileUri = audioFileUri,
            audioDurationMs = audioDurationMs,
            tracks = entries,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun CueSheetDocument.toEntity(): CueSheetEntity {
        val arr = JSONArray()
        tracks.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("trackNumber", entry.trackNumber)
                    put("title", entry.title)
                    put("performer", entry.performer)
                    put("album", entry.album)
                    put("fileName", entry.fileName)
                    put("trackType", entry.trackType)
                    if (entry.index00Ms != null) put("index00Ms", entry.index00Ms)
                    put("index01Ms", entry.index01Ms)
                    if (entry.pregapMs != null) put("pregapMs", entry.pregapMs)
                    if (entry.postgapMs != null) put("postgapMs", entry.postgapMs)
                    if (entry.endMs != null) put("endMs", entry.endMs)
                },
            )
        }
        return CueSheetEntity(
            id = id,
            sourceUri = sourceUri,
            displayName = displayName,
            title = title,
            performer = performer,
            genre = genre,
            date = date,
            audioFileReference = audioFileReference,
            audioFileUri = audioFileUri,
            audioDurationMs = audioDurationMs,
            tracksSerialized = arr.toString(),
            updatedAtMillis = updatedAtMillis,
        )
    }
}
