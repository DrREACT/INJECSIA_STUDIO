package injecsia.pro.data.audio.tag

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import com.kyant.taglib.AudioPropertiesReadStyle
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import com.kyant.taglib.TagLib
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.TagArtworkEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class TagLibAudioBackend(
    context: Context,
) : AudioTagBackend {

    private val appContext = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    override suspend fun readDocument(
        track: AudioTrack,
        includePictures: Boolean,
    ): Result<AudioTagDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(track.contentUri)
            val header = readHeaderBytes(uri)
            val fileStats = queryUriStats(uri)
            val effectiveName = fileStats.displayName ?: track.displayName
            val effectiveMime = fileStats.mimeType ?: track.mimeType
            val inspection = AudioContainerInspector.inspectBytes(header, effectiveName, effectiveMime)

            var rawMap: Map<String, List<String>> = emptyMap()
            var pictures: List<TagArtworkEntry> = emptyList()
            var bitrate: Int? = null
            var sampleRate: Int? = inspection.sampleRateFromHeader
            var channels: Int? = inspection.channelsFromHeader
            var durationMs: Long = track.durationMillis

            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val meta = runCatching {
                    TagLib.getMetadata(pfd.dup().detachFd(), includePictures)
                }.getOrNull()
                if (meta != null) {
                    rawMap = meta.propertyMap.entries.associate { (k, arr) ->
                        k to arr.toList()
                    }
                    pictures = meta.pictures.map { pic ->
                        TagArtworkEntry(
                            data = pic.data,
                            mimeType = pic.mimeType.ifBlank { "image/jpeg" },
                            pictureType = pic.pictureType.ifBlank { "Front Cover" },
                            description = pic.description,
                        )
                    }
                }

                val props = runCatching {
                    TagLib.getAudioProperties(pfd.dup().detachFd(), AudioPropertiesReadStyle.Average)
                }.getOrNull()
                if (props != null) {
                    bitrate = props.bitrate.takeIf { it > 0 }
                    sampleRate = props.sampleRate.takeIf { it > 0 } ?: sampleRate
                    channels = props.channels.takeIf { it > 0 } ?: channels
                    if (props.length > 0 && durationMs <= 0L) {
                        durationMs = props.length * 1000L
                    }
                }
            } ?: error("Audio faylı oxumaq üçün açıla bilmədi.")

            val fields = TagDiffAndPlanner.extractFieldsFromPropertyMap(rawMap)
            AudioTagDocument(
                contentUri = track.contentUri,
                displayName = effectiveName,
                fields = fields,
                rawPropertyMap = rawMap,
                pictures = pictures,
                inspection = inspection,
                bitrateKbps = bitrate,
                sampleRateHz = sampleRate,
                channels = channels,
                bitDepthBits = inspection.bitDepthBits,
                durationMillis = durationMs,
                fileSizeBytes = fileStats.sizeBytes ?: track.fileSizeBytes,
                lastModifiedMillis = fileStats.lastModifiedMillis ?: track.dateAddedSeconds.takeIf { it > 0 }?.times(1000L),
                mimeType = effectiveMime,
                locationLabel = "${track.sourceType.name} • ${track.folderName}",
            )
        }
    }

    override suspend fun writeTagsAndArtwork(
        track: AudioTrack,
        newRawPropertyMap: Map<String, List<String>>,
        newPictures: List<TagArtworkEntry>?,
        writePropertyMap: Boolean,
        writePictures: Boolean,
        keepFileBackup: Boolean,
    ): TagWriteOutcome = withContext(Dispatchers.IO) {
        val uri = Uri.parse(track.contentUri)
        val header = runCatching { readHeaderBytes(uri) }.getOrDefault(ByteArray(0))
        val inspection = AudioContainerInspector.inspectBytes(header, track.displayName, track.mimeType)

        if (writePropertyMap && !inspection.supportProfile.canWriteTags) {
            return@withContext TagWriteOutcome.Failure(
                "${inspection.containerLabel} formatı birbaşa tag yazmanı dəstəkləmir.",
            )
        }
        if (writePictures && !inspection.supportProfile.canWriteArtwork) {
            return@withContext TagWriteOutcome.Failure(
                "${inspection.containerLabel} formatı üz qabığı yazmanı dəstəkləmir.",
            )
        }

        val estimatedSize = track.fileSizeBytes.coerceAtLeast(1_024L)
        if (!hasSufficientDiskSpace(estimatedSize + 2_097_152L)) {
            return@withContext TagWriteOutcome.Failure(
                "Təhlükəsiz ehtiyat nüsxə və yazma üçün cihaz yaddaşında kifayət qədər boş yer yoxdur.",
            )
        }

        // First probe writeability cleanly so Scoped Storage MediaStore throws RecoverableSecurityException / requires consent BEFORE touching staging
        val writePfd = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (security: SecurityException) {
            return@withContext handleWriteSecurityException(uri, track.sourceType, security)
        } catch (t: Throwable) {
            Log.w(TAG, "Cannot open file descriptor for write: ${track.contentUri}", t)
            return@withContext TagWriteOutcome.Failure(
                t.localizedMessage ?: "Fayl yazma rejimində açıla bilmədi.",
            )
        }

        if (writePfd == null) {
            return@withContext TagWriteOutcome.Failure("Fayl yazma deskriptoru alınmadı.")
        }

        val stagingFile = createBackupFile(
            uri = uri,
            displayName = track.displayName,
            permanentBackup = keepFileBackup,
        )
        if (stagingFile == null) {
            runCatching { writePfd.close() }
            return@withContext TagWriteOutcome.Failure(
                "Müvəqqəti ehtiyat surəti yaradıla bilmədi; orijinal fayl toxunulmaz saxlanıldı.",
            )
        }

        try {
            var propOk = true
            var picOk = true

            writePfd.use { pfd ->
                if (writePropertyMap) {
                    val map = PropertyMap()
                    for ((k, list) in newRawPropertyMap) {
                        val cleaned = list.filter { it.isNotBlank() }.toTypedArray()
                        if (cleaned.isNotEmpty()) {
                            map[k] = cleaned
                        }
                    }
                    propOk = TagLib.savePropertyMap(pfd.dup().detachFd(), map)
                }

                if (propOk && writePictures && newPictures != null) {
                    val pics = newPictures.map { entry ->
                        Picture(
                            data = entry.data,
                            description = entry.description,
                            pictureType = entry.pictureType,
                            mimeType = entry.mimeType,
                        )
                    }.toTypedArray()
                    picOk = TagLib.savePictures(pfd.dup().detachFd(), pics)
                }
            }

            if (!propOk || !picOk) {
                restoreFromBackup(uri, stagingFile)
                if (!keepFileBackup) runCatching { stagingFile.delete() }
                return@withContext TagWriteOutcome.Failure(
                    "TagLib yazma əməliyyatını tamamlaya bilmədi. Fayl ehtiyat nüsxədən bərpa edildi.",
                )
            }

            // Re-read & verify integrity
            val verifiedDoc = readDocument(track, includePictures = true).getOrElse { verifyErr ->
                restoreFromBackup(uri, stagingFile)
                if (!keepFileBackup) runCatching { stagingFile.delete() }
                return@withContext TagWriteOutcome.Failure(
                    "Yazmadan sonra doğrulama xətası (${verifyErr.localizedMessage}). Orijinal fayl bərpa edildi.",
                )
            }

            if (!keepFileBackup) {
                runCatching { stagingFile.delete() }
            }

            notifyMediaScannerIfPossible(uri)

            TagWriteOutcome.Success(
                updatedDocument = verifiedDoc,
                backupFilePath = if (keepFileBackup) stagingFile.absolutePath else null,
            )
        } catch (security: SecurityException) {
            runCatching { writePfd.close() }
            if (!keepFileBackup) runCatching { stagingFile.delete() }
            handleWriteSecurityException(uri, track.sourceType, security)
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected tag write failure", t)
            runCatching { writePfd.close() }
            restoreFromBackup(uri, stagingFile)
            if (!keepFileBackup) runCatching { stagingFile.delete() }
            TagWriteOutcome.Failure(t.localizedMessage ?: "Metadata yazma zamanı xəta baş verdi.")
        }
    }

    private fun handleWriteSecurityException(
        uri: Uri,
        sourceType: AudioSourceType,
        security: SecurityException,
    ): TagWriteOutcome {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && sourceType == AudioSourceType.MEDIA_STORE) {
            val intent = runCatching {
                MediaStore.createWriteRequest(resolver, listOf(uri))
            }.getOrNull()
            if (intent != null) {
                return TagWriteOutcome.RequiresPlatformConsent(
                    intentSender = intent.intentSender,
                    reason = "Bu media faylına yazmaq üçün Android sistem icazəsi tələb olunur.",
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && security is RecoverableSecurityException) {
            return TagWriteOutcome.RequiresPlatformConsent(
                intentSender = security.userAction.actionIntent.intentSender,
                reason = "Media faylını dəyişdirmək üçün icazə tələb olunur.",
            )
        }
        return TagWriteOutcome.Failure(
            "Bu mənbəyə yazma icazəsi yoxdur (yalnız oxuma və ya SAF yazma icazəsi tələb olunur).",
        )
    }

    private fun createBackupFile(
        uri: Uri,
        displayName: String,
        permanentBackup: Boolean,
    ): File? {
        return runCatching {
            val dir = File(
                if (permanentBackup) appContext.filesDir else appContext.cacheDir,
                if (permanentBackup) "tag_backups" else "tag_staging",
            ).apply { mkdirs() }
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(dir, "${System.currentTimeMillis()}_$safeName.bak")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        if (read > 0) output.write(buffer, 0, read)
                        read = input.read(buffer)
                    }
                    output.flush()
                }
            } ?: return null
            if (target.length() <= 0L) {
                target.delete()
                return null
            }
            target
        }.getOrNull()
    }

    private fun restoreFromBackup(uri: Uri, backupFile: File) {
        if (!backupFile.exists()) return
        runCatching {
            resolver.openFileDescriptor(uri, "rwt")?.use { pfd ->
                ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { out ->
                    FileInputStream(backupFile).use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var read = input.read(buffer)
                        while (read >= 0) {
                            if (read > 0) out.write(buffer, 0, read)
                            read = input.read(buffer)
                        }
                        out.flush()
                    }
                }
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed restoring backup file", err)
        }
    }

    private fun readHeaderBytes(uri: Uri): ByteArray {
        return resolver.openInputStream(uri)?.use { input ->
            val buf = ByteArray(4096)
            var offset = 0
            while (offset < buf.size) {
                val n = input.read(buf, offset, buf.size - offset)
                if (n <= 0) break
                offset += n
            }
            buf.copyOf(offset)
        } ?: ByteArray(0)
    }

    private data class UriFileStats(
        val displayName: String? = null,
        val sizeBytes: Long? = null,
        val lastModifiedMillis: Long? = null,
        val mimeType: String? = null,
    )

    private fun queryUriStats(uri: Uri): UriFileStats {
        val mime = runCatching { resolver.getType(uri) }.getOrNull()
        var name: String? = null
        var size: Long? = null
        var lastMod: Long? = null
        runCatching {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    val modIdx = cursor.getColumnIndex("last_modified")
                    if (modIdx >= 0 && !cursor.isNull(modIdx)) lastMod = cursor.getLong(modIdx)
                }
            }
        }
        return UriFileStats(name, size, lastMod, mime)
    }

    private fun hasSufficientDiskSpace(requiredBytes: Long): Boolean {
        return runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.availableBytes >= requiredBytes
        }.getOrDefault(true)
    }

    private fun notifyMediaScannerIfPossible(uri: Uri) {
        if (uri.scheme == "file") {
            uri.path?.let { path ->
                MediaScannerConnection.scanFile(appContext, arrayOf(path), null, null)
            }
        }
    }

    companion object {
        private const val TAG = "TagLibAudioBackend"
    }
}
