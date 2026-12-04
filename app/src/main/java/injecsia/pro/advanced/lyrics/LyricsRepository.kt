package injecsia.pro.advanced.lyrics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import injecsia.pro.advanced.AdvancedAudioPreferencesStore
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LyricsAppearanceConfig
import injecsia.pro.core.model.LyricsDocument
import injecsia.pro.core.model.LyricsFormatType
import injecsia.pro.data.audio.tag.AudioTagBackend
import injecsia.pro.data.local.LyricsDao
import injecsia.pro.data.local.LyricsEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LyricsRepository(
    context: Context,
    private val lyricsDao: LyricsDao,
    private val tagBackend: AudioTagBackend,
    private val preferencesStore: AdvancedAudioPreferencesStore,
) {
    private val appContext = context.applicationContext

    val appearanceConfig: Flow<LyricsAppearanceConfig> = preferencesStore.lyricsAppearance

    fun observeAllSavedLyrics(): Flow<List<LyricsDocument>> {
        return lyricsDao.observeAllLyrics().map { list ->
            list.map { entity -> entity.toDomain() }
        }
    }

    fun observeLyricsForTrack(trackUri: String): Flow<LyricsDocument?> {
        return lyricsDao.observeLyricsForTrack(trackUri).map { it?.toDomain() }
    }

    suspend fun loadLyricsForTrack(track: AudioTrack): LyricsDocument? = withContext(Dispatchers.IO) {
        // 1. Check persisted/linked Room entry first
        val saved = lyricsDao.getLyricsForTrack(track.contentUri)
        if (saved != null) {
            return@withContext saved.toDomain()
        }

        // 2. Check embedded tags inside audio file (ID3v2 USLT/SYLT, Vorbis LYRICS, MP4 ©lyr)
        val embeddedText = runCatching {
            tagBackend.readDocument(track, includePictures = false).getOrNull()?.let { doc ->
                val map = doc.rawPropertyMap
                map["LYRICS"]?.firstOrNull()
                    ?: map["UNSYNCEDLYRICS"]?.firstOrNull()
                    ?: map["SYNCEDLYRICS"]?.firstOrNull()
                    ?: map["UNSYNCED LYRICS"]?.firstOrNull()
            }
        }.getOrNull()

        if (!embeddedText.isNullOrBlank()) {
            return@withContext LyricsParserAndSerializer.parse(
                trackUri = track.contentUri,
                rawText = embeddedText,
                sourceLabel = "Fayl daxili (Embedded Tag)",
                fallbackTitle = track.title,
                fallbackArtist = track.artist,
            )
        }

        // 3. Check sibling external file inside SAF tree if applicable
        val rootUriStr = track.sourceRootUri
        if (!rootUriStr.isNullOrBlank()) {
            val baseName = track.displayName.substringBeforeLast('.')
            val candidateExts = listOf("lrc", "srt", "vtt", "txt")
            val found = findSiblingLyricsInSaf(rootUriStr, baseName, candidateExts)
            if (found != null) {
                val (fileName, content) = found
                return@withContext LyricsParserAndSerializer.parse(
                    trackUri = track.contentUri,
                    rawText = content,
                    fileNameOrExt = fileName,
                    sourceLabel = "Xarici fayl ($fileName)",
                    fallbackTitle = track.title,
                    fallbackArtist = track.artist,
                )
            }
        }
        null
    }

    suspend fun importExternalLyricsFile(
        track: AudioTrack,
        lyricsFileUri: Uri,
    ): Result<LyricsDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(lyricsFileUri) ?: "lyrics.lrc"
            val text = appContext.contentResolver.openInputStream(lyricsFileUri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("Söz faylı oxuna bilmədi.")
            if (text.isBlank()) error("Seçilmiş söz faylı boşdur.")

            val parsed = LyricsParserAndSerializer.parse(
                trackUri = track.contentUri,
                rawText = text,
                fileNameOrExt = fileName,
                sourceLabel = "İdxal ($fileName)",
                fallbackTitle = track.title,
                fallbackArtist = track.artist,
            )
            lyricsDao.upsertLyrics(parsed.toEntity())
            parsed
        }
    }

    suspend fun saveManualLyrics(
        track: AudioTrack,
        rawText: String,
        formatHint: LyricsFormatType? = null,
        offsetMs: Long = 0L,
    ): LyricsDocument = withContext(Dispatchers.IO) {
        val parsed = LyricsParserAndSerializer.parse(
            trackUri = track.contentUri,
            rawText = rawText,
            formatHint = formatHint,
            sourceLabel = "Əllə redaktə (Lokal)",
            fallbackTitle = track.title,
            fallbackArtist = track.artist,
        ).copy(offsetMs = offsetMs)
        lyricsDao.upsertLyrics(parsed.toEntity())
        parsed
    }

    suspend fun updateOffset(track: AudioTrack, currentDoc: LyricsDocument, offsetMs: Long): LyricsDocument {
        val updated = currentDoc.copy(offsetMs = offsetMs.coerceIn(-30_000L, 30_000L))
        lyricsDao.upsertLyrics(updated.toEntity())
        return updated
    }

    suspend fun deleteSavedLyrics(trackUri: String) {
        lyricsDao.deleteLyrics(trackUri)
    }

    suspend fun exportLyricsToUri(
        document: LyricsDocument,
        targetUri: Uri,
        targetFormat: LyricsFormatType = document.format,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val serialized = LyricsParserAndSerializer.serialize(document, targetFormat)
            appContext.contentResolver.openOutputStream(targetUri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(serialized)
                it.flush()
            } ?: error("İxrac faylı açıla bilmədi.")
        }
    }

    suspend fun saveAppearanceConfig(config: LyricsAppearanceConfig) {
        preferencesStore.saveLyricsAppearance(config)
    }

    private fun findSiblingLyricsInSaf(
        treeUriStr: String,
        baseName: String,
        extensions: List<String>,
    ): Pair<String, String>? {
        return runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val targetNames = extensions.map { "$baseName.$it".lowercase() }.toSet()
            val visitedDirs = mutableSetOf<String>()
            val queue = ArrayDeque<String>()
            queue.add(rootDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            var visited = 0
            while (queue.isNotEmpty() && visited < 400) {
                val dirId = queue.removeFirst()
                if (!visitedDirs.add(dirId)) continue
                visited++
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId)
                appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        if (idCol < 0) continue
                        val childId = cursor.getString(idCol).orEmpty()
                        val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(childId)
                        } else if (name.lowercase() in targetNames) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val text = appContext.contentResolver.openInputStream(docUri)
                                ?.bufferedReader(Charsets.UTF_8)
                                ?.use { it.readText() }
                            if (!text.isNullOrBlank()) return name to text
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun LyricsEntryEntity.toDomain(): LyricsDocument {
        val fmt = runCatching { LyricsFormatType.valueOf(formatName) }.getOrDefault(LyricsFormatType.TXT)
        return LyricsParserAndSerializer.parse(
            trackUri = trackUri,
            rawText = rawContent,
            formatHint = fmt,
            sourceLabel = sourceLabel,
            fallbackTitle = title,
            fallbackArtist = artist,
        ).copy(offsetMs = offsetMs)
    }

    private fun LyricsDocument.toEntity(): LyricsEntryEntity {
        return LyricsEntryEntity(
            trackUri = trackUri,
            title = title,
            artist = artist,
            sourceLabel = sourceLabel,
            formatName = format.name,
            offsetMs = offsetMs,
            isSynchronized = isSynchronized,
            hasWordTiming = hasWordTiming,
            rawContent = rawContent.ifBlank { LyricsParserAndSerializer.serialize(this) },
            updatedAtMillis = System.currentTimeMillis(),
        )
    }
}
