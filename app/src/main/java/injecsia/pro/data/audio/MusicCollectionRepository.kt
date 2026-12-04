package injecsia.pro.data.audio

import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LibraryViewMode
import injecsia.pro.core.model.PlaybackEndStatus
import injecsia.pro.core.model.PlaybackHistoryItem
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.data.local.FavoriteDao
import injecsia.pro.data.local.FavoriteEntity
import injecsia.pro.data.local.PlaybackStatsDao
import injecsia.pro.data.local.RatingDao
import injecsia.pro.data.local.RatingEntity
import injecsia.pro.data.local.SearchHistoryDao
import injecsia.pro.data.local.SearchHistoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MusicCollectionRepository(
    mediaLibraryRepository: MediaLibraryRepository,
    private val favoriteDao: FavoriteDao,
    private val ratingDao: RatingDao,
    private val statsDao: PlaybackStatsDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val preferencesStore: LibraryPreferencesStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val favoriteUris: StateFlow<Set<String>> = favoriteDao.observeAllFavorites()
        .map { list -> list.mapTo(LinkedHashSet()) { it.trackUri } }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val ratingsByUri: StateFlow<Map<String, Int>> = ratingDao.observeAllRatings()
        .map { list -> list.associate { it.trackUri to it.rating } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val trackStatsByUri: StateFlow<Map<String, TrackStatInfo>> = statsDao.observeAllTrackStats()
        .map { list ->
            list.associate {
                it.trackUri to TrackStatInfo(
                    trackUri = it.trackUri,
                    playCount = it.playCount,
                    lastPlayedAt = it.lastPlayedAt,
                    firstPlayedAt = it.firstPlayedAt,
                    totalListeningTimeMillis = it.totalListeningTimeMillis,
                )
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val playbackHistory: StateFlow<List<PlaybackHistoryItem>> = statsDao.observeHistory(500)
        .map { list ->
            list.map { row ->
                PlaybackHistoryItem(
                    id = row.id,
                    trackUri = row.trackUri,
                    title = row.title,
                    artist = row.artist,
                    album = row.album,
                    startedAtMillis = row.startedAtMillis,
                    endStatus = runCatching { PlaybackEndStatus.valueOf(row.endStatus) }
                        .getOrDefault(PlaybackEndStatus.STOPPED),
                    listenedDurationMillis = row.listenedDurationMillis,
                )
            }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recentSearchQueries: StateFlow<List<String>> = searchHistoryDao.observeRecentSearches(20)
        .map { list -> list.map { it.query } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val viewMode: StateFlow<LibraryViewMode> = preferencesStore.viewModeFlow
        .stateIn(scope, SharingStarted.Eagerly, LibraryViewMode.LIST)

    val categorySorts: StateFlow<Map<AudioCategoryTab, AudioSortOption>> =
        preferencesStore.categorySortsFlow
            .stateIn(
                scope,
                SharingStarted.Eagerly,
                AudioCategoryTab.entries.associateWith { LibraryPreferencesStore.defaultSortFor(it) },
            )

    val historyRetentionDays: StateFlow<Int> = preferencesStore.historyRetentionDaysFlow
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), LibraryPreferencesStore.DEFAULT_RETENTION_DAYS)

    val favoriteTracks: StateFlow<List<AudioTrack>> = combine(
        mediaLibraryRepository.allTracks,
        favoriteUris,
    ) { tracks, favs ->
        tracks.filter { it.contentUri in favs }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recentlyPlayedTracks: StateFlow<List<AudioTrack>> = combine(
        mediaLibraryRepository.allTracks,
        trackStatsByUri,
    ) { tracks, stats ->
        tracks.filter { (stats[it.contentUri]?.lastPlayedAt ?: 0L) > 0L }
            .sortedByDescending { stats[it.contentUri]?.lastPlayedAt ?: 0L }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val mostPlayedTracks: StateFlow<List<AudioTrack>> = combine(
        mediaLibraryRepository.allTracks,
        trackStatsByUri,
    ) { tracks, stats ->
        tracks.filter { (stats[it.contentUri]?.playCount ?: 0) > 0 }
            .sortedWith(
                compareByDescending<AudioTrack> { stats[it.contentUri]?.playCount ?: 0 }
                    .thenByDescending { stats[it.contentUri]?.totalListeningTimeMillis ?: 0L },
            )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val leastPlayedTracks: StateFlow<List<AudioTrack>> = combine(
        mediaLibraryRepository.allTracks,
        trackStatsByUri,
    ) { tracks, stats ->
        tracks.filter { (stats[it.contentUri]?.playCount ?: 0) > 0 }
            .sortedWith(
                compareBy<AudioTrack> { stats[it.contentUri]?.playCount ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val neverPlayedTracks: StateFlow<List<AudioTrack>> = combine(
        mediaLibraryRepository.allTracks,
        trackStatsByUri,
    ) { tracks, stats ->
        tracks.filter { (stats[it.contentUri]?.playCount ?: 0) == 0 }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recentlyAddedTracks: StateFlow<List<AudioTrack>> = mediaLibraryRepository.allTracks
        .map { tracks ->
            tracks.sortedByDescending { it.dateAddedSeconds }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun toggleFavorite(trackUri: String) {
        scope.launch {
            if (favoriteDao.isFavorite(trackUri)) {
                favoriteDao.removeFavorite(trackUri)
            } else {
                favoriteDao.addFavorite(FavoriteEntity(trackUri, System.currentTimeMillis()))
            }
        }
    }

    fun addFavorites(trackUris: List<String>) {
        if (trackUris.isEmpty()) return
        val now = System.currentTimeMillis()
        scope.launch {
            favoriteDao.addFavorites(trackUris.map { FavoriteEntity(it, now) })
        }
    }

    fun removeFavorites(trackUris: List<String>) {
        if (trackUris.isEmpty()) return
        scope.launch {
            favoriteDao.removeFavorites(trackUris)
        }
    }

    fun setRating(trackUri: String, rating: Int) {
        val clamped = rating.coerceIn(0, 5)
        scope.launch {
            if (clamped == 0) {
                ratingDao.clearRating(trackUri)
            } else {
                ratingDao.upsertRating(RatingEntity(trackUri, clamped, System.currentTimeMillis()))
            }
        }
    }

    fun saveSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            searchHistoryDao.saveSearchQuery(SearchHistoryEntity(trimmed, System.currentTimeMillis()))
        }
    }

    fun deleteSearchQuery(query: String) {
        scope.launch {
            searchHistoryDao.deleteSearchQuery(query)
        }
    }

    fun clearSearchHistory() {
        scope.launch {
            searchHistoryDao.clearSearchHistory()
        }
    }

    fun clearPlaybackHistory() {
        scope.launch {
            statsDao.clearHistory()
        }
    }

    fun resetAllStatistics() {
        scope.launch {
            statsDao.resetAllStatistics()
        }
    }

    fun setViewMode(mode: LibraryViewMode) {
        scope.launch {
            preferencesStore.setViewMode(mode)
        }
    }

    fun setCategorySort(category: AudioCategoryTab, option: AudioSortOption) {
        scope.launch {
            preferencesStore.setCategorySort(category, option)
        }
    }

    fun setHistoryRetentionDays(days: Int) {
        scope.launch {
            preferencesStore.setHistoryRetentionDays(days)
            val cutoff = System.currentTimeMillis() - days.coerceIn(7, 3650) * 86_400_000L
            statsDao.pruneHistoryOlderThan(cutoff)
        }
    }
}
