package injecsia.pro.feature.audio.visualizer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import injecsia.pro.advanced.visualizer.AudioVisualizerAnalyzer
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.VisualizerAnalysisFrame
import injecsia.pro.core.model.VisualizerMode
import injecsia.pro.core.model.VisualizerSettings
import injecsia.pro.core.model.VisualizerThemePreset
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.StateFlow

class VisualizerViewModel(
    application: Application,
    val analyzer: AudioVisualizerAnalyzer,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val settings: StateFlow<VisualizerSettings> = analyzer.settings
    val frame: StateFlow<VisualizerAnalysisFrame> = analyzer.frame
    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    fun registerObserver() = analyzer.registerUiObserver()
    fun unregisterObserver() = analyzer.unregisterUiObserver()

    fun setEnabled(enabled: Boolean) = analyzer.setEnabled(enabled)
    fun setMode(mode: VisualizerMode) = analyzer.setMode(mode)
    fun applyThemePreset(preset: VisualizerThemePreset) = analyzer.applyThemePreset(preset)
    fun updateSettings(transform: (VisualizerSettings) -> VisualizerSettings) = analyzer.updateSettings(transform)

    fun togglePlayPause() = playbackRepository.togglePlayPause()
    fun nextTrack() = playbackRepository.seekToNext()
    fun previousTrack() = playbackRepository.seekToPrevious()

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return VisualizerViewModel(application, deps.visualizerAnalyzer, deps.playbackRepository) as T
            }
        }
    }
}
