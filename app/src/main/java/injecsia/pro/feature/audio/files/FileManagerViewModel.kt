package injecsia.pro.feature.audio.files

import android.app.Application
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.FileConflictStrategy
import injecsia.pro.core.model.FileOperationStatus
import injecsia.pro.core.model.SafDirectoryListing
import injecsia.pro.core.model.ScanRoot
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.files.FileManagerConsentResult
import injecsia.pro.data.audio.files.MediaFileManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class FileConflictPrompt(
    val track: AudioTrack,
    val isMove: Boolean,
    val conflictName: String,
    val destTreeUri: String,
    val destDirUri: String,
)

data class FileManagerUiState(
    val focusTrack: AudioTrack? = null,
    val currentListing: SafDirectoryListing? = null,
    val dirStack: List<String> = emptyList(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingConsentSender: IntentSender? = null,
    val conflictPrompt: FileConflictPrompt? = null,
)

class FileManagerViewModel(
    application: Application,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val fileManager: MediaFileManager,
) : AndroidViewModel(application) {

    val scanRoots: StateFlow<List<ScanRoot>> = mediaLibraryRepository.scanRoots
    val allTracks: StateFlow<List<AudioTrack>> = mediaLibraryRepository.allTracks

    private val _uiState = MutableStateFlow(FileManagerUiState())
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    private var pendingDeletedUris: Set<String> = emptySet()
    private var pendingConsentRetry: (suspend () -> Unit)? = null

    fun setFocusTrackByUri(trackUri: String?) {
        val track = trackUri?.let { uri ->
            mediaLibraryRepository.allTracks.value.firstOrNull { it.contentUri == uri }
        }
        _uiState.value = _uiState.value.copy(focusTrack = track)
        val firstRoot = track?.sourceRootUri ?: scanRoots.value.firstOrNull { it.hasValidPermission }?.treeUri
        if (firstRoot != null && _uiState.value.currentListing == null) {
            openRoot(firstRoot)
        }
    }

    fun openRoot(treeUriString: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null)
            val listing = fileManager.listSafDirectory(treeUriString, null)
            _uiState.value = _uiState.value.copy(
                currentListing = listing,
                dirStack = listOf(listing.directoryUri),
                isBusy = false,
                errorMessage = listing.errorMessage,
            )
        }
    }

    fun openSubDirectory(directoryUri: String) {
        val tree = _uiState.value.currentListing?.treeUri ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null)
            val listing = fileManager.listSafDirectory(tree, directoryUri)
            val nextStack = _uiState.value.dirStack + listing.directoryUri
            _uiState.value = _uiState.value.copy(
                currentListing = listing,
                dirStack = nextStack,
                isBusy = false,
                errorMessage = listing.errorMessage,
            )
        }
    }

    fun navigateUpDirectory(): Boolean {
        val stack = _uiState.value.dirStack
        val tree = _uiState.value.currentListing?.treeUri ?: return false
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        val target = newStack.last()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val listing = fileManager.listSafDirectory(tree, target)
            _uiState.value = _uiState.value.copy(
                currentListing = listing,
                dirStack = newStack,
                isBusy = false,
                errorMessage = listing.errorMessage,
            )
        }
        return true
    }

    fun refreshListing() {
        val listing = _uiState.value.currentListing ?: return
        viewModelScope.launch {
            val refreshed = fileManager.listSafDirectory(listing.treeUri, listing.directoryUri)
            _uiState.value = _uiState.value.copy(currentListing = refreshed, errorMessage = refreshed.errorMessage)
        }
    }

    fun renameTrack(track: AudioTrack, newName: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            when (val res = fileManager.renameTrack(track, newName)) {
                is FileManagerConsentResult.NeedsConsent -> {
                    pendingConsentRetry = { renameTrack(track, newName) }
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        pendingConsentSender = res.intentSender,
                        statusMessage = res.message,
                    )
                }
                is FileManagerConsentResult.Completed -> {
                    val outcome = res.outcome
                    val updatedFocus = if (outcome.status == FileOperationStatus.SUCCESS &&
                        _uiState.value.focusTrack?.contentUri == track.contentUri
                    ) {
                        track.copy(
                            contentUri = outcome.newUri ?: track.contentUri,
                            displayName = outcome.newDisplayName ?: track.displayName,
                        )
                    } else {
                        _uiState.value.focusTrack
                    }
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        focusTrack = updatedFocus,
                        statusMessage = if (outcome.status == FileOperationStatus.SUCCESS || outcome.status == FileOperationStatus.SKIPPED) outcome.message else null,
                        errorMessage = if (outcome.status == FileOperationStatus.FAILED || outcome.status == FileOperationStatus.CONFLICT_DETECTED) outcome.message else null,
                    )
                    refreshListing()
                }
            }
        }
    }

    fun copyTrackToFolder(
        track: AudioTrack,
        destTreeUri: String,
        destDirUri: String,
        strategy: FileConflictStrategy? = null,
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null, conflictPrompt = null)
            val outcome = fileManager.copyTrackToSafFolder(
                track = track,
                destTreeUri = Uri.parse(destTreeUri),
                destDirectoryUri = Uri.parse(destDirUri),
                conflictStrategy = strategy,
            )
            when (outcome.status) {
                FileOperationStatus.CONFLICT_DETECTED -> {
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        conflictPrompt = FileConflictPrompt(
                            track = track,
                            isMove = false,
                            conflictName = outcome.conflictTargetName ?: track.displayName,
                            destTreeUri = destTreeUri,
                            destDirUri = destDirUri,
                        ),
                    )
                }
                FileOperationStatus.SUCCESS, FileOperationStatus.SKIPPED -> {
                    _uiState.value = _uiState.value.copy(isBusy = false, statusMessage = outcome.message)
                    refreshListing()
                }
                else -> {
                    _uiState.value = _uiState.value.copy(isBusy = false, errorMessage = outcome.message)
                }
            }
        }
    }

    fun moveTrackToFolder(
        track: AudioTrack,
        destTreeUri: String,
        destDirUri: String,
        strategy: FileConflictStrategy? = null,
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null, conflictPrompt = null)
            when (
                val res = fileManager.moveTrackToSafFolder(
                    track = track,
                    destTreeUri = Uri.parse(destTreeUri),
                    destDirectoryUri = Uri.parse(destDirUri),
                    conflictStrategy = strategy,
                )
            ) {
                is FileManagerConsentResult.NeedsConsent -> {
                    pendingDeletedUris = setOf(track.contentUri)
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        pendingConsentSender = res.intentSender,
                        statusMessage = res.message,
                    )
                }
                is FileManagerConsentResult.Completed -> {
                    val outcome = res.outcome
                    if (outcome.status == FileOperationStatus.CONFLICT_DETECTED) {
                        _uiState.value = _uiState.value.copy(
                            isBusy = false,
                            conflictPrompt = FileConflictPrompt(
                                track = track,
                                isMove = true,
                                conflictName = outcome.conflictTargetName ?: track.displayName,
                                destTreeUri = destTreeUri,
                                destDirUri = destDirUri,
                            ),
                        )
                    } else {
                        val updatedFocus = if (outcome.status == FileOperationStatus.SUCCESS &&
                            _uiState.value.focusTrack?.contentUri == track.contentUri
                        ) {
                            track.copy(
                                contentUri = outcome.newUri ?: track.contentUri,
                                displayName = outcome.newDisplayName ?: track.displayName,
                            )
                        } else {
                            _uiState.value.focusTrack
                        }
                        _uiState.value = _uiState.value.copy(
                            isBusy = false,
                            focusTrack = updatedFocus,
                            statusMessage = if (outcome.status == FileOperationStatus.SUCCESS || outcome.status == FileOperationStatus.SKIPPED) outcome.message else null,
                            errorMessage = if (outcome.status == FileOperationStatus.FAILED) outcome.message else null,
                        )
                        refreshListing()
                    }
                }
            }
        }
    }

    fun deleteTracks(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, errorMessage = null)
            when (val res = fileManager.requestDeleteTracks(tracks)) {
                is FileManagerConsentResult.NeedsConsent -> {
                    pendingDeletedUris = tracks.filter { it.sourceType.name == "MEDIA_STORE" }
                        .mapTo(HashSet()) { it.contentUri }
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        pendingConsentSender = res.intentSender,
                        statusMessage = res.message,
                    )
                }
                is FileManagerConsentResult.Completed -> {
                    val outcome = res.outcome
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        focusTrack = if (_uiState.value.focusTrack?.contentUri in tracks.map { it.contentUri }) null else _uiState.value.focusTrack,
                        statusMessage = if (outcome.status == FileOperationStatus.SUCCESS) outcome.message else null,
                        errorMessage = if (outcome.status == FileOperationStatus.FAILED) outcome.message else null,
                    )
                    refreshListing()
                }
            }
        }
    }

    fun onPlatformConsentCompleted(granted: Boolean) {
        val deletedToFinalize = pendingDeletedUris
        val retry = pendingConsentRetry
        pendingDeletedUris = emptySet()
        pendingConsentRetry = null
        _uiState.value = _uiState.value.copy(pendingConsentSender = null)

        if (!granted) {
            _uiState.value = _uiState.value.copy(errorMessage = "Android sistem əməliyyat təsdiqi ləğv edildi.")
            return
        }
        viewModelScope.launch {
            if (deletedToFinalize.isNotEmpty()) {
                fileManager.finalizeDeletedUris(deletedToFinalize)
                _uiState.value = _uiState.value.copy(
                    statusMessage = "Fayl(lar) təhlükəsiz silindi və kitabxana yeniləndi.",
                )
                refreshListing()
            } else if (retry != null) {
                retry()
            }
        }
    }

    fun createFolder(name: String) {
        val dirUri = _uiState.value.currentListing?.directoryUri ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val res = fileManager.createSafFolder(dirUri, name)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                statusMessage = if (res.status == FileOperationStatus.SUCCESS) res.message else null,
                errorMessage = if (res.status != FileOperationStatus.SUCCESS) res.message else null,
            )
            refreshListing()
        }
    }

    fun renameFolder(dirUri: String, newName: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val res = fileManager.renameSafFolder(dirUri, newName)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                statusMessage = if (res.status == FileOperationStatus.SUCCESS) res.message else null,
                errorMessage = if (res.status != FileOperationStatus.SUCCESS) res.message else null,
            )
            refreshListing()
        }
    }

    fun deleteEmptyFolder(dirUri: String) {
        val tree = _uiState.value.currentListing?.treeUri ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val res = fileManager.deleteEmptySafFolder(tree, dirUri)
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                statusMessage = if (res.status == FileOperationStatus.SUCCESS) res.message else null,
                errorMessage = if (res.status != FileOperationStatus.SUCCESS) res.message else null,
            )
            refreshListing()
        }
    }

    fun copyFolderToCurrentDir(sourceTreeUri: String, sourceDirUri: String) {
        val destListing = _uiState.value.currentListing ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true)
            val res = fileManager.copySafFolderContents(
                sourceTreeUri = sourceTreeUri,
                sourceDirectoryUri = sourceDirUri,
                destTreeUri = destListing.treeUri,
                destParentDirectoryUri = destListing.directoryUri,
            )
            _uiState.value = _uiState.value.copy(
                isBusy = false,
                statusMessage = if (res.status == FileOperationStatus.SUCCESS) res.message else null,
                errorMessage = if (res.status != FileOperationStatus.SUCCESS) res.message else null,
            )
            refreshListing()
        }
    }

    fun dismissConflictPrompt() {
        _uiState.value = _uiState.value.copy(conflictPrompt = null)
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(statusMessage = null, errorMessage = null)
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return FileManagerViewModel(
                        application = application,
                        mediaLibraryRepository = deps.mediaLibraryRepository,
                        fileManager = deps.mediaFileManager,
                    ) as T
                }
            }
        }
    }
}
