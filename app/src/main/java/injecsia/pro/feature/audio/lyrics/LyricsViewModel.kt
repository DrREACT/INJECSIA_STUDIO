package injecsia.pro.feature.audio.lyrics

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.lyrics.LyricsRepository
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LyricsAppearanceConfig
import injecsia.pro.core.model.LyricsDocument
import injecsia.pro.core.model.LyricsFormatType
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LyricsViewModel(
    application: Application,
    private val lyricsRepository: LyricsRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState
    val appearance: StateFlow<LyricsAppearanceConfig> = lyricsRepository.appearanceConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), LyricsAppearanceConfig())

    private val _lyricsDocument = MutableStateFlow<LyricsDocument?>(null)
    val lyricsDocument: StateFlow<LyricsDocument?> = _lyricsDocument.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    val activeLineIndex: StateFlow<Int> = combine(
        playbackRepository.playbackState,
        _lyricsDocument,
    ) { state, doc ->
        doc?.findActiveLineIndex(state.positionMillis) ?: -1
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), -1)

    init {
        viewModelScope.launch {
            playbackRepository.playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.contentUri == new?.contentUri }
                .collect { track ->
                    loadLyrics(track)
                }
        }
    }

    fun loadLyrics(track: AudioTrack?) {
        if (track == null) {
            _lyricsDocument.value = null
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _lyricsDocument.value = lyricsRepository.loadLyricsForTrack(track)
            _isLoading.value = false
        }
    }

    fun importLyricsFromUri(uri: Uri) {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            lyricsRepository.importExternalLyricsFile(track, uri)
                .onSuccess { doc ->
                    _lyricsDocument.value = doc
                    _notice.value = "Sözlər əlaqələndirildi (${doc.format.labelAz})."
                }
                .onFailure { err ->
                    _notice.value = err.localizedMessage ?: "Söz faylı yüklənə bilmədi."
                }
        }
    }

    fun saveManualLyrics(rawText: String, formatHint: LyricsFormatType?) {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            val saved = lyricsRepository.saveManualLyrics(
                track = track,
                rawText = rawText,
                formatHint = formatHint,
                offsetMs = _lyricsDocument.value?.offsetMs ?: 0L,
            )
            _lyricsDocument.value = saved
            _notice.value = "Sözlər lokal yaddaşa saxlanıldı."
        }
    }

    fun adjustOffset(deltaMs: Long) {
        val track = playbackState.value.currentTrack ?: return
        val doc = _lyricsDocument.value ?: return
        viewModelScope.launch {
            val updated = lyricsRepository.updateOffset(track, doc, doc.offsetMs + deltaMs)
            _lyricsDocument.value = updated
        }
    }

    fun exportLyricsToUri(uri: Uri, format: LyricsFormatType) {
        val doc = _lyricsDocument.value ?: return
        viewModelScope.launch {
            lyricsRepository.exportLyricsToUri(doc, uri, format)
                .onSuccess { _notice.value = "Sözlər ixrac edildi." }
                .onFailure { _notice.value = it.localizedMessage ?: "İxrac xətası." }
        }
    }

    fun deleteSavedLyrics() {
        val track = playbackState.value.currentTrack ?: return
        viewModelScope.launch {
            lyricsRepository.deleteSavedLyrics(track.contentUri)
            loadLyrics(track)
            _notice.value = "Əlaqələndirilmiş sözlər silindi."
        }
    }

    fun seekToLine(startMs: Long) {
        val offset = _lyricsDocument.value?.offsetMs ?: 0L
        playbackRepository.seekTo((startMs + offset).coerceAtLeast(0L))
    }

    fun updateAppearance(transform: (LyricsAppearanceConfig) -> LyricsAppearanceConfig) {
        viewModelScope.launch {
            lyricsRepository.saveAppearanceConfig(transform(appearance.value))
        }
    }

    fun togglePlayPause() = playbackRepository.togglePlayPause()
    fun seekTo(pos: Long) = playbackRepository.seekTo(pos)
    fun clearNotice() { _notice.value = null }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return LyricsViewModel(application, deps.lyricsRepository, deps.playbackRepository) as T
            }
        }
    }
}
