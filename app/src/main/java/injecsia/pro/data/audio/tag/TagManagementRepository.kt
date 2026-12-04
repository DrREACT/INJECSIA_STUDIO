package injecsia.pro.data.audio.tag

import android.content.IntentSender
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.BatchEditResultSummary
import injecsia.pro.core.model.BatchFieldEdit
import injecsia.pro.core.model.BatchFileResultStatus
import injecsia.pro.core.model.BatchTrackOutcome
import injecsia.pro.core.model.TagArtworkEntry
import injecsia.pro.core.model.TagAuditRecord
import injecsia.pro.core.model.TagField
import injecsia.pro.core.model.TechnicalAudioInfo
import injecsia.pro.core.ui.formatDurationMmSs
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.PlaybackRepository
import injecsia.pro.data.local.MetadataSnapshotEntity
import injecsia.pro.data.local.TagAuditDao
import injecsia.pro.data.local.TagAuditEntity
import injecsia.pro.media.artwork.AudioArtworkLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface TagSaveResult {
    data class Success(
        val updatedTrack: AudioTrack,
        val updatedDocument: AudioTagDocument,
        val auditId: Long,
    ) : TagSaveResult

    data class RequiresConsent(
        val intentSender: IntentSender,
        val message: String,
    ) : TagSaveResult

    data class Failure(
        val message: String,
    ) : TagSaveResult
}

class TagManagementRepository(
    private val backend: AudioTagBackend,
    private val tagAuditDao: TagAuditDao,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val playbackRepository: PlaybackRepository,
    private val appFilesDir: File,
) {
    val auditHistory: Flow<List<TagAuditRecord>> = tagAuditDao.observeAuditHistory()
        .map { entities ->
            entities.map { entity ->
                val canRestore = entity.undoSnapshotId != null
                TagAuditRecord(
                    id = entity.id,
                    batchGroupId = entity.batchGroupId,
                    trackUri = entity.trackUri,
                    displayName = entity.displayName,
                    actionType = entity.actionType,
                    status = entity.status,
                    summaryText = TagDiffAndPlanner.summarizeAuditChanges(entity.changedFieldsJson),
                    errorMessage = entity.errorMessage,
                    backupFilePath = entity.backupFilePath,
                    canUndo = canRestore && !entity.isUndone && entity.status in setOf("SUCCESS", "PARTIAL"),
                    canRedo = canRestore && entity.isUndone && entity.status in setOf("SUCCESS", "PARTIAL"),
                    isUndone = entity.isUndone,
                    createdAtMillis = entity.createdAtMillis,
                )
            }
        }

    fun isTrackActivelyPlaying(uri: String): Boolean = playbackRepository.isUriActivelyPlaying(uri)

    fun pauseTrackPlayback(uri: String) = playbackRepository.pauseIfPlayingUri(uri)

    suspend fun loadDocument(track: AudioTrack, includePictures: Boolean = true): Result<AudioTagDocument> {
        return backend.readDocument(track, includePictures)
    }

    fun buildTechnicalInfo(
        track: AudioTrack,
        document: AudioTagDocument?,
    ): TechnicalAudioInfo {
        val dateFmt = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val ext = track.displayName.substringAfterLast('.', "").uppercase(Locale.US).ifBlank { "Unknown" }
        val profile = document?.inspection?.supportProfile
            ?: AudioContainerInspector.profileFor(
                AudioContainerInspector.inspectBytes(ByteArray(0), track.displayName, track.mimeType).containerType,
            )

        val bitrateStr = document?.bitrateKbps?.let { "$it kbps" } ?: "Unknown"
        val srStr = document?.sampleRateHz?.let { "$it Hz" } ?: "Unknown"
        val bitDepthStr = document?.bitDepthBits?.let { "$it bit" } ?: "Unknown"
        val channelsStr = when (document?.channels) {
            1 -> "1 (Mono)"
            2 -> "2 (Stereo)"
            null -> "Unknown"
            else -> "${document.channels} kanal"
        }
        val durationMs = (document?.durationMillis ?: track.durationMillis).coerceAtLeast(0L)
        val durationStr = if (durationMs > 0L) formatDurationMmSs(durationMs) else "Unknown"
        val sizeBytes = document?.fileSizeBytes ?: track.fileSizeBytes
        val sizeStr = if (sizeBytes > 0L) {
            String.format(Locale.US, "%.2f MB (%d B)", sizeBytes / (1024.0 * 1024.0), sizeBytes)
        } else {
            "Unknown"
        }
        val lastModStr = document?.lastModifiedMillis?.takeIf { it > 0L }?.let { dateFmt.format(Date(it)) }
            ?: track.dateAddedSeconds.takeIf { it > 0L }?.let { dateFmt.format(Date(it * 1000L)) }
            ?: "Unknown"

        val metadataStatus = when {
            document == null -> "Oxuma xətası / Məhdud"
            document.fields.values.all { it.isBlank() } -> "Tag boşdur"
            else -> "${document.fields.values.count { it.isNotBlank() }} sahə oxundu (${profile.status.badgeText})"
        }
        val artworkStatus = when {
            document == null -> "Unknown"
            document.pictures.isEmpty() -> "Fayl daxili şəkil yoxdur"
            else -> "${document.pictures.size} şəkil (${document.pictures.first().mimeType}, ${document.pictures.first().sizeBytes / 1024} KB)"
        }

        return TechnicalAudioInfo(
            fileName = track.displayName,
            extension = ext,
            mimeType = document?.mimeType ?: track.mimeType.ifBlank { "Unknown" },
            container = document?.inspection?.containerLabel ?: "Unknown",
            codec = document?.inspection?.codecLabel ?: "Unknown",
            bitrate = bitrateStr,
            sampleRate = srStr,
            bitDepth = bitDepthStr,
            channels = channelsStr,
            duration = durationStr,
            fileSize = sizeStr,
            lastModified = lastModStr,
            fileLocation = document?.locationLabel ?: "${track.sourceType.name} • ${track.folderName}",
            contentUri = track.contentUri,
            tagVersion = document?.inspection?.tagStandard ?: profile.tagStandard,
            metadataStatus = metadataStatus,
            artworkStatus = artworkStatus,
            supportProfile = profile,
        )
    }

    suspend fun saveSingleTrackTags(
        track: AudioTrack,
        originalDoc: AudioTagDocument,
        editedFields: Map<TagField, String>,
        newPictures: List<TagArtworkEntry>?,
        picturesChanged: Boolean,
        keepFileBackup: Boolean,
        batchGroupId: String? = null,
        actionLabel: String = "SINGLE_TAG_EDIT",
    ): TagSaveResult = withContext(Dispatchers.IO) {
        val supported = originalDoc.inspection.supportProfile.supportedFields
        val diffs = TagDiffAndPlanner.computeFieldDiffs(originalDoc.fields, editedFields, supported)
        if (diffs.isEmpty() && !picturesChanged) {
            return@withContext TagSaveResult.Failure("Heç bir dəyişiklik edilməyib.")
        }

        val mergedMap = TagDiffAndPlanner.mergeFieldsOntoRawPropertyMap(
            existingRaw = originalDoc.rawPropertyMap,
            originalFields = originalDoc.fields,
            editedFields = editedFields,
            supportedFields = supported,
        )

        val beforeCoverPath = saveCoverSnapshotBytes(originalDoc.pictures.firstOrNull()?.data, "before")
        val afterCoverPath = if (picturesChanged) {
            saveCoverSnapshotBytes(newPictures?.firstOrNull()?.data, "after")
        } else {
            beforeCoverPath
        }

        when (
            val writeOutcome = backend.writeTagsAndArtwork(
                track = track,
                newRawPropertyMap = mergedMap,
                newPictures = if (picturesChanged) (newPictures ?: emptyList()) else null,
                writePropertyMap = diffs.isNotEmpty(),
                writePictures = picturesChanged,
                keepFileBackup = keepFileBackup,
            )
        ) {
            is TagWriteOutcome.RequiresPlatformConsent -> {
                TagSaveResult.RequiresConsent(
                    intentSender = writeOutcome.intentSender,
                    message = writeOutcome.reason,
                )
            }

            is TagWriteOutcome.Failure -> {
                tagAuditDao.insertAudit(
                    TagAuditEntity(
                        batchGroupId = batchGroupId,
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        actionType = actionLabel,
                        status = "FAILED",
                        changedFieldsJson = TagDiffAndPlanner.serializeDiffSummary(
                            diffs,
                            if (picturesChanged) "Üz qabığı yeniləndi" else null,
                        ),
                        errorMessage = writeOutcome.reason,
                        backupFilePath = null,
                        undoSnapshotId = null,
                        isUndone = false,
                        createdAtMillis = System.currentTimeMillis(),
                    ),
                )
                TagSaveResult.Failure(writeOutcome.reason)
            }

            is TagWriteOutcome.Success -> {
                val now = System.currentTimeMillis()
                val updatedDoc = writeOutcome.updatedDocument
                val snapshotId = tagAuditDao.insertSnapshot(
                    MetadataSnapshotEntity(
                        trackUri = track.contentUri,
                        beforeFieldsJson = TagDiffAndPlanner.serializeFieldMap(originalDoc.fields),
                        afterFieldsJson = TagDiffAndPlanner.serializeFieldMap(updatedDoc.fields),
                        beforeCoverHash = hashBytes(originalDoc.pictures.firstOrNull()?.data),
                        afterCoverHash = hashBytes(updatedDoc.pictures.firstOrNull()?.data),
                        beforeCoverBackupPath = beforeCoverPath,
                        afterCoverBackupPath = afterCoverPath,
                        canRestore = true,
                        createdAtMillis = now,
                    ),
                )
                val auditId = tagAuditDao.insertAudit(
                    TagAuditEntity(
                        batchGroupId = batchGroupId,
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        actionType = actionLabel,
                        status = "SUCCESS",
                        changedFieldsJson = TagDiffAndPlanner.serializeDiffSummary(
                            diffs,
                            if (picturesChanged) {
                                if (newPictures.isNullOrEmpty()) "Üz qabığı silindi" else "Üz qabığı yeniləndi"
                            } else {
                                null
                            },
                        ),
                        errorMessage = null,
                        backupFilePath = writeOutcome.backupFilePath,
                        undoSnapshotId = snapshotId,
                        isUndone = false,
                        createdAtMillis = now,
                    ),
                )

                val updatedTrack = mergeDocIntoAudioTrack(track, updatedDoc)
                syncUpdatedTrackEverywhere(track.contentUri, updatedTrack, updatedDoc.pictures.firstOrNull()?.data)

                TagSaveResult.Success(
                    updatedTrack = updatedTrack,
                    updatedDocument = updatedDoc,
                    auditId = auditId,
                )
            }
        }
    }

    suspend fun applyBatchTagEdits(
        tracks: List<AudioTrack>,
        edits: List<BatchFieldEdit>,
        keepFileBackup: Boolean,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): BatchEditResultSummary = withContext(Dispatchers.IO) {
        val batchGroupId = "batch_${UUID.randomUUID()}"
        val outcomes = mutableListOf<BatchTrackOutcome>()

        tracks.forEachIndexed { index, track ->
            val docResult = backend.readDocument(track, includePictures = true)
            val doc = docResult.getOrNull()
            if (doc == null) {
                val msg = docResult.exceptionOrNull()?.localizedMessage ?: "Fayl oxuna bilmədi."
                tagAuditDao.insertAudit(
                    TagAuditEntity(
                        batchGroupId = batchGroupId,
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        actionType = "BATCH_TAG_EDIT",
                        status = BatchFileResultStatus.FAILED.name,
                        changedFieldsJson = "[]",
                        errorMessage = msg,
                        createdAtMillis = System.currentTimeMillis(),
                    ),
                )
                outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.FAILED,
                        updatedFieldsCount = 0,
                        message = msg,
                    ),
                )
                onProgress(index + 1, tracks.size)
                return@forEachIndexed
            }

            val plan = TagDiffAndPlanner.buildBatchPlanForTrack(
                track = track,
                originalFields = doc.fields,
                batchEdits = edits,
                supportProfile = doc.inspection.supportProfile,
            )

            if (plan.statusPreview == BatchFileResultStatus.SKIPPED || plan.diffs.isEmpty()) {
                outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.SKIPPED,
                        updatedFieldsCount = 0,
                        message = plan.reason ?: "Ötürüldü",
                    ),
                )
                onProgress(index + 1, tracks.size)
                return@forEachIndexed
            }

            val editedFields = doc.fields.toMutableMap()
            for (diff in plan.diffs) {
                editedFields[diff.field] = diff.newValue
            }

            when (
                val saveRes = saveSingleTrackTags(
                    track = track,
                    originalDoc = doc,
                    editedFields = editedFields,
                    newPictures = null,
                    picturesChanged = false,
                    keepFileBackup = keepFileBackup,
                    batchGroupId = batchGroupId,
                    actionLabel = "BATCH_TAG_EDIT",
                )
            ) {
                is TagSaveResult.Success -> {
                    val status = if (plan.unsupportedRequestedFields.isNotEmpty()) {
                        BatchFileResultStatus.PARTIAL
                    } else {
                        BatchFileResultStatus.SUCCESS
                    }
                    outcomes.add(
                        BatchTrackOutcome(
                            trackUri = track.contentUri,
                            displayName = track.displayName,
                            status = status,
                            updatedFieldsCount = plan.diffs.size,
                            message = plan.reason ?: "${plan.diffs.size} sahə yeniləndi.",
                        ),
                    )
                }

                is TagSaveResult.RequiresConsent -> {
                    outcomes.add(
                        BatchTrackOutcome(
                            trackUri = track.contentUri,
                            displayName = track.displayName,
                            status = BatchFileResultStatus.FAILED,
                            updatedFieldsCount = 0,
                            message = "Android sistem yazma icazəsi tələb edir (fərdi redaktə ilə icazə verin).",
                        ),
                    )
                }

                is TagSaveResult.Failure -> {
                    outcomes.add(
                        BatchTrackOutcome(
                            trackUri = track.contentUri,
                            displayName = track.displayName,
                            status = BatchFileResultStatus.FAILED,
                            updatedFieldsCount = 0,
                            message = saveRes.message,
                        ),
                    )
                }
            }
            onProgress(index + 1, tracks.size)
        }

        BatchEditResultSummary(
            batchGroupId = batchGroupId,
            totalCount = tracks.size,
            successCount = outcomes.count { it.status == BatchFileResultStatus.SUCCESS },
            partialCount = outcomes.count { it.status == BatchFileResultStatus.PARTIAL },
            failedCount = outcomes.count { it.status == BatchFileResultStatus.FAILED },
            skippedCount = outcomes.count { it.status == BatchFileResultStatus.SKIPPED },
            outcomes = outcomes,
        )
    }

    suspend fun applyCoverArtToTracks(
        tracks: List<AudioTrack>,
        artworkEntry: TagArtworkEntry?,
        keepFileBackup: Boolean,
    ): BatchEditResultSummary = withContext(Dispatchers.IO) {
        val batchGroupId = "cover_${UUID.randomUUID()}"
        val outcomes = mutableListOf<BatchTrackOutcome>()

        for (track in tracks) {
            val doc = backend.readDocument(track, includePictures = true).getOrNull()
            if (doc == null) {
                outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.FAILED,
                        updatedFieldsCount = 0,
                        message = "Fayl oxuna bilmədi.",
                    ),
                )
                continue
            }
            if (!doc.inspection.supportProfile.canWriteArtwork) {
                outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.SKIPPED,
                        updatedFieldsCount = 0,
                        message = "Format üz qabığı yazmanı dəstəkləmir.",
                    ),
                )
                continue
            }

            val picList = if (artworkEntry == null) emptyList() else listOf(artworkEntry)
            when (
                val res = saveSingleTrackTags(
                    track = track,
                    originalDoc = doc,
                    editedFields = doc.fields,
                    newPictures = picList,
                    picturesChanged = true,
                    keepFileBackup = keepFileBackup,
                    batchGroupId = batchGroupId,
                    actionLabel = if (artworkEntry == null) "COVER_REMOVE" else "COVER_UPDATE",
                )
            ) {
                is TagSaveResult.Success -> outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.SUCCESS,
                        updatedFieldsCount = 1,
                        message = if (artworkEntry == null) "Üz qabığı silindi." else "Üz qabığı yazıldı.",
                    ),
                )

                is TagSaveResult.RequiresConsent -> outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.FAILED,
                        updatedFieldsCount = 0,
                        message = res.message,
                    ),
                )

                is TagSaveResult.Failure -> outcomes.add(
                    BatchTrackOutcome(
                        trackUri = track.contentUri,
                        displayName = track.displayName,
                        status = BatchFileResultStatus.FAILED,
                        updatedFieldsCount = 0,
                        message = res.message,
                    ),
                )
            }
        }

        BatchEditResultSummary(
            batchGroupId = batchGroupId,
            totalCount = tracks.size,
            successCount = outcomes.count { it.status == BatchFileResultStatus.SUCCESS },
            partialCount = 0,
            failedCount = outcomes.count { it.status == BatchFileResultStatus.FAILED },
            skippedCount = outcomes.count { it.status == BatchFileResultStatus.SKIPPED },
            outcomes = outcomes,
        )
    }

    suspend fun undoOrRedoAudit(auditId: Long, redo: Boolean): TagSaveResult = withContext(Dispatchers.IO) {
        val audit = tagAuditDao.getAuditById(auditId)
            ?: return@withContext TagSaveResult.Failure("Audit qeydi tapılmadı.")
        val snapshotId = audit.undoSnapshotId
            ?: return@withContext TagSaveResult.Failure("Bu əməliyyat üçün geri qaytarma snapshot-ı yoxdur.")
        val snapshot = tagAuditDao.getSnapshotById(snapshotId)
            ?: return@withContext TagSaveResult.Failure("Snapshot tapılmadı.")
        if (!snapshot.canRestore) {
            return@withContext TagSaveResult.Failure("Bu dəyişikliyi geri qaytarmaq mümkün deyil.")
        }

        val track = mediaLibraryRepository.allTracks.value.firstOrNull { it.contentUri == snapshot.trackUri }
            ?: return@withContext TagSaveResult.Failure("Fayl artıq kitabxanada mövcud deyil (${audit.displayName}).")

        val currentDoc = backend.readDocument(track, includePictures = true).getOrElse {
            return@withContext TagSaveResult.Failure("Fayl oxuna bilmədi: ${it.localizedMessage}")
        }

        val targetFields = TagDiffAndPlanner.deserializeFieldMap(
            if (redo) snapshot.afterFieldsJson else snapshot.beforeFieldsJson,
        )
        val targetCoverPath = if (redo) snapshot.afterCoverBackupPath else snapshot.beforeCoverBackupPath
        val targetCoverHash = if (redo) snapshot.afterCoverHash else snapshot.beforeCoverHash
        val currentCoverHash = hashBytes(currentDoc.pictures.firstOrNull()?.data)

        val coverNeedsChange = targetCoverHash != currentCoverHash
        val targetPics: List<TagArtworkEntry>? = if (coverNeedsChange) {
            if (targetCoverPath.isNullOrBlank()) {
                emptyList()
            } else {
                val file = File(targetCoverPath)
                if (file.exists()) {
                    listOf(
                        TagArtworkEntry(
                            data = file.readBytes(),
                            mimeType = "image/jpeg",
                            pictureType = "Front Cover",
                            description = "Restored Cover",
                        ),
                    )
                } else {
                    emptyList()
                }
            }
        } else {
            null
        }

        val mergedMap = TagDiffAndPlanner.mergeFieldsOntoRawPropertyMap(
            existingRaw = currentDoc.rawPropertyMap,
            originalFields = currentDoc.fields,
            editedFields = targetFields,
            supportedFields = currentDoc.inspection.supportProfile.supportedFields,
        )

        when (
            val outcome = backend.writeTagsAndArtwork(
                track = track,
                newRawPropertyMap = mergedMap,
                newPictures = targetPics,
                writePropertyMap = true,
                writePictures = coverNeedsChange,
                keepFileBackup = false,
            )
        ) {
            is TagWriteOutcome.Success -> {
                tagAuditDao.setAuditUndone(auditId, !redo)
                val updatedTrack = mergeDocIntoAudioTrack(track, outcome.updatedDocument)
                syncUpdatedTrackEverywhere(
                    track.contentUri,
                    updatedTrack,
                    outcome.updatedDocument.pictures.firstOrNull()?.data,
                )
                TagSaveResult.Success(updatedTrack, outcome.updatedDocument, auditId)
            }

            is TagWriteOutcome.RequiresPlatformConsent -> TagSaveResult.RequiresConsent(
                intentSender = outcome.intentSender,
                message = outcome.reason,
            )

            is TagWriteOutcome.Failure -> TagSaveResult.Failure(outcome.reason)
        }
    }

    suspend fun clearAuditHistory() = withContext(Dispatchers.IO) {
        tagAuditDao.clearAuditHistory()
        tagAuditDao.clearSnapshots()
    }

    private fun mergeDocIntoAudioTrack(track: AudioTrack, doc: AudioTagDocument): AudioTrack {
        val f = doc.fields
        return track.copy(
            title = f[TagField.TITLE]?.takeIf { it.isNotBlank() } ?: track.title,
            artist = f[TagField.ARTIST]?.takeIf { it.isNotBlank() } ?: track.artist,
            album = f[TagField.ALBUM]?.takeIf { it.isNotBlank() } ?: track.album,
            albumArtist = f[TagField.ALBUM_ARTIST]?.takeIf { it.isNotBlank() }
                ?: f[TagField.ARTIST]?.takeIf { it.isNotBlank() }
                ?: track.albumArtist,
            genre = f[TagField.GENRE]?.takeIf { it.isNotBlank() } ?: track.genre,
            composer = f[TagField.COMPOSER].orEmpty(),
            year = f[TagField.YEAR]?.take(4)?.toIntOrNull() ?: track.year,
            trackNumber = f[TagField.TRACK_NUMBER]?.toIntOrNull() ?: track.trackNumber,
            fileSizeBytes = doc.fileSizeBytes.takeIf { it > 0L } ?: track.fileSizeBytes,
        )
    }

    private suspend fun syncUpdatedTrackEverywhere(
        oldUri: String,
        updatedTrack: AudioTrack,
        artworkBytes: ByteArray?,
    ) {
        AudioArtworkLoader.invalidateTrack(oldUri)
        if (updatedTrack.contentUri != oldUri) {
            AudioArtworkLoader.invalidateTrack(updatedTrack.contentUri)
        }
        mediaLibraryRepository.updateTrackInMemory(oldUri, updatedTrack)
        withContext(Dispatchers.Main.immediate) {
            playbackRepository.refreshTrackInQueue(oldUri, updatedTrack, artworkBytes)
        }
    }

    private fun saveCoverSnapshotBytes(bytes: ByteArray?, tag: String): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val dir = File(appFilesDir, "cover_snapshots").apply { mkdirs() }
            val file = File(dir, "${tag}_${System.currentTimeMillis()}_${bytes.size}.img")
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    private fun hashBytes(bytes: ByteArray?): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            digest.joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }
}
