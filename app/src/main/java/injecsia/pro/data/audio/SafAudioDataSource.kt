package injecsia.pro.data.audio

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.ScanRoot
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale

data class SafScanResult(
    val tracks: List<AudioTrack>,
    val scannedFiles: Int,
    val errorCount: Int,
    val revokedRoots: List<String>,
)

class SafAudioDataSource(context: Context) {

    private val appContext = context.applicationContext

    fun takePersistablePermission(treeUri: Uri): Boolean {
        return runCatching {
            val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(treeUri, rwFlags)
            }.getOrElse {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            true
        }.getOrElse { error ->
            Log.w(TAG, "Could not persist SAF permission", error)
            false
        }
    }

    fun releasePersistablePermission(treeUri: Uri) {
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            appContext.contentResolver.releasePersistableUriPermission(treeUri, rwFlags)
        }.onFailure {
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    fun resolveScanRoots(savedTreeUris: Set<String>): List<ScanRoot> {
        val persistedSet = appContext.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()

        return savedTreeUris.map { uriString ->
            val hasPerm = persistedSet.contains(uriString)
            val displayName = if (hasPerm) {
                resolveTreeDisplayName(Uri.parse(uriString))
            } else {
                fallbackFolderName(uriString)
            }
            ScanRoot(
                treeUri = uriString,
                displayName = displayName,
                hasValidPermission = hasPerm,
            )
        }
    }

    suspend fun scanSafRoots(
        savedTreeUris: Set<String>,
        onProgress: (scanned: Int) -> Unit = {},
    ): SafScanResult {
        if (savedTreeUris.isEmpty()) {
            return SafScanResult(emptyList(), 0, 0, emptyList())
        }

        val roots = resolveScanRoots(savedTreeUris)
        val revokedRoots = roots.filterNot { it.hasValidPermission }.map { it.displayName }
        val tracks = mutableListOf<AudioTrack>()
        var totalScanned = 0
        var totalErrors = 0

        roots.filter { it.hasValidPermission }.forEach { root ->
            currentCoroutineContext().ensureActive()
            val treeUri = Uri.parse(root.treeUri)
            val rootDocId = runCatching {
                DocumentsContract.getTreeDocumentId(treeUri)
            }.getOrNull() ?: return@forEach

            val visitedDirs = mutableSetOf<String>()
            val queue = ArrayDeque<Pair<String, String>>()
            queue.add(rootDocId to root.displayName)

            while (queue.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                val (currentDocId, folderDisplayName) = queue.removeFirst()
                if (!visitedDirs.add(currentDocId)) continue

                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri,
                    currentDocId,
                )

                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                )

                runCatching {
                    appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        val docIdCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                        val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                        while (cursor.moveToNext()) {
                            currentCoroutineContext().ensureActive()
                            if (docIdCol < 0) continue

                            val childDocId = cursor.getString(docIdCol).orEmpty()
                            if (childDocId.isBlank()) continue

                            val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                            val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                            if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                                queue.add(childDocId to displayName.ifBlank { folderDisplayName })
                                continue
                            }

                            if (!isSupportedAudioCandidate(displayName, mimeType)) continue

                            totalScanned++
                            if (totalScanned % 10 == 0) {
                                onProgress(totalScanned)
                            }

                            val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) {
                                cursor.getLong(sizeCol)
                            } else {
                                0L
                            }
                            if (sizeBytes <= 0L) {
                                totalErrors++
                                continue
                            }

                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                            val lastModSec = if (modCol >= 0 && !cursor.isNull(modCol)) {
                                cursor.getLong(modCol) / 1000L
                            } else {
                                0L
                            }

                            val track = extractSafTrackMetadata(
                                docUri = docUri,
                                displayName = displayName,
                                mimeType = mimeType,
                                sizeBytes = sizeBytes,
                                dateAddedSec = lastModSec,
                                folderName = folderDisplayName,
                                folderKey = "saf_${root.treeUri}_$currentDocId",
                                rootUriString = root.treeUri,
                            )

                            if (track != null) {
                                tracks.add(track)
                            } else {
                                totalErrors++
                            }
                        }
                    }
                }.onFailure { error ->
                    totalErrors++
                    Log.w(TAG, "Error reading SAF directory", error)
                }
            }
        }

        onProgress(totalScanned)
        return SafScanResult(
            tracks = tracks,
            scannedFiles = totalScanned,
            errorCount = totalErrors,
            revokedRoots = revokedRoots,
        )
    }

    private fun extractSafTrackMetadata(
        docUri: Uri,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        dateAddedSec: Long,
        folderName: String,
        folderKey: String,
        rootUriString: String,
    ): AudioTrack? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, docUri)
            val titleRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            val artistRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            val albumRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val albumArtistRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST).orEmpty()
            val genreRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
            val durationRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION).orEmpty()
            val trackNumRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER).orEmpty()
            val detectedMime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            val composerRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COMPOSER).orEmpty()
            val yearRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR).orEmpty()

            val fallbackTitle = MediaStoreAudioDataSource.stripExtension(displayName)
                .ifBlank { "Naməlum trek" }
            val title = titleRaw.takeIf { it.isNotBlank() } ?: fallbackTitle
            val artist = MediaStoreAudioDataSource.normalizeTag(
                artistRaw,
                MediaStoreAudioDataSource.UNKNOWN_ARTIST,
            )
            val album = MediaStoreAudioDataSource.normalizeTag(
                albumRaw,
                MediaStoreAudioDataSource.UNKNOWN_ALBUM,
            )
            val albumArtist = albumArtistRaw.takeIf { it.isNotBlank() } ?: artist
            val genre = MediaStoreAudioDataSource.normalizeTag(
                genreRaw,
                MediaStoreAudioDataSource.UNKNOWN_GENRE,
            )
            val durationMs = durationRaw.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val trackNum = trackNumRaw.substringBefore('/').toIntOrNull() ?: 0
            val year = yearRaw.take(4).toIntOrNull()?.takeIf { it in 1800..2200 } ?: 0

            AudioTrack(
                id = "saf_${docUri.toString().hashCode().toUInt()}",
                contentUri = docUri.toString(),
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                genre = genre,
                durationMillis = durationMs,
                fileSizeBytes = sizeBytes,
                mimeType = detectedMime.ifBlank { mimeType.ifBlank { "audio/*" } },
                displayName = displayName.ifBlank { title },
                dateAddedSeconds = dateAddedSec,
                trackNumber = trackNum,
                folderName = folderName,
                folderKey = folderKey,
                albumId = null,
                sourceType = AudioSourceType.SAF,
                sourceRootUri = rootUriString,
                composer = composerRaw.trim(),
                year = year,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Failed extracting SAF metadata for file", t)
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun resolveTreeDisplayName(treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            appContext.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        }.getOrNull() ?: fallbackFolderName(treeUri.toString())
    }

    private fun fallbackFolderName(uriString: String): String {
        val decoded = Uri.decode(uriString)
        return decoded.substringAfterLast(':').substringAfterLast('/').ifBlank { "Seçilmiş qovluq" }
    }

    companion object {
        private const val TAG = "SafAudioDS"

        private val AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "pcm", "aac", "m4a", "ogg", "oga", "opus",
        )

        internal fun isSupportedAudioCandidate(displayName: String, mimeType: String): Boolean {
            if (mimeType.startsWith("video/", ignoreCase = true)) return false
            if (mimeType.startsWith("audio/", ignoreCase = true)) return true
            if (mimeType.equals("application/ogg", ignoreCase = true)) return true
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            return ext in AUDIO_EXTENSIONS
        }
    }
}
