package injecsia.pro.data.audio.tag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.DocumentsContract
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.CoverArtCandidate
import injecsia.pro.core.model.CoverArtExportOptions
import injecsia.pro.core.model.CoverArtSourceType
import injecsia.pro.core.model.CoverImageFormat
import injecsia.pro.core.model.TagArtworkEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class CoverArtManager(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    suspend fun discoverCoverArtCandidates(
        track: AudioTrack,
        document: AudioTagDocument?,
    ): List<CoverArtCandidate> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<CoverArtCandidate>()

        // 1. Embedded cover art (priority 1)
        document?.pictures?.forEachIndexed { idx, pic ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(pic.data, 0, pic.data.size, bounds)
            candidates.add(
                CoverArtCandidate(
                    id = "embedded_$idx",
                    sourceType = CoverArtSourceType.EMBEDDED,
                    label = pic.description.ifBlank { "${pic.pictureType} (${pic.mimeType})" },
                    embeddedEntry = pic,
                    widthPx = bounds.outWidth.takeIf { it > 0 },
                    heightPx = bounds.outHeight.takeIf { it > 0 },
                    sizeBytes = pic.sizeBytes,
                ),
            )
        }

        // 2..6. Folder candidates (SAF accessible parent folder)
        if (track.sourceType == AudioSourceType.SAF && !track.sourceRootUri.isNullOrBlank()) {
            val folderImages = querySafSiblingImages(
                trackUriString = track.contentUri,
                treeUriString = track.sourceRootUri,
            )
            candidates.addAll(TagDiffAndPlanner.sortFolderCoverCandidates(folderImages))
        }

        candidates
    }

    suspend fun processImageForArtwork(
        sourceBytes: ByteArray,
        options: CoverArtExportOptions,
    ): Result<Pair<TagArtworkEntry, String?>> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceBytes.isNotEmpty()) { "Şəkil faylı boşdur." }

            var backupPath: String? = null
            if (options.keepOriginalBackup) {
                val backupDir = File(appContext.filesDir, "cover_backups").apply { mkdirs() }
                val backupFile = File(backupDir, "cover_orig_${System.currentTimeMillis()}.bin")
                FileOutputStream(backupFile).use { it.write(sourceBytes) }
                backupPath = backupFile.absolutePath
            }

            // Decode safely
            val rawBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size, rawBounds)
            require(rawBounds.outWidth > 0 && rawBounds.outHeight > 0) {
                "Şəkil formatı tanınmadı (yalnız etibarlı JPEG/PNG şəkilləri dəstəklənir)."
            }

            val maxDecodeTarget = options.maxDimensionPx?.coerceAtLeast(256) ?: 2400
            var sampleSize = 1
            while (rawBounds.outWidth / sampleSize > maxDecodeTarget * 2 ||
                rawBounds.outHeight / sampleSize > maxDecodeTarget * 2
            ) {
                sampleSize *= 2
            }

            val decoded = BitmapFactory.decodeByteArray(
                sourceBytes,
                0,
                sourceBytes.size,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: error("Şəkil deşifrə edilə bilmədi.")

            // Normalize EXIF orientation
            val oriented = applyExifOrientation(decoded, sourceBytes)

            // Apply crop rectangle
            val cropped = applyCrop(oriented, options)

            // Only resize down when user specifies a smaller target resolution; never force shrink otherwise
            val finalBitmap = maybeScaleDown(cropped, options.maxDimensionPx)

            val outStream = ByteArrayOutputStream()
            val compressFormat = when (options.format) {
                CoverImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
                CoverImageFormat.PNG -> Bitmap.CompressFormat.PNG
            }
            val compressed = finalBitmap.compress(
                compressFormat,
                options.jpegQuality.coerceIn(50, 100),
                outStream,
            )
            if (finalBitmap !== cropped) finalBitmap.recycle()
            if (cropped !== oriented) cropped.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()

            require(compressed) { "Şəkil kodlaşdırma xətası." }
            val encodedBytes = outStream.toByteArray()
            require(encodedBytes.isNotEmpty()) { "Kodlaşdırılmış şəkil boşdur." }

            TagArtworkEntry(
                data = encodedBytes,
                mimeType = options.format.mimeType,
                pictureType = "Front Cover",
                description = "INJECSIA PRO Cover",
            ) to backupPath
        }
    }

    suspend fun readUriBytes(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Seçilmiş şəkil oxuna bilmədi.")
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ByteArrayInputStream(rawBytes).use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun applyCrop(bitmap: Bitmap, options: CoverArtExportOptions): Bitmap {
        val rect = options.cropRect
        if (rect.isFullImage) return bitmap
        val left = (rect.left.coerceIn(0f, 0.95f) * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val top = (rect.top.coerceIn(0f, 0.95f) * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val right = (rect.right.coerceIn(rect.left + 0.05f, 1f) * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = (rect.bottom.coerceIn(rect.top + 0.05f, 1f) * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
        return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    }

    private fun maybeScaleDown(bitmap: Bitmap, maxDimensionPx: Int?): Bitmap {
        if (maxDimensionPx == null || maxDimensionPx <= 0) return bitmap
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimensionPx) return bitmap
        val ratio = maxDimensionPx.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun querySafSiblingImages(
        trackUriString: String,
        treeUriString: String,
    ): List<Pair<String, String>> {
        return runCatching {
            val trackUri = Uri.parse(trackUriString)
            val treeUri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getDocumentId(trackUri)
            val parentDocId = docId.substringBeforeLast('/', "")
            val effectiveParentId = if (parentDocId.isNotBlank() && parentDocId != docId) {
                parentDocId
            } else {
                DocumentsContract.getTreeDocumentId(treeUri)
            }
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, effectiveParentId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            )
            val list = mutableListOf<Pair<String, String>>()
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val childId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (childId.isBlank() || name.isBlank()) continue
                    if (mime.startsWith("image/", ignoreCase = true) ||
                        name.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp", "bmp")
                    ) {
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                        list.add(name to childUri)
                    }
                }
            }
            list
        }.getOrDefault(emptyList())
    }
}
