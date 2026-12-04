package injecsia.pro.feature.audio.podcast

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.podcast.PodcastRepository
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.PodcastEpisode
import injecsia.pro.core.model.PodcastFeed
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PodcastViewModel(
    application: Application,
    private val podcastRepository: PodcastRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val podcasts: StateFlow<List<PodcastFeed>> = podcastRepository.allPodcasts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val downloadedEpisodes: StateFlow<List<PodcastEpisode>> = podcastRepository.downloadedEpisodes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recentlyPlayedEpisodes: StateFlow<List<PodcastEpisode>> = podcastRepository.recentlyPlayedEpisodes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    private val _selectedPodcastId = MutableStateFlow<Long?>(null)
    val selectedPodcastId: StateFlow<Long?> = _selectedPodcastId.asStateFlow()

    val selectedEpisodes: StateFlow<List<PodcastEpisode>> = _selectedPodcastId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else podcastRepository.observeEpisodesForPodcast(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun selectPodcast(id: Long?) {
        _selectedPodcastId.value = id
    }

    fun addOrRefreshFeed(rssUrl: String) {
        viewModelScope.launch {
            _isRefreshing.value = true
            podcastRepository.subscribeAndFetchRss(rssUrl)
                .onSuccess { feed ->
                    _selectedPodcastId.value = feed.id
                    _notice.value = "\"${feed.title}\" yeniləndi."
                }
                .onFailure {
                    _notice.value = it.localizedMessage ?: "RSS axını oxuna bilmədi."
                }
            _isRefreshing.value = false
        }
    }

    fun playEpisode(podcast: PodcastFeed?, episode: PodcastEpisode) {
        val track = podcastRepository.toPlayableTrack(podcast, episode)
        val resumePos = if (episode.isPlayed) 0L else episode.lastPositionMs
        playbackRepository.playTracks(listOf(track), 0, resumePos)
    }

    fun setPlaybackSpeed(speed: Float) {
        playbackRepository.setPlaybackSpeed(speed, preservePitch = true)
    }

    fun startDownload(episode: PodcastEpisode) = podcastRepository.startEpisodeDownload(episode)
    fun cancelDownload(episode: PodcastEpisode) = podcastRepository.cancelDownload(episode.id)

    fun deleteDownload(episode: PodcastEpisode) {
        viewModelScope.launch {
            podcastRepository.deleteDownloadedFile(episode)
            _notice.value = "Yüklənmiş epizod faylı silindi."
        }
    }

    fun toggleBookmark(episode: PodcastEpisode) {
        viewModelScope.launch { podcastRepository.toggleBookmark(episode) }
    }

    fun deletePodcast(podcastId: Long) {
        viewModelScope.launch {
            podcastRepository.deletePodcast(podcastId)
            if (_selectedPodcastId.value == podcastId) _selectedPodcastId.value = null
            _notice.value = "Podcast silindi."
        }
    }

    fun clearNotice() { _notice.value = null }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return PodcastViewModel(application, deps.podcastRepository, deps.playbackRepository) as T
            }
        }
    }
}
