package injecsia.pro.core.model

enum class PlaylistDuplicatePolicy {
    ALLOW_DUPLICATES,
    SKIP_DUPLICATES,
}

data class UserPlaylist(
    val id: Long,
    val name: String,
    val description: String,
    val coverUri: String?,
    val allowDuplicates: Boolean,
    val trackCount: Int,
    val totalDurationMillis: Long,
    val unavailableCount: Int = 0,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

data class PlaylistTrackEntry(
    val entryId: Long,
    val playlistId: Long,
    val position: Int,
    val trackUri: String,
    val track: AudioTrack?,
    val titleSnapshot: String,
    val artistSnapshot: String,
    val albumSnapshot: String,
    val durationMillisSnapshot: Long,
    val displayNameSnapshot: String,
    val isAvailable: Boolean,
)

enum class SmartPlaylistCombinator {
    AND,
    OR,
    NOT,
}

enum class SmartConditionField {
    ARTIST,
    ALBUM,
    GENRE,
    YEAR,
    RATING,
    PLAY_COUNT,
    LAST_PLAYED_DAYS_AGO,
    DURATION_SECONDS,
    FILE_FORMAT,
    LOSSLESS,
    FAVORITE,
}

enum class SmartConditionOperator {
    CONTAINS,
    EQUALS,
    NOT_EQUALS,
    GREATER_THAN,
    GREATER_OR_EQUAL,
    LESS_THAN,
    LESS_OR_EQUAL,
    IS_TRUE,
    IS_FALSE,
    NEVER_OR_OLDER_THAN_DAYS,
    WITHIN_LAST_DAYS,
}

data class SmartPlaylistRule(
    val field: SmartConditionField,
    val operator: SmartConditionOperator,
    val value: String = "",
)

enum class SmartPlaylistLimit(val maxItems: Int?) {
    LIMIT_20(20),
    LIMIT_50(50),
    LIMIT_100(100),
    LIMIT_500(500),
    UNLIMITED(null),
}

enum class SmartSortOrder {
    TITLE_ASC,
    MOST_PLAYED_DESC,
    RECENTLY_ADDED_DESC,
    RATING_DESC,
    LAST_PLAYED_DESC,
}

data class SmartPlaylistDefinition(
    val id: Long,
    val name: String,
    val description: String,
    val combinator: SmartPlaylistCombinator = SmartPlaylistCombinator.AND,
    val rules: List<SmartPlaylistRule> = emptyList(),
    val limit: SmartPlaylistLimit = SmartPlaylistLimit.UNLIMITED,
    val sortOrder: SmartSortOrder = SmartSortOrder.TITLE_ASC,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
)

data class PlaylistImportReport(
    val importedPlaylistId: Long?,
    val playlistName: String,
    val totalEntries: Int,
    val matchedCount: Int,
    val relinkedCount: Int,
    val unavailableCount: Int,
    val errorMessage: String? = null,
)
