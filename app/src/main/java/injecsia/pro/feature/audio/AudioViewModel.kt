package injecsia.pro.feature.audio

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioGroupItem
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LibraryViewMode
import injecsia.pro.core.model.PlaybackHistoryItem
import injecsia.pro.core.model.PlaybackQueue
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.PlaylistImportReport
import injecsia.pro.core.model.ScanRoot
import injecsia.pro.core.model.ScanStatus
import injecsia.pro.core.model.SearchConfig
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.core.model.UserPlaylist
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.AudioSearchEngine
import injecsia.pro.data.audio.AudioSortFilterEngine
import injecsia.pro.data.audio.LibraryPreferencesStore
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.MusicCollectionRepository
import injecsia.pro.data.audio.PlaybackRepository
import injecsia.pro.data.audio.PlaylistRepository
import injecsia.pro.data.audio.SearchCategorizedResults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AudioViewModel(
    application: Application,
    private val libraryRepository: MediaLibraryRepository,
    private val playbackRepository: PlaybackRepository,
    private val collectionRepository: MusicCollectionRepository,
    private val playlistRepository: PlaylistRepository,
) : AndroidViewModel(application) {

    val allTracks: StateFlow<List<AudioTrack>> = libraryRepository.filteredTracks
    val totalTrackCount: StateFlow<List<AudioTrack>> = libraryRepository.allTracks
    val folders: StateFlow<List<AudioGroupItem>> = libraryRepository.folders
    val artists: StateFlow<List<AudioGroupItem>> = libraryRepository.artists
    val albums: StateFlow<List<AudioGroupItem>> = libraryRepository.albums
    val albumArtists: StateFlow<List<AudioGroupItem>> = libraryRepository.albumArtists
    val genres: StateFlow<List<AudioGroupItem>> = libraryRepository.genres
    val scanRoots: StateFlow<List<ScanRoot>> = libraryRepository.scanRoots
    val scanStatus: StateFlow<ScanStatus> = libraryRepository.scanStatus
    val hasAudioPermission: StateFlow<Boolean> = libraryRepository.hasAudioPermission
    val searchQuery: StateFlow<String> = libraryRepository.searchQuery

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState
    val queue: StateFlow<PlaybackQueue> = playbackRepository.queue

    // Collection, Stats & Preferences
    val favoriteUris: StateFlow<Set<String>> = collectionRepository.favoriteUris
    val ratingsByUri: StateFlow<Map<String, Int>> = collectionRepository.ratingsByUri
    val trackStatsByUri: StateFlow<Map<String, TrackStatInfo>> = collectionRepository.trackStatsByUri
    val playbackHistory: StateFlow<List<PlaybackHistoryItem>> = collectionRepository.playbackHistory
    val recentSearchQueries: StateFlow<List<String>> = collectionRepository.recentSearchQueries
    val viewMode: StateFlow<LibraryViewMode> = collectionRepository.viewMode
    val categorySorts: StateFlow<Map<AudioCategoryTab, AudioSortOption>> = collectionRepository.categorySorts
    val historyRetentionDays: StateFlow<Int> = collectionRepository.historyRetentionDays

    val favoriteTracks: StateFlow<List<AudioTrack>> = collectionRepository.favoriteTracks
    val recentlyPlayedTracks: StateFlow<List<AudioTrack>> = collectionRepository.recentlyPlayedTracks
    val mostPlayedTracks: StateFlow<List<AudioTrack>> = collectionRepository.mostPlayedTracks
    val leastPlayedTracks: StateFlow<List<AudioTrack>> = collectionRepository.leastPlayedTracks
    val neverPlayedTracks: StateFlow<List<AudioTrack>> = collectionRepository.neverPlayedTracks
    val recentlyAddedTracks: StateFlow<List<AudioTrack>> = collectionRepository.recentlyAddedTracks

    val playlists: StateFlow<List<UserPlaylist>> = playlistRepository.playlists
    val smartPlaylists: StateFlow<List<SmartPlaylistDefinition>> = playlistRepository.smartPlaylists

    private val _allSongsFilter = MutableStateFlow(AudioFilterCriteria())
    val allSongsFilter: StateFlow<AudioFilterCriteria> = _allSongsFilter.asStateFlow()

    private val _searchConfig = MutableStateFlow(SearchConfig())
    val searchConfig: StateFlow<SearchConfig> = _searchConfig.asStateFlow()

    private val _lastImportReport = MutableStateFlow<PlaylistImportReport?>(null)
    val lastImportReport: StateFlow<PlaylistImportReport?> = _lastImportReport.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    val sortedFilteredAllSongs: StateFlow<List<AudioTrack>> = combine(
        libraryRepository.filteredTracks,
        _allSongsFilter,
        categorySorts,
        favoriteUris,
        trackStatsByUri,
        ratingsByUri,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val tracks = values[0] as List<AudioTrack>
        val filter = values[1] as AudioFilterCriteria
        @Suppress("UNCHECKED_CAST")
        val sorts = values[2] as Map<AudioCategoryTab, AudioSortOption>
        @Suppress("UNCHECKED_CAST")
        val favs = values[3] as Set<String>
        @Suppress("UNCHECKED_CAST")
        val stats = values[4] as Map<String, TrackStatInfo>
        @Suppress("UNCHECKED_CAST")
        val ratings = values[5] as Map<String, Int>

        val sortOption = sorts[AudioCategoryTab.ALL_SONGS]
            ?: LibraryPreferencesStore.defaultSortFor(AudioCategoryTab.ALL_SONGS)
        AudioSortFilterEngine.applyFilterAndSort(
            tracks = tracks,
            filter = filter,
            sort = sortOption,
            favorites = favs,
            statsMap = stats,
            ratingsMap = ratings,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val searchResults: StateFlow<SearchCategorizedResults> = combine(
        libraryRepository.allTracks,
        _searchConfig,
        favoriteUris,
        trackStatsByUri,
    ) { tracks, config, favs, stats ->
        val filtered = AudioSortFilterEngine.filterTracks(
            tracks = tracks,
            filter = config.filterCriteria,
            favorites = favs,
            statsMap = stats,
        )
        AudioSearchEngine.search(filtered, config)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SearchCategorizedResults())

    fun onPermissionResult(granted: Boolean) {
        libraryRepository.refreshPermissionState()
        if (granted) {
            libraryRepository.rescanLibrary()
        }
    }

    fun refreshPermissionState() {
        libraryRepository.refreshPermissionState()
    }

    fun updateSearchQuery(query: String) {
        libraryRepository.updateSearchQuery(query)
        _searchConfig.value = _searchConfig.value.copy(query = query)
    }

    fun updateSearchConfig(config: SearchConfig) {
        _searchConfig.value = config
    }

    fun submitSearchQuery(query: String = _searchConfig.value.query) {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            collectionRepository.saveSearchQuery(trimmed)
        }
    }

    fun deleteSearchHistory(query: String) = collectionRepository.deleteSearchQuery(query)
    fun clearSearchHistory() = collectionRepository.clearSearchHistory()

    fun addSafFolder(treeUri: Uri): Boolean = libraryRepository.addSafFolder(treeUri)
    fun removeSafFolder(treeUriString: String) = libraryRepository.removeSafFolder(treeUriString)
    fun rescanLibrary() = libraryRepository.rescanLibrary()

    fun setViewMode(mode: LibraryViewMode) = collectionRepository.setViewMode(mode)
    fun toggleViewMode() {
        val next = if (viewMode.value == LibraryViewMode.LIST) {
            LibraryViewMode.GRID
        } else {
            LibraryViewMode.LIST
        }
        collectionRepository.setViewMode(next)
    }

    fun setCategorySort(category: AudioCategoryTab, option: AudioSortOption) {
        collectionRepository.setCategorySort(category, option)
    }

    fun updateAllSongsFilter(criteria: AudioFilterCriteria) {
        _allSongsFilter.value = criteria
    }

    fun clearAllSongsFilter() {
        _allSongsFilter.value = AudioFilterCriteria()
    }

    fun applyFilterAndSortForCategory(
        category: AudioCategoryTab,
        tracks: List<AudioTrack>,
        filter: AudioFilterCriteria = AudioFilterCriteria(),
    ): List<AudioTrack> {
        val sortOption = categorySorts.value[category] ?: LibraryPreferencesStore.defaultSortFor(category)
        return AudioSortFilterEngine.applyFilterAndSort(
            tracks = tracks,
            filter = filter,
            sort = sortOption,
            favorites = favoriteUris.value,
            statsMap = trackStatsByUri.value,
            ratingsMap = ratingsByUri.value,
        )
    }

    fun toggleFavorite(trackUri: String) = collectionRepository.toggleFavorite(trackUri)
    fun addFavorites(tracks: List<AudioTrack>) = collectionRepository.addFavorites(tracks.map { it.contentUri })
    fun removeFavorites(tracks: List<AudioTrack>) = collectionRepository.removeFavorites(tracks.map { it.contentUri })
    fun setRating(trackUri: String, rating: Int) = collectionRepository.setRating(trackUri, rating)

    fun clearPlaybackHistory() = collectionRepository.clearPlaybackHistory()
    fun resetAllStatistics() = collectionRepository.resetAllStatistics()
    fun setHistoryRetentionDays(days: Int) = collectionRepository.setHistoryRetentionDays(days)

    fun createPlaylistAndAdd(
        name: String,
        description: String,
        tracks: List<AudioTrack>,
        allowDuplicates: Boolean = false,
    ) {
        viewModelScope.launch {
            playlistRepository.createPlaylist(
                name = name,
                description = description,
                allowDuplicates = allowDuplicates,
                initialTracks = tracks,
            )
            _uiNotice.value = "\"$name\" playlisti yaradıldı (${tracks.size} mahnı)."
        }
    }

    fun addTracksToExistingPlaylist(playlistId: Long, playlistName: String, tracks: List<AudioTrack>) {
        viewModelScope.launch {
            val added = playlistRepository.addTracksToPlaylist(playlistId, tracks)
            _uiNotice.value = "\"$playlistName\" playlistinə $added mahnı əlavə edildi."
        }
    }

    fun importPlaylistFromUri(uri: Uri) {
        viewModelScope.launch {
            val report = playlistRepository.importPlaylistFromUri(uri)
            _lastImportReport.value = report
        }
    }

    fun dismissImportReport() {
        _lastImportReport.value = null
    }

    fun dismissUiNotice() {
        _uiNotice.value = null
    }

    fun playTracks(tracks: List<AudioTrack>, startIndex: Int = 0) {
        playbackRepository.playTracks(tracks, startIndex)
    }

    fun playTrackNext(track: AudioTrack) = playbackRepository.playTrackNext(track)
    fun addToQueue(track: AudioTrack) = playbackRepository.addToQueue(track)
    fun addTracksToQueue(tracks: List<AudioTrack>) = playbackRepository.addTracksToQueue(tracks)
    fun togglePlayPause() = playbackRepository.togglePlayPause()
    fun seekToNext() = playbackRepository.seekToNext()
    fun seekToPrevious() = playbackRepository.seekToPrevious()
    fun skipToQueueIndex(index: Int) = playbackRepository.skipToQueueIndex(index)
    fun reorderQueue(fromIndex: Int, toIndex: Int) = playbackRepository.reorderQueue(fromIndex, toIndex)
    fun removeFromQueue(indices: Set<Int>) = playbackRepository.removeFromQueue(indices)
    fun clearQueue() = playbackRepository.clearQueue()
    fun dismissPlaybackError() = playbackRepository.dismissError()

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return AudioViewModel(
                        application = application,
                        libraryRepository = deps.mediaLibraryRepository,
                        playbackRepository = deps.playbackRepository,
                        collectionRepository = deps.collectionRepository,
                        playlistRepository = deps.playlistRepository,
                    ) as T
                }
            }
        }
    }
}
