package injecsia.pro.feature.audio.tag

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.metadata.ExtendedMetadataReader
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.BatchEditResultSummary
import injecsia.pro.core.model.BatchFieldEdit
import injecsia.pro.core.model.BatchFieldMode
import injecsia.pro.core.model.BatchTrackPlan
import injecsia.pro.core.model.CoverArtCandidate
import injecsia.pro.core.model.CoverArtExportOptions
import injecsia.pro.core.model.ExtendedAudioMetadata
import injecsia.pro.core.model.FieldDiffItem
import injecsia.pro.core.model.TagArtworkEntry
import injecsia.pro.core.model.TagAuditRecord
import injecsia.pro.core.model.TagField
import injecsia.pro.core.model.TechnicalAudioInfo
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.tag.CoverArtManager
import injecsia.pro.data.audio.tag.TagDiffAndPlanner
import injecsia.pro.data.audio.tag.TagManagementRepository
import injecsia.pro.data.audio.tag.TagSaveResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TagEditorUiState(
    val track: AudioTrack? = null,
    val document: AudioTagDocument? = null,
    val editedFields: Map<TagField, String> = emptyMap(),
    val pendingPictures: List<TagArtworkEntry> = emptyList(),
    val picturesChanged: Boolean = false,
    val coverCandidates: List<CoverArtCandidate> = emptyList(),
    val technicalInfo: TechnicalAudioInfo? = null,
    val extendedMetadata: ExtendedAudioMetadata? = null,
    val keepFileBackup: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val showPlaybackConflictPrompt: Boolean = false,
    val pendingIntentSender: IntentSender? = null,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val lastSavedAuditId: Long? = null,
) {
    val diffs: List<FieldDiffItem>
        get() {
            val doc = document ?: return emptyList()
            return TagDiffAndPlanner.computeFieldDiffs(
                original = doc.fields,
                edited = editedFields,
                supportedFields = doc.inspection.supportProfile.supportedFields,
            )
        }

    val hasUnsavedChanges: Boolean
        get() = diffs.isNotEmpty() || picturesChanged
}

data class BatchTagEditorUiState(
    val selectedTracks: List<AudioTrack> = emptyList(),
    val fieldEdits: Map<TagField, BatchFieldEdit> = TagField.entries.associateWith { BatchFieldEdit(it) },
    val trackPlans: List<BatchTrackPlan> = emptyList(),
    val keepFileBackup: Boolean = false,
    val isLoadingPreview: Boolean = false,
    val isApplying: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val resultSummary: BatchEditResultSummary? = null,
    val noticeMessage: String? = null,
)

class TagEditorViewModel(
    application: Application,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val tagRepository: TagManagementRepository,
    private val coverArtManager: CoverArtManager,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(TagEditorUiState())
    val uiState: StateFlow<TagEditorUiState> = _uiState.asStateFlow()

    private val _batchState = MutableStateFlow(BatchTagEditorUiState())
    val batchState: StateFlow<BatchTagEditorUiState> = _batchState.asStateFlow()

    val auditHistory: StateFlow<List<TagAuditRecord>> = tagRepository.auditHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val allTracks: StateFlow<List<AudioTrack>> = mediaLibraryRepository.allTracks

    private var pendingRetryAction: (suspend () -> Unit)? = null

    fun loadTrackByUri(trackUri: String) {
        val track = mediaLibraryRepository.allTracks.value.firstOrNull { it.contentUri == trackUri }
        if (track == null) {
            _uiState.value = TagEditorUiState(errorMessage = "Mahnı kitabxanada tapılmadı.")
            return
        }
        loadTrack(track)
    }

    fun loadTrack(track: AudioTrack) {
        viewModelScope.launch {
            _uiState.value = TagEditorUiState(track = track, isLoading = true)
            val result = tagRepository.loadDocument(track, includePictures = true)
            result.onSuccess { doc ->
                val candidates = coverArtManager.discoverCoverArtCandidates(track, doc)
                val techInfo = tagRepository.buildTechnicalInfo(track, doc)
                val extMeta = ExtendedMetadataReader.extractFromDocument(doc)
                _uiState.value = TagEditorUiState(
                    track = track,
                    document = doc,
                    editedFields = doc.fields,
                    pendingPictures = doc.pictures,
                    picturesChanged = false,
                    coverCandidates = candidates,
                    technicalInfo = techInfo,
                    extendedMetadata = extMeta,
                    isLoading = false,
                )
            }.onFailure { err ->
                val techInfo = tagRepository.buildTechnicalInfo(track, null)
                _uiState.value = TagEditorUiState(
                    track = track,
                    technicalInfo = techInfo,
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "Metadata oxuna bilmədi.",
                )
            }
        }
    }

    fun updateField(field: TagField, value: String) {
        val current = _uiState.value
        val updated = current.editedFields.toMutableMap()
        updated[field] = value
        _uiState.value = current.copy(editedFields = updated, errorMessage = null)
    }

    fun resetEdits() {
        val doc = _uiState.value.document ?: return
        _uiState.value = _uiState.value.copy(
            editedFields = doc.fields,
            pendingPictures = doc.pictures,
            picturesChanged = false,
            errorMessage = null,
            noticeMessage = "Dəyişikliklər sıfırlandı.",
        )
    }

    fun setKeepFileBackup(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(keepFileBackup = enabled)
    }

    fun dismissPlaybackConflictPrompt() {
        _uiState.value = _uiState.value.copy(showPlaybackConflictPrompt = false)
    }

    fun saveCurrentTrack(forcePauseIfActive: Boolean = false) {
        val current = _uiState.value
        val track = current.track ?: return
        val doc = current.document ?: return

        if (!current.hasUnsavedChanges) {
            _uiState.value = current.copy(noticeMessage = "Saxlanılacaq dəyişiklik yoxdur.")
            return
        }

        if (tagRepository.isTrackActivelyPlaying(track.contentUri)) {
            if (!forcePauseIfActive) {
                _uiState.value = current.copy(showPlaybackConflictPrompt = true)
                return
            } else {
                tagRepository.pauseTrackPlayback(track.contentUri)
            }
        }

        viewModelScope.launch {
            performSingleSave(current.copy(showPlaybackConflictPrompt = false))
        }
    }

    private suspend fun performSingleSave(snapshotState: TagEditorUiState) {
        val track = snapshotState.track ?: return
        val doc = snapshotState.document ?: return
        _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null, showPlaybackConflictPrompt = false)

        val result = tagRepository.saveSingleTrackTags(
            track = track,
            originalDoc = doc,
            editedFields = snapshotState.editedFields,
            newPictures = if (snapshotState.picturesChanged) snapshotState.pendingPictures else null,
            picturesChanged = snapshotState.picturesChanged,
            keepFileBackup = snapshotState.keepFileBackup,
        )

        when (result) {
            is TagSaveResult.Success -> {
                val updatedTech = tagRepository.buildTechnicalInfo(result.updatedTrack, result.updatedDocument)
                val candidates = coverArtManager.discoverCoverArtCandidates(result.updatedTrack, result.updatedDocument)
                val extMeta = ExtendedMetadataReader.extractFromDocument(result.updatedDocument)
                _uiState.value = _uiState.value.copy(
                    track = result.updatedTrack,
                    document = result.updatedDocument,
                    editedFields = result.updatedDocument.fields,
                    pendingPictures = result.updatedDocument.pictures,
                    picturesChanged = false,
                    coverCandidates = candidates,
                    technicalInfo = updatedTech,
                    extendedMetadata = extMeta,
                    isSaving = false,
                    lastSavedAuditId = result.auditId,
                    noticeMessage = "Metadata uğurla saxlanıldı və doğrulandı.",
                )
            }

            is TagSaveResult.RequiresConsent -> {
                pendingRetryAction = { performSingleSave(snapshotState) }
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    pendingIntentSender = result.intentSender,
                    noticeMessage = result.message,
                )
            }

            is TagSaveResult.Failure -> {
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = result.message,
                )
            }
        }
    }

    fun onPlatformConsentCompleted(granted: Boolean) {
        val action = pendingRetryAction
        pendingRetryAction = null
        _uiState.value = _uiState.value.copy(pendingIntentSender = null)
        if (granted && action != null) {
            viewModelScope.launch { action() }
        } else if (!granted) {
            _uiState.value = _uiState.value.copy(errorMessage = "Sistem yazma icazəsi təsdiqlənmədi.")
        }
    }

    suspend fun loadCandidateRawBytes(candidate: CoverArtCandidate): ByteArray? {
        candidate.embeddedEntry?.data?.let { return it }
        val uriStr = candidate.uriString ?: return null
        return coverArtManager.readUriBytes(Uri.parse(uriStr)).getOrNull()
    }

    fun processPickedCoverBytes(
        rawBytes: ByteArray,
        options: CoverArtExportOptions,
        applyToAlbum: Boolean,
    ) {
        val current = _uiState.value
        val track = current.track ?: return
        viewModelScope.launch {
            _uiState.value = current.copy(isSaving = true, errorMessage = null)
            val processed = coverArtManager.processImageForArtwork(rawBytes, options)
            processed.onSuccess { (artworkEntry, _) ->
                if (applyToAlbum) {
                    val albumKey = track.album.trim().lowercase()
                    val artistKey = track.albumArtist.trim().lowercase()
                    val albumTracks = mediaLibraryRepository.allTracks.value.filter { t ->
                        t.album.trim().lowercase() == albumKey &&
                            t.albumArtist.trim().lowercase() == artistKey
                    }.ifEmpty { listOf(track) }

                    val summary = tagRepository.applyCoverArtToTracks(
                        tracks = albumTracks,
                        artworkEntry = artworkEntry,
                        keepFileBackup = current.keepFileBackup,
                    )
                    loadTrack(track)
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        noticeMessage = "Albom üz qabığı tətbiq edildi: ${summary.successCount}/${summary.totalCount} uğurlu.",
                    )
                } else {
                    _uiState.value = _uiState.value.copy(
                        pendingPictures = listOf(artworkEntry),
                        picturesChanged = true,
                        isSaving = false,
                        noticeMessage = "Yeni üz qabığı hazırlandı — tətbiq etmək üçün Saxla düyməsini basın.",
                    )
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = err.localizedMessage ?: "Şəkil emal edilə bilmədi.",
                )
            }
        }
    }

    fun removeEmbeddedCover(applyToAlbum: Boolean) {
        val current = _uiState.value
        val track = current.track ?: return
        if (!applyToAlbum) {
            _uiState.value = current.copy(
                pendingPictures = emptyList(),
                picturesChanged = true,
                noticeMessage = "Üz qabığı silinmək üçün işarələndi — Saxla düyməsini basın.",
            )
        } else {
            viewModelScope.launch {
                _uiState.value = current.copy(isSaving = true)
                val albumTracks = mediaLibraryRepository.allTracks.value.filter { t ->
                    t.album.equals(track.album, ignoreCase = true) &&
                        t.albumArtist.equals(track.albumArtist, ignoreCase = true)
                }.ifEmpty { listOf(track) }
                val summary = tagRepository.applyCoverArtToTracks(
                    tracks = albumTracks,
                    artworkEntry = null,
                    keepFileBackup = current.keepFileBackup,
                )
                loadTrack(track)
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    noticeMessage = "Albomdan üz qabığı silindi: ${summary.successCount}/${summary.totalCount}.",
                )
            }
        }
    }

    // --- Batch Tag Editor ---

    fun prepareBatchTracks(trackUris: List<String>) {
        val uriSet = trackUris.toSet()
        val tracks = mediaLibraryRepository.allTracks.value.filter { it.contentUri in uriSet }
        _batchState.value = BatchTagEditorUiState(selectedTracks = tracks)
    }

    fun updateBatchEdit(field: TagField, mode: BatchFieldMode, value: String) {
        val current = _batchState.value
        val next = current.fieldEdits.toMutableMap()
        next[field] = BatchFieldEdit(field = field, mode = mode, value = value)
        _batchState.value = current.copy(fieldEdits = next, trackPlans = emptyList(), resultSummary = null)
    }

    fun setBatchBackup(enabled: Boolean) {
        _batchState.value = _batchState.value.copy(keepFileBackup = enabled)
    }

    fun generateBatchPreview() {
        val current = _batchState.value
        val edits = current.fieldEdits.values.toList()
        viewModelScope.launch {
            _batchState.value = current.copy(isLoadingPreview = true)
            val plans = current.selectedTracks.map { track ->
                val doc = tagRepository.loadDocument(track, includePictures = false).getOrNull()
                if (doc == null) {
                    BatchTrackPlan(
                        track = track,
                        diffs = emptyList(),
                        unsupportedRequestedFields = emptyList(),
                        statusPreview = injecsia.pro.core.model.BatchFileResultStatus.FAILED,
                        reason = "Fayl metadata oxunmadı.",
                    )
                } else {
                    TagDiffAndPlanner.buildBatchPlanForTrack(
                        track = track,
                        originalFields = doc.fields,
                        batchEdits = edits,
                        supportProfile = doc.inspection.supportProfile,
                    )
                }
            }
            _batchState.value = _batchState.value.copy(
                trackPlans = plans,
                isLoadingPreview = false,
            )
        }
    }

    fun executeBatchEdits() {
        val current = _batchState.value
        if (current.selectedTracks.isEmpty()) return
        viewModelScope.launch {
            _batchState.value = current.copy(
                isApplying = true,
                progressDone = 0,
                progressTotal = current.selectedTracks.size,
                resultSummary = null,
            )
            val summary = tagRepository.applyBatchTagEdits(
                tracks = current.selectedTracks,
                edits = current.fieldEdits.values.toList(),
                keepFileBackup = current.keepFileBackup,
            ) { done, total ->
                _batchState.value = _batchState.value.copy(progressDone = done, progressTotal = total)
            }
            _batchState.value = _batchState.value.copy(
                isApplying = false,
                resultSummary = summary,
                noticeMessage = "Batch tamamlandı: ${summary.successCount} uğurlu, ${summary.partialCount} qismən, ${summary.failedCount} xəta, ${summary.skippedCount} ötürüldü.",
            )
        }
    }

    fun clearBatchResult() {
        _batchState.value = _batchState.value.copy(resultSummary = null)
    }

    // --- Audit History & Undo/Redo ---

    fun undoAudit(auditId: Long) {
        viewModelScope.launch {
            when (val res = tagRepository.undoOrRedoAudit(auditId, redo = false)) {
                is TagSaveResult.Success -> {
                    _uiState.value = _uiState.value.copy(noticeMessage = "Dəyişiklik geri qaytarıldı (Undo).")
                    if (_uiState.value.track?.contentUri == res.updatedTrack.contentUri) {
                        loadTrack(res.updatedTrack)
                    }
                }
                is TagSaveResult.RequiresConsent -> {
                    pendingRetryAction = { tagRepository.undoOrRedoAudit(auditId, redo = false) }
                    _uiState.value = _uiState.value.copy(pendingIntentSender = res.intentSender, noticeMessage = res.message)
                }
                is TagSaveResult.Failure -> {
                    _uiState.value = _uiState.value.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun redoAudit(auditId: Long) {
        viewModelScope.launch {
            when (val res = tagRepository.undoOrRedoAudit(auditId, redo = true)) {
                is TagSaveResult.Success -> {
                    _uiState.value = _uiState.value.copy(noticeMessage = "Dəyişiklik yenidən tətbiq edildi (Redo).")
                    if (_uiState.value.track?.contentUri == res.updatedTrack.contentUri) {
                        loadTrack(res.updatedTrack)
                    }
                }
                is TagSaveResult.RequiresConsent -> {
                    pendingRetryAction = { tagRepository.undoOrRedoAudit(auditId, redo = true) }
                    _uiState.value = _uiState.value.copy(pendingIntentSender = res.intentSender, noticeMessage = res.message)
                }
                is TagSaveResult.Failure -> {
                    _uiState.value = _uiState.value.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun clearAuditHistory() {
        viewModelScope.launch { tagRepository.clearAuditHistory() }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, noticeMessage = null)
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return TagEditorViewModel(
                        application = application,
                        mediaLibraryRepository = deps.mediaLibraryRepository,
                        tagRepository = deps.tagManagementRepository,
                        coverArtManager = deps.coverArtManager,
                    ) as T
                }
            }
        }
    }
}
