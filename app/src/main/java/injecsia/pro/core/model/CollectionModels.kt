package injecsia.pro.core.model

enum class LibraryViewMode {
    LIST,
    GRID,
}

enum class AudioSortField {
    TITLE,
    ARTIST,
    ALBUM,
    ALBUM_ARTIST,
    GENRE,
    YEAR,
    DURATION,
    FILE_SIZE,
    DATE_ADDED,
    LAST_PLAYED,
    PLAY_COUNT,
    RATING,
}

enum class SortDirection {
    ASCENDING,
    DESCENDING,
}

data class AudioSortOption(
    val field: AudioSortField = AudioSortField.TITLE,
    val direction: SortDirection = SortDirection.ASCENDING,
)

enum class LosslessFilter {
    ALL,
    LOSSLESS_ONLY,
    LOSSY_ONLY,
}

enum class DurationFilter {
    ALL,
    UNDER_2_MIN,
    TWO_TO_5_MIN,
    OVER_5_MIN,
}

enum class PlayCountFilter {
    ALL,
    NEVER_PLAYED,
    PLAYED_AT_LEAST_ONCE,
    FREQUENT_5_PLUS,
}

enum class AddedRecencyFilter {
    ALL,
    LAST_7_DAYS,
    LAST_30_DAYS,
    LAST_90_DAYS,
}

data class AudioFilterCriteria(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val minYear: Int? = null,
    val maxYear: Int? = null,
    val durationFilter: DurationFilter = DurationFilter.ALL,
    val formats: Set<String> = emptySet(),
    val losslessFilter: LosslessFilter = LosslessFilter.ALL,
    val favoritesOnly: Boolean = false,
    val playCountFilter: PlayCountFilter = PlayCountFilter.ALL,
    val addedRecencyFilter: AddedRecencyFilter = AddedRecencyFilter.ALL,
) {
    val activeFilterCount: Int
        get() = listOf(
            artist != null,
            album != null,
            genre != null,
            minYear != null || maxYear != null,
            durationFilter != DurationFilter.ALL,
            formats.isNotEmpty(),
            losslessFilter != LosslessFilter.ALL,
            favoritesOnly,
            playCountFilter != PlayCountFilter.ALL,
            addedRecencyFilter != AddedRecencyFilter.ALL,
        ).count { it }

    val isActive: Boolean get() = activeFilterCount > 0
}

enum class SearchField {
    TITLE,
    ARTIST,
    ALBUM_ARTIST,
    ALBUM,
    GENRE,
    COMPOSER,
    YEAR,
    FILE_NAME,
}

data class SearchConfig(
    val query: String = "",
    val fuzzyEnabled: Boolean = true,
    val selectedFields: Set<SearchField> = SearchField.entries.toSet(),
    val filterCriteria: AudioFilterCriteria = AudioFilterCriteria(),
)

data class TrackStatInfo(
    val trackUri: String,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,
    val firstPlayedAt: Long? = null,
    val totalListeningTimeMillis: Long = 0L,
)

enum class PlaybackEndStatus {
    COMPLETED,
    SKIPPED,
    STOPPED,
    ERROR,
}

data class PlaybackHistoryItem(
    val id: Long,
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val startedAtMillis: Long,
    val endStatus: PlaybackEndStatus,
    val listenedDurationMillis: Long,
)

data class LibraryCollectionSummary(
    val favoritesCount: Int = 0,
    val recentlyPlayedCount: Int = 0,
    val mostPlayedCount: Int = 0,
    val leastPlayedCount: Int = 0,
    val neverPlayedCount: Int = 0,
    val recentlyAddedCount: Int = 0,
    val historyCount: Int = 0,
    val playlistsCount: Int = 0,
    val smartPlaylistsCount: Int = 0,
)
