package injecsia.pro.feature.audio.cue

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.cue.CueRepository
import injecsia.pro.core.model.CueSheetDocument
import injecsia.pro.core.model.CueTrackEntry
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CueManagerViewModel(
    application: Application,
    private val cueRepository: CueRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val cueSheets: StateFlow<List<CueSheetDocument>> = cueRepository.allCueSheets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedCueId = MutableStateFlow<Long?>(null)
    val selectedCueId: StateFlow<Long?> = _selectedCueId.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun selectCue(id: Long?) {
        _selectedCueId.value = id
    }

    fun importCueUri(uri: Uri) {
        viewModelScope.launch {
            cueRepository.importCueFile(uri)
                .onSuccess { doc ->
                    _selectedCueId.value = doc.id
                    val linkNote = if (doc.audioFileUri != null) {
                        "Audio fayl avtomatik tapıldı."
                    } else {
                        "Audio faylı (${doc.audioFileReference}) əllə bağlayın."
                    }
                    _notice.value = "CUE yükləndi (${doc.tracks.size} trek). $linkNote"
                }
                .onFailure {
                    _notice.value = it.localizedMessage ?: "CUE faylı oxuna bilmədi."
                }
        }
    }

    fun linkAudioUri(cueId: Long, audioUri: Uri) {
        viewModelScope.launch {
            cueRepository.linkAudioFileToCue(cueId, audioUri)
                .onSuccess { _notice.value = "Audio fayl CUE albomuna bağlandı." }
                .onFailure { _notice.value = it.localizedMessage ?: "Bağlama xətası." }
        }
    }

    fun playCueTrack(document: CueSheetDocument, trackIndex: Int) {
        val virtualTracks = cueRepository.toVirtualAudioTracks(document)
        if (virtualTracks.isEmpty()) {
            _notice.value = "Əvvəlcə bu CUE albomuna audio faylı bağlayın."
            return
        }
        playbackRepository.playTracks(virtualTracks, trackIndex)
    }

    fun saveEditedCue(document: CueSheetDocument) {
        viewModelScope.launch {
            val saved = cueRepository.saveEditedCueSheet(document)
            _selectedCueId.value = saved.id
            _notice.value = "CUE dəyişiklikləri saxlanıldı."
        }
    }

    fun addCueTrack(document: CueSheetDocument, title: String, performer: String, index01Ms: Long) {
        val newEntry = CueTrackEntry(
            trackNumber = document.tracks.size + 1,
            title = title.ifBlank { "Trek ${document.tracks.size + 1}" },
            performer = performer.ifBlank { document.performer },
            album = document.title,
            fileName = document.audioFileReference,
            index01Ms = index01Ms.coerceAtLeast(0L),
        )
        saveEditedCue(document.copy(tracks = document.tracks + newEntry))
    }

    fun deleteCueTrack(document: CueSheetDocument, index: Int) {
        if (index !in document.tracks.indices) return
        val remaining = document.tracks.toMutableList().apply { removeAt(index) }
        saveEditedCue(document.copy(tracks = remaining))
    }

    fun exportCue(document: CueSheetDocument, targetUri: Uri) {
        viewModelScope.launch {
            cueRepository.exportCueToUri(document, targetUri)
                .onSuccess { _notice.value = "CUE faylı ixrac edildi." }
                .onFailure { _notice.value = it.localizedMessage ?: "İxrac xətası." }
        }
    }

    fun deleteCueSheet(cueId: Long) {
        viewModelScope.launch {
            cueRepository.deleteCueSheet(cueId)
            if (_selectedCueId.value == cueId) _selectedCueId.value = null
            _notice.value = "CUE albomu silindi."
        }
    }

    fun clearNotice() { _notice.value = null }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return CueManagerViewModel(application, deps.cueRepository, deps.playbackRepository) as T
            }
        }
    }
}
