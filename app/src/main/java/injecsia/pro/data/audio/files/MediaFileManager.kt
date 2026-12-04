package injecsia.pro.data.audio.files

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.FileConflictStrategy
import injecsia.pro.core.model.FileOperationOutcome
import injecsia.pro.core.model.FileOperationStatus
import injecsia.pro.core.model.SafDirectoryListing
import injecsia.pro.core.model.SafDocumentCapability
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.PlaybackRepository
import injecsia.pro.data.audio.tag.TagDiffAndPlanner
import injecsia.pro.data.local.FavoriteDao
import injecsia.pro.data.local.PlaylistDao
import injecsia.pro.data.local.RatingDao
import injecsia.pro.data.local.TagAuditDao
import injecsia.pro.data.local.TagAuditEntity
import injecsia.pro.media.artwork.AudioArtworkLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface FileManagerConsentResult {
    data class Completed(val outcome: FileOperationOutcome) : FileManagerConsentResult
    data class NeedsConsent(val intentSender: IntentSender, val message: String) : FileManagerConsentResult
}

class MediaFileManager(
    context: Context,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playbackRepository: PlaybackRepository,
    private val playlistDao: PlaylistDao,
    private val favoriteDao: FavoriteDao,
    private val ratingDao: RatingDao,
    private val tagAuditDao: TagAuditDao,
) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    suspend fun listSafDirectory(
        treeUriString: String,
        directoryUriString: String? = null,
    ): SafDirectoryListing = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val targetDirUri = if (directoryUriString.isNullOrBlank()) {
                val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
            } else {
                Uri.parse(directoryUriString)
            }

            val dirDocId = DocumentsContract.getDocumentId(targetDirUri)
            val selfCap = querySingleDocumentCapability(targetDirUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)

            val entries = mutableListOf<SafDocumentCapability>()
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_FLAGS,
            )

            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val flagsCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)

                while (cursor.moveToNext()) {
                    if (idCol < 0) continue
                    val childId = cursor.getString(idCol).orEmpty()
                    if (childId.isBlank()) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val mod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    val flags = if (flagsCol >= 0 && !cursor.isNull(flagsCol)) cursor.getInt(flagsCol) else 0
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId).toString()
                    entries.add(buildCapability(childUri, name, mime, size, mod, flags))
                }
            }

            val sorted = entries.sortedWith(
                compareByDescending<SafDocumentCapability> { it.isDirectory }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.displayName },
            )

            SafDirectoryListing(
                treeUri = treeUriString,
                directoryUri = targetDirUri.toString(),
                directoryName = selfCap?.displayName ?: "Qovluq",
                capabilities = selfCap,
                entries = sorted,
            )
        }.getOrElse { error ->
            SafDirectoryListing(
                treeUri = treeUriString,
                directoryUri = directoryUriString ?: treeUriString,
                directoryName = "Qovluq",
                capabilities = null,
                entries = emptyList(),
                errorMessage = error.localizedMessage ?: "Qovluq oxuna bilmədi.",
            )
        }
    }

    suspend fun renameTrack(
        track: AudioTrack,
        requestedNewName: String,
    ): FileManagerConsentResult = withContext(Dispatchers.IO) {
        val safeName = TagDiffAndPlanner.buildSafeRenamedFileName(
            requestedBaseOrFullName = requestedNewName,
            originalDisplayName = track.displayName,
        ).getOrElse { err ->
            return@withContext FileManagerConsentResult.Completed(
                FileOperationOutcome(
                    status = FileOperationStatus.FAILED,
                    message = err.localizedMessage ?: "Yanlış fayl adı.",
                ),
            )
        }

        if (safeName.equals(track.displayName, ignoreCase = false)) {
            return@withContext FileManagerConsentResult.Completed(
                FileOperationOutcome(
                    status = FileOperationStatus.SKIPPED,
                    message = "Ad dəyişməyib.",
                ),
            )
        }

        val uri = Uri.parse(track.contentUri)
        if (track.sourceType == AudioSourceType.SAF) {
            val cap = querySingleDocumentCapability(uri)
            if (cap != null && !cap.supportsRename) {
                return@withContext FileManagerConsentResult.Completed(
                    FileOperationOutcome(
                        status = FileOperationStatus.FAILED,
                        message = "Bu SAF provayderi ad dəyişdirməni (FLAG_SUPPORTS_RENAME) dəstəkləmir.",
                    ),
                )
            }
            if (!track.sourceRootUri.isNullOrBlank()) {
                val siblings = listSiblingNames(track.contentUri, track.sourceRootUri)
                if (siblings.any { it.equals(safeName, ignoreCase = true) }) {
                    return@withContext FileManagerConsentResult.Completed(
                        FileOperationOutcome(
                            status = FileOperationStatus.CONFLICT_DETECTED,
                            message = "\"$safeName\" adlı fayl bu qovluqda artıq mövcuddur.",
                            conflictTargetName = safeName,
                        ),
                    )
                }
            }

            return@withContext runCatching {
                val renamedUri = DocumentsContract.renameDocument(resolver, uri, safeName)
                    ?: error("Fayl adı dəyişdirilə bilmədi.")
                val newUriStr = renamedUri.toString()
                relinkTrackUriEverywhere(track, newUriStr, safeName)
                recordFileAudit("FILE_RENAME", newUriStr, safeName, "SUCCESS", "${track.displayName} -> $safeName", null)
                FileManagerConsentResult.Completed(
                    FileOperationOutcome(
                        status = FileOperationStatus.SUCCESS,
                        message = "\"$safeName\" olaraq ad dəyişdirildi.",
                        affectedUri = track.contentUri,
                        newUri = newUriStr,
                        newDisplayName = safeName,
                    ),
                )
            }.getOrElse { err ->
                recordFileAudit("FILE_RENAME", track.contentUri, track.displayName, "FAILED", "${track.displayName} -> $safeName", err.localizedMessage)
                FileManagerConsentResult.Completed(
                    FileOperationOutcome(
                        status = FileOperationStatus.FAILED,
                        message = err.localizedMessage ?: "Ad dəyişdirmə alınmadı.",
                    ),
                )
            }
        } else {
            return@withContext try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                }
                val rows = resolver.update(uri, values, null, null)
                if (rows > 0) {
                    relinkTrackUriEverywhere(track, track.contentUri, safeName)
                    recordFileAudit("FILE_RENAME", track.contentUri, safeName, "SUCCESS", "${track.displayName} -> $safeName", null)
                    FileManagerConsentResult.Completed(
                        FileOperationOutcome(
                            status = FileOperationStatus.SUCCESS,
                            message = "\"$safeName\" olaraq ad dəyişdirildi.",
                            affectedUri = track.contentUri,
                            newUri = track.contentUri,
                            newDisplayName = safeName,
                        ),
                    )
                } else {
                    FileManagerConsentResult.Completed(
                        FileOperationOutcome(
                            status = FileOperationStatus.FAILED,
                            message = "MediaStore fayl adını yeniləyə bilmədi.",
                        ),
                    )
                }
            } catch (sec: SecurityException) {
                buildWriteConsentOrFailure(uri, sec)
            } catch (t: Throwable) {
                FileManagerConsentResult.Completed(
                    FileOperationOutcome(
                        status = FileOperationStatus.FAILED,
                        message = t.localizedMessage ?: "MediaStore ad dəyişdirmə xətası.",
                    ),
                )
            }
        }
    }

    suspend fun copyTrackToSafFolder(
        track: AudioTrack,
        destTreeUri: Uri,
        destDirectoryUri: Uri? = null,
        conflictStrategy: FileConflictStrategy? = null,
    ): FileOperationOutcome = withContext(Dispatchers.IO) {
        val targetParentUri = destDirectoryUri ?: run {
            val rootDocId = DocumentsContract.getTreeDocumentId(destTreeUri)
            DocumentsContract.buildDocumentUriUsingTree(destTreeUri, rootDocId)
        }
        val listing = listSafDirectory(destTreeUri.toString(), targetParentUri.toString())
        val existingByNameLower = listing.entries.associateBy { it.displayName.lowercase(Locale.US) }

        val desiredLower = track.displayName.lowercase(Locale.US)
        val existingMatch = existingByNameLower[desiredLower]

        var finalFileName = track.displayName
        var overwriteUri: Uri? = null

        if (existingMatch != null) {
            when (conflictStrategy) {
                null -> {
                    return@withContext FileOperationOutcome(
                        status = FileOperationStatus.CONFLICT_DETECTED,
                        message = "\"${track.displayName}\" hədəf qovluqda artıq var.",
                        conflictTargetName = track.displayName,
                    )
                }
                FileConflictStrategy.SKIP -> {
                    return@withContext FileOperationOutcome(
                        status = FileOperationStatus.SKIPPED,
                        message = "Mövcud fayl ötürüldü: ${track.displayName}",
                    )
                }
                FileConflictStrategy.AUTO_RENAME -> {
                    finalFileName = TagDiffAndPlanner.resolveConflictAutoRename(
                        desiredName = track.displayName,
                        existingNamesLower = existingByNameLower.keys,
                    )
                }
                FileConflictStrategy.OVERWRITE -> {
                    overwriteUri = Uri.parse(existingMatch.documentUri)
                }
            }
        }

        val srcUri = Uri.parse(track.contentUri)
        val srcSize = querySize(srcUri) ?: track.fileSizeBytes

        var createdNewDoc = false
        val targetUri: Uri = overwriteUri ?: run {
            val created = runCatching {
                DocumentsContract.createDocument(
                    resolver,
                    targetParentUri,
                    track.mimeType.ifBlank { "audio/*" },
                    finalFileName,
                )
            }.getOrNull() ?: return@withContext FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = "Hədəf qovluqda yeni fayl yaradıla bilmədi (yazma icazəsini yoxlayın).",
            )
            createdNewDoc = true
            created
        }

        return@withContext runCatching {
            var copiedBytes = 0L
            resolver.openInputStream(srcUri)?.use { input ->
                resolver.openOutputStream(targetUri, "wt")?.use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read = input.read(buffer)
                    while (read >= 0) {
                        if (read > 0) {
                            output.write(buffer, 0, read)
                            copiedBytes += read
                        }
                        read = input.read(buffer)
                    }
                    output.flush()
                } ?: error("Hədəf fayla yazmaq mümkün olmadı.")
            } ?: error("Mənbə fayl oxuna bilmədi.")

            if (srcSize > 0L && copiedBytes != srcSize) {
                if (createdNewDoc) runCatching { DocumentsContract.deleteDocument(resolver, targetUri) }
                error("Kopyalanmış ölçü uyğun gəlmir ($copiedBytes / $srcSize B).")
            }

            recordFileAudit("FILE_COPY", targetUri.toString(), finalFileName, "SUCCESS", "${track.displayName} -> $finalFileName ($copiedBytes B)", null)
            mediaLibraryRepository.rescanLibrary()
            FileOperationOutcome(
                status = FileOperationStatus.SUCCESS,
                message = "\"$finalFileName\" uğurla kopyalandı ($copiedBytes bayt doğrulandı).",
                affectedUri = track.contentUri,
                newUri = targetUri.toString(),
                newDisplayName = finalFileName,
                verifiedBytes = copiedBytes,
            )
        }.getOrElse { err ->
            if (createdNewDoc) runCatching { DocumentsContract.deleteDocument(resolver, targetUri) }
            recordFileAudit("FILE_COPY", track.contentUri, track.displayName, "FAILED", finalFileName, err.localizedMessage)
            FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = err.localizedMessage ?: "Kopyalama xətası.",
            )
        }
    }

    suspend fun moveTrackToSafFolder(
        track: AudioTrack,
        destTreeUri: Uri,
        destDirectoryUri: Uri? = null,
        conflictStrategy: FileConflictStrategy? = null,
    ): FileManagerConsentResult = withContext(Dispatchers.IO) {
        val targetParentUri = destDirectoryUri ?: run {
            val rootDocId = DocumentsContract.getTreeDocumentId(destTreeUri)
            DocumentsContract.buildDocumentUriUsingTree(destTreeUri, rootDocId)
        }

        // Fast native SAF move when source is in same SAF tree & supports move & no name conflict
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            track.sourceType == AudioSourceType.SAF &&
            track.sourceRootUri == destTreeUri.toString() &&
            conflictStrategy == null
        ) {
            val srcUri = Uri.parse(track.contentUri)
            val srcCap = querySingleDocumentCapability(srcUri)
            val listing = listSafDirectory(destTreeUri.toString(), targetParentUri.toString())
            val hasConflict = listing.entries.any { it.displayName.equals(track.displayName, ignoreCase = true) }
            if (hasConflict) {
                return@withContext FileManagerConsentResult.Completed(
                    FileOperationOutcome(
                        status = FileOperationStatus.CONFLICT_DETECTED,
                        message = "\"${track.displayName}\" hədəf qovluqda artıq var.",
                        conflictTargetName = track.displayName,
                    ),
                )
            }
            if (srcCap?.supportsMove == true) {
                val srcParent = resolveSafParentDocUri(srcUri, destTreeUri)
                if (srcParent != null) {
                    val movedUri = runCatching {
                        DocumentsContract.moveDocument(resolver, srcUri, srcParent, targetParentUri)
                    }.getOrNull()
                    if (movedUri != null) {
                        relinkTrackUriEverywhere(track, movedUri.toString(), track.displayName)
                        recordFileAudit("FILE_MOVE", movedUri.toString(), track.displayName, "SUCCESS", "Native SAF move -> ${listing.directoryName}", null)
                        mediaLibraryRepository.rescanLibrary()
                        return@withContext FileManagerConsentResult.Completed(
                            FileOperationOutcome(
                                status = FileOperationStatus.SUCCESS,
                                message = "\"${track.displayName}\" köçürüldü.",
                                affectedUri = track.contentUri,
                                newUri = movedUri.toString(),
                                newDisplayName = track.displayName,
                            ),
                        )
                    }
                }
            }
        }

        // Safe Copy -> Byte Verify -> Delete Source
        val copyResult = copyTrackToSafFolder(track, destTreeUri, targetParentUri, conflictStrategy)
        if (copyResult.status != FileOperationStatus.SUCCESS) {
            return@withContext FileManagerConsentResult.Completed(copyResult)
        }

        val newUri = copyResult.newUri ?: return@withContext FileManagerConsentResult.Completed(copyResult)
        val newName = copyResult.newDisplayName ?: track.displayName

        return@withContext when (val delRes = deleteSingleSourceAfterVerifiedCopy(track)) {
            is FileManagerConsentResult.NeedsConsent -> {
                relinkTrackUriEverywhere(track, newUri, newName)
                delRes
            }
            is FileManagerConsentResult.Completed -> {
                if (delRes.outcome.status == FileOperationStatus.SUCCESS) {
                    relinkTrackUriEverywhere(track, newUri, newName)
                    recordFileAudit("FILE_MOVE", newUri, newName, "SUCCESS", "${track.displayName} -> $newName", null)
                    FileManagerConsentResult.Completed(
                        copyResult.copy(
                            message = "\"$newName\" köçürüldü və mənbə fayl təhlükəsiz silindi.",
                        ),
                    )
                } else {
                    relinkTrackUriEverywhere(track, newUri, newName)
                    FileManagerConsentResult.Completed(
                        copyResult.copy(
                            message = "Surət yaradıldı, lakin mənbə silinmədi: ${delRes.outcome.message}",
                        ),
                    )
                }
            }
        }
    }

    suspend fun requestDeleteTracks(tracks: List<AudioTrack>): FileManagerConsentResult = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) {
            return@withContext FileManagerConsentResult.Completed(
                FileOperationOutcome(FileOperationStatus.SKIPPED, "Fayl seçilməyib."),
            )
        }

        val mediaStoreTracks = tracks.filter { it.sourceType == AudioSourceType.MEDIA_STORE }
        val safTracks = tracks.filter { it.sourceType == AudioSourceType.SAF }

        var deletedSafCount = 0
        val failedMessages = mutableListOf<String>()
        val deletedUris = mutableSetOf<String>()

        for (track in safTracks) {
            val uri = Uri.parse(track.contentUri)
            val cap = querySingleDocumentCapability(uri)
            if (cap != null && !cap.supportsDelete) {
                failedMessages.add("${track.displayName}: provayder silməni dəstəkləmir.")
                continue
            }
            val deleted = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
            if (deleted) {
                deletedSafCount++
                deletedUris.add(track.contentUri)
                recordFileAudit("FILE_DELETE", track.contentUri, track.displayName, "SUCCESS", "SAF fayl silindi", null)
            } else {
                failedMessages.add("${track.displayName}: silinmədi.")
            }
        }

        if (deletedUris.isNotEmpty()) {
            finalizeDeletedUris(deletedUris)
        }

        if (mediaStoreTracks.isNotEmpty()) {
            val uris = mediaStoreTracks.map { Uri.parse(it.contentUri) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = runCatching {
                    MediaStore.createDeleteRequest(resolver, uris)
                }.getOrNull()
                if (pendingIntent != null) {
                    return@withContext FileManagerConsentResult.NeedsConsent(
                        intentSender = pendingIntent.intentSender,
                        message = "MediaStore fayllarını silmək üçün Android sistem təsdiqi tələb olunur.",
                    )
                }
            }
            var deletedMs = 0
            for (msTrack in mediaStoreTracks) {
                val uri = Uri.parse(msTrack.contentUri)
                val rows = runCatching { resolver.delete(uri, null, null) }.getOrDefault(0)
                if (rows > 0) {
                    deletedMs++
                    deletedUris.add(msTrack.contentUri)
                    recordFileAudit("FILE_DELETE", msTrack.contentUri, msTrack.displayName, "SUCCESS", "MediaStore silindi", null)
                } else {
                    failedMessages.add("${msTrack.displayName}: silinmədi.")
                }
            }
            if (deletedUris.isNotEmpty()) finalizeDeletedUris(deletedUris)
            return@withContext FileManagerConsentResult.Completed(
                FileOperationOutcome(
                    status = if (failedMessages.isEmpty()) FileOperationStatus.SUCCESS else FileOperationStatus.FAILED,
                    message = "Silindi: ${deletedSafCount + deletedMs}. ${failedMessages.joinToString("; ")}".trim(),
                ),
            )
        }

        FileManagerConsentResult.Completed(
            FileOperationOutcome(
                status = if (failedMessages.isEmpty()) FileOperationStatus.SUCCESS else FileOperationStatus.FAILED,
                message = if (failedMessages.isEmpty()) {
                    "$deletedSafCount fayl silindi."
                } else {
                    "Silindi: $deletedSafCount. ${failedMessages.joinToString("; ")}"
                },
            ),
        )
    }

    suspend fun finalizeDeletedUris(uris: Set<String>) = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext
        uris.forEach { AudioArtworkLoader.invalidateTrack(it) }
        mediaLibraryRepository.removeTracksInMemory(uris)
        withContext(Dispatchers.Main.immediate) {
            playbackRepository.removeUrisFromQueue(uris)
        }
        uris.forEach { uri ->
            recordFileAudit("FILE_DELETE", uri, uri.substringAfterLast('/'), "SUCCESS", "Silmə tamamlandı", null)
        }
        mediaLibraryRepository.rescanLibrary()
    }

    suspend fun createSafFolder(
        parentDirectoryUri: String,
        folderName: String,
    ): FileOperationOutcome = withContext(Dispatchers.IO) {
        val clean = folderName.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
            return@withContext FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = "Etibarlı qovluq adı daxil edin.",
            )
        }
        val parentUri = Uri.parse(parentDirectoryUri)
        val cap = querySingleDocumentCapability(parentUri)
        if (cap != null && !cap.supportsCreateChild) {
            return@withContext FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = "Bu qovluq daxilində yeni qovluq yaratmaq icazəsi yoxdur.",
            )
        }
        return@withContext runCatching {
            val created = DocumentsContract.createDocument(
                resolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                clean,
            ) ?: error("Qovluq yaradıla bilmədi.")
            recordFileAudit("FOLDER_CREATE", created.toString(), clean, "SUCCESS", "Qovluq yaradıldı", null)
            FileOperationOutcome(
                status = FileOperationStatus.SUCCESS,
                message = "\"$clean\" qovluğu yaradıldı.",
                newUri = created.toString(),
                newDisplayName = clean,
            )
        }.getOrElse { err ->
            FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = err.localizedMessage ?: "Qovluq yaratma xətası.",
            )
        }
    }

    suspend fun renameSafFolder(
        directoryUri: String,
        newName: String,
    ): FileOperationOutcome = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
            return@withContext FileOperationOutcome(FileOperationStatus.FAILED, "Etibarlı qovluq adı daxil edin.")
        }
        val uri = Uri.parse(directoryUri)
        return@withContext runCatching {
            val renamed = DocumentsContract.renameDocument(resolver, uri, clean)
                ?: error("Qovluq adı dəyişdirilə bilmədi.")
            recordFileAudit("FOLDER_RENAME", renamed.toString(), clean, "SUCCESS", "Qovluq adı dəyişdirildi -> $clean", null)
            mediaLibraryRepository.rescanLibrary()
            FileOperationOutcome(
                status = FileOperationStatus.SUCCESS,
                message = "Qovluq adı \"$clean\" olaraq yeniləndi.",
                affectedUri = directoryUri,
                newUri = renamed.toString(),
                newDisplayName = clean,
            )
        }.getOrElse { err ->
            FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = err.localizedMessage ?: "Qovluq adını dəyişmək mümkün olmadı.",
            )
        }
    }

    suspend fun deleteEmptySafFolder(
        treeUriString: String,
        directoryUriString: String,
    ): FileOperationOutcome = withContext(Dispatchers.IO) {
        val listing = listSafDirectory(treeUriString, directoryUriString)
        if (listing.entries.isNotEmpty()) {
            return@withContext FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = "Qovluq boş deyil (${listing.entries.size} element). Təhlükəsizlik üçün yalnız boş qovluqlar silinə bilər.",
            )
        }
        val deleted = runCatching {
            DocumentsContract.deleteDocument(resolver, Uri.parse(directoryUriString))
        }.getOrDefault(false)
        return@withContext if (deleted) {
            recordFileAudit("FOLDER_DELETE", directoryUriString, listing.directoryName, "SUCCESS", "Boş qovluq silindi", null)
            FileOperationOutcome(
                status = FileOperationStatus.SUCCESS,
                message = "\"${listing.directoryName}\" boş qovluğu silindi.",
                affectedUri = directoryUriString,
            )
        } else {
            FileOperationOutcome(
                status = FileOperationStatus.FAILED,
                message = "Boş qovluğu silmək mümkün olmadı.",
            )
        }
    }

    suspend fun copySafFolderContents(
        sourceTreeUri: String,
        sourceDirectoryUri: String,
        destTreeUri: String,
        destParentDirectoryUri: String,
        conflictStrategy: FileConflictStrategy = FileConflictStrategy.AUTO_RENAME,
    ): FileOperationOutcome = withContext(Dispatchers.IO) {
        val srcListing = listSafDirectory(sourceTreeUri, sourceDirectoryUri)
        if (srcListing.errorMessage != null) {
            return@withContext FileOperationOutcome(FileOperationStatus.FAILED, srcListing.errorMessage)
        }
        val createdDir = createSafFolder(destParentDirectoryUri, srcListing.directoryName)
        if (createdDir.status != FileOperationStatus.SUCCESS || createdDir.newUri == null) {
            return@withContext createdDir
        }

        val destSubDirUri = Uri.parse(createdDir.newUri)
        val destTree = Uri.parse(destTreeUri)
        var copiedCount = 0
        var failedCount = 0

        for (entry in srcListing.entries) {
            if (entry.isDirectory) continue
            val stubTrack = AudioTrack(
                id = entry.documentUri,
                contentUri = entry.documentUri,
                title = entry.displayName,
                artist = "",
                album = "",
                albumArtist = "",
                genre = "",
                durationMillis = 0L,
                fileSizeBytes = entry.sizeBytes,
                mimeType = entry.mimeType.ifBlank { "application/octet-stream" },
                displayName = entry.displayName,
                dateAddedSeconds = entry.lastModifiedMillis / 1000L,
                trackNumber = 0,
                folderName = srcListing.directoryName,
                folderKey = sourceDirectoryUri,
                sourceType = AudioSourceType.SAF,
                sourceRootUri = sourceTreeUri,
            )
            val res = copyTrackToSafFolder(stubTrack, destTree, destSubDirUri, conflictStrategy)
            if (res.status == FileOperationStatus.SUCCESS) copiedCount++ else failedCount++
        }

        FileOperationOutcome(
            status = if (failedCount == 0) FileOperationStatus.SUCCESS else FileOperationStatus.FAILED,
            message = "\"${srcListing.directoryName}\" kopyalandı: $copiedCount fayl uğurlu, $failedCount xəta.",
            newUri = createdDir.newUri,
        )
    }

    private suspend fun deleteSingleSourceAfterVerifiedCopy(track: AudioTrack): FileManagerConsentResult {
        val uri = Uri.parse(track.contentUri)
        if (track.sourceType == AudioSourceType.SAF) {
            val ok = runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
            return FileManagerConsentResult.Completed(
                if (ok) {
                    FileOperationOutcome(FileOperationStatus.SUCCESS, "Mənbə silindi")
                } else {
                    FileOperationOutcome(FileOperationStatus.FAILED, "SAF mənbə faylı silinə bilmədi.")
                },
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pending = runCatching { MediaStore.createDeleteRequest(resolver, listOf(uri)) }.getOrNull()
            if (pending != null) {
                return FileManagerConsentResult.NeedsConsent(
                    intentSender = pending.intentSender,
                    message = "Mənbə faylını köçürmədən sonra silmək üçün Android icazəsi tələb olunur.",
                )
            }
        }
        val rows = runCatching { resolver.delete(uri, null, null) }.getOrDefault(0)
        return FileManagerConsentResult.Completed(
            if (rows > 0) FileOperationOutcome(FileOperationStatus.SUCCESS, "Silindi")
            else FileOperationOutcome(FileOperationStatus.FAILED, "MediaStore mənbə silinmədi."),
        )
    }

    private fun buildWriteConsentOrFailure(uri: Uri, sec: SecurityException): FileManagerConsentResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pending = runCatching { MediaStore.createWriteRequest(resolver, listOf(uri)) }.getOrNull()
            if (pending != null) {
                return FileManagerConsentResult.NeedsConsent(
                    intentSender = pending.intentSender,
                    message = "MediaStore faylını dəyişdirmək üçün icazə tələb olunur.",
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
            return FileManagerConsentResult.NeedsConsent(
                intentSender = sec.userAction.actionIntent.intentSender,
                message = "Fayl dəyişikliyi üçün icazə tələb olunur.",
            )
        }
        return FileManagerConsentResult.Completed(
            FileOperationOutcome(FileOperationStatus.FAILED, "Fayla yazma icazəsi rədd edildi."),
        )
    }

    private suspend fun relinkTrackUriEverywhere(
        oldTrack: AudioTrack,
        newUri: String,
        newDisplayName: String,
    ) {
        val oldUri = oldTrack.contentUri
        playlistDao.updateTrackUriAcrossPlaylists(oldUri, newUri, newDisplayName)
        if (newUri != oldUri) {
            runCatching { favoriteDao.updateFavoriteTrackUri(oldUri, newUri) }
            runCatching { ratingDao.updateRatingTrackUri(oldUri, newUri) }
            tagAuditDao.updateTrackUriInAudits(oldUri, newUri, newDisplayName)
            tagAuditDao.updateTrackUriInSnapshots(oldUri, newUri)
        }
        val updated = oldTrack.copy(
            contentUri = newUri,
            displayName = newDisplayName,
        )
        AudioArtworkLoader.invalidateTrack(oldUri)
        AudioArtworkLoader.invalidateTrack(newUri)
        mediaLibraryRepository.updateTrackInMemory(oldUri, updated)
        withContext(Dispatchers.Main.immediate) {
            playbackRepository.refreshTrackInQueue(oldUri, updated)
        }
    }

    private fun querySingleDocumentCapability(docUri: Uri): SafDocumentCapability? {
        return runCatching {
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_FLAGS,
            )
            resolver.query(docUri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val name = cursor.getString(0).orEmpty()
                val mime = cursor.getString(1).orEmpty()
                val size = if (!cursor.isNull(2)) cursor.getLong(2) else 0L
                val mod = if (!cursor.isNull(3)) cursor.getLong(3) else 0L
                val flags = if (!cursor.isNull(4)) cursor.getInt(4) else 0
                buildCapability(docUri.toString(), name, mime, size, mod, flags)
            }
        }.getOrNull()
    }

    private fun buildCapability(
        docUri: String,
        name: String,
        mime: String,
        size: Long,
        mod: Long,
        flags: Int,
    ): SafDocumentCapability {
        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
        return SafDocumentCapability(
            documentUri = docUri,
            displayName = name,
            mimeType = mime,
            isDirectory = isDir,
            sizeBytes = size,
            lastModifiedMillis = mod,
            supportsWrite = (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0,
            supportsDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0,
            supportsRename = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0,
            supportsMove = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                (flags and DocumentsContract.Document.FLAG_SUPPORTS_MOVE) != 0
            } else {
                false
            },
            supportsCreateChild = isDir && (flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0,
        )
    }

    private fun resolveSafParentDocUri(docUri: Uri, treeUri: Uri): Uri? {
        return runCatching {
            val docId = DocumentsContract.getDocumentId(docUri)
            val parentId = docId.substringBeforeLast('/', "")
            val effective = if (parentId.isNotBlank() && parentId != docId) {
                parentId
            } else {
                DocumentsContract.getTreeDocumentId(treeUri)
            }
            DocumentsContract.buildDocumentUriUsingTree(treeUri, effective)
        }.getOrNull()
    }

    private fun listSiblingNames(trackUriString: String, treeUriString: String): List<String> {
        return runCatching {
            val trackUri = Uri.parse(trackUriString)
            val treeUri = Uri.parse(treeUriString)
            val parentUri = resolveSafParentDocUri(trackUri, treeUri) ?: return emptyList()
            val parentId = DocumentsContract.getDocumentId(parentUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            val names = mutableListOf<String>()
            resolver.query(childrenUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.let { names.add(it) }
                }
            }
            names
        }.getOrDefault(emptyList())
    }

    private fun querySize(uri: Uri): Long? {
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
        }.getOrNull()
    }

    private suspend fun recordFileAudit(
        action: String,
        uri: String,
        name: String,
        status: String,
        detail: String,
        error: String?,
    ) {
        runCatching {
            tagAuditDao.insertAudit(
                TagAuditEntity(
                    batchGroupId = null,
                    trackUri = uri,
                    displayName = name,
                    actionType = action,
                    status = status,
                    changedFieldsJson = detail,
                    errorMessage = error,
                    backupFilePath = null,
                    undoSnapshotId = null,
                    isUndone = false,
                    createdAtMillis = System.currentTimeMillis(),
                ),
            )
        }.onFailure { Log.w(TAG, "Failed writing audit record", it) }
    }

    companion object {
        private const val TAG = "MediaFileManager"
    }
}
