package injecsia.pro.feature.audio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.radio.RadioRepository
import injecsia.pro.advanced.timer.SleepTimerManager
import injecsia.pro.advanced.visualizer.AudioVisualizerAnalyzer
import injecsia.pro.core.model.PlaybackQueue
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.RadioLiveStatus
import injecsia.pro.core.model.SleepTimerState
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.core.model.VisualizerAnalysisFrame
import injecsia.pro.core.model.VisualizerSettings
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.MusicCollectionRepository
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class NowPlayingViewModel(
    application: Application,
    private val playbackRepository: PlaybackRepository,
    private val collectionRepository: MusicCollectionRepository,
    private val sleepTimerManager: SleepTimerManager,
    private val visualizerAnalyzer: AudioVisualizerAnalyzer,
    private val radioRepository: RadioRepository,
) : AndroidViewModel(application) {

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState
    val queue: StateFlow<PlaybackQueue> = playbackRepository.queue
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimerManager.state
    val visualizerSettings: StateFlow<VisualizerSettings> = visualizerAnalyzer.settings
    val visualizerFrame: StateFlow<VisualizerAnalysisFrame> = visualizerAnalyzer.frame
    val liveRadioStatus: StateFlow<RadioLiveStatus> = radioRepository.liveStatus

    val isCurrentFavorite: StateFlow<Boolean> = combine(
        playbackRepository.playbackState,
        collectionRepository.favoriteUris,
    ) { state, favs ->
        val uri = state.currentTrack?.contentUri ?: return@combine false
        uri in favs
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    val currentRating: StateFlow<Int> = combine(
        playbackRepository.playbackState,
        collectionRepository.ratingsByUri,
    ) { state, ratings ->
        val uri = state.currentTrack?.contentUri ?: return@combine 0
        ratings[uri] ?: 0
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), 0)

    val currentStats: StateFlow<TrackStatInfo?> = combine(
        playbackRepository.playbackState,
        collectionRepository.trackStatsByUri,
    ) { state, stats ->
        val uri = state.currentTrack?.contentUri ?: return@combine null
        stats[uri]
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    fun ensureConnected() {
        playbackRepository.connectController()
    }

    fun togglePlayPause() = playbackRepository.togglePlayPause()
    fun stop() = playbackRepository.stopPlayback()
    fun next() = playbackRepository.seekToNext()
    fun previous() = playbackRepository.seekToPrevious()
    fun seekTo(positionMillis: Long) = playbackRepository.seekTo(positionMillis)
    fun seekForward() = playbackRepository.seekForward()
    fun seekBackward() = playbackRepository.seekBackward()
    fun cycleRepeatMode() = playbackRepository.cycleRepeatMode()
    fun toggleShuffle() = playbackRepository.toggleShuffle()
    fun setPlaybackSpeed(speed: Float) = playbackRepository.setPlaybackSpeed(speed, preservePitch = true)
    fun dismissError() = playbackRepository.dismissError()

    fun registerVisualizerObserver() = visualizerAnalyzer.registerUiObserver()
    fun unregisterVisualizerObserver() = visualizerAnalyzer.unregisterUiObserver()
    fun setVisualizerEnabled(enabled: Boolean) = visualizerAnalyzer.setEnabled(enabled)

    fun startSleepMinutes(minutes: Int) = sleepTimerManager.startMinutesTimer(minutes)
    fun startSleepEndOfTrack() = sleepTimerManager.startEndOfTrackTimer()
    fun startSleepEndOfChapter() = sleepTimerManager.startEndOfChapterTimer()
    fun addSleepMinutes(minutes: Int) = sleepTimerManager.addMinutes(minutes)
    fun toggleSleepFade(enabled: Boolean) = sleepTimerManager.setFadeOutEnabled(enabled)
    fun cancelSleepTimer() = sleepTimerManager.cancelTimer()

    fun toggleCurrentFavorite() {
        val uri = playbackState.value.currentTrack?.contentUri ?: return
        collectionRepository.toggleFavorite(uri)
    }

    fun setCurrentRating(rating: Int) {
        val uri = playbackState.value.currentTrack?.contentUri ?: return
        collectionRepository.setRating(uri, rating)
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return NowPlayingViewModel(
                        application = application,
                        playbackRepository = deps.playbackRepository,
                        collectionRepository = deps.collectionRepository,
                        sleepTimerManager = deps.sleepTimerManager,
                        visualizerAnalyzer = deps.visualizerAnalyzer,
                        radioRepository = deps.radioRepository,
                    ) as T
                }
            }
        }
    }
}
