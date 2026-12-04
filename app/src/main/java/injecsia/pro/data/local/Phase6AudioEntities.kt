package injecsia.pro.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "lyrics_entries",
    indices = [
        Index(value = ["updatedAtMillis"]),
    ],
)
data class LyricsEntryEntity(
    @PrimaryKey val trackUri: String,
    val title: String,
    val artist: String,
    val sourceLabel: String,
    val formatName: String,
    val offsetMs: Long = 0L,
    val isSynchronized: Boolean = false,
    val hasWordTiming: Boolean = false,
    val rawContent: String,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "cue_sheets",
    indices = [
        Index(value = ["sourceUri"], unique = true),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class CueSheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUri: String,
    val displayName: String,
    val title: String,
    val performer: String,
    val genre: String = "",
    val date: String = "",
    val audioFileReference: String = "",
    val audioFileUri: String? = null,
    val audioDurationMs: Long = 0L,
    val tracksSerialized: String,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "audiobooks",
    indices = [
        Index(value = ["sourceUri"], unique = true),
        Index(value = ["category"]),
        Index(value = ["lastPlayedAtMillis"]),
    ],
)
data class AudiobookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val author: String,
    val narrator: String = "",
    val category: String = "Ümumi",
    val sourceUri: String,
    val folderKey: String = "audiobook",
    val coverUri: String? = null,
    val totalDurationMs: Long = 0L,
    val currentChapterIndex: Int = 0,
    val lastPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val lastPlayedAtMillis: Long? = null,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "audiobook_chapters",
    foreignKeys = [
        ForeignKey(
            entity = AudiobookEntity::class,
            parentColumns = ["id"],
            childColumns = ["audiobookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["audiobookId"]),
        Index(value = ["audiobookId", "chapterIndex"]),
    ],
)
data class AudiobookChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val audiobookId: Long,
    val chapterIndex: Int,
    val title: String,
    val sourceUri: String,
    val startMs: Long = 0L,
    val endMs: Long? = null,
    val durationMs: Long = 0L,
)

@Entity(
    tableName = "audiobook_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = AudiobookEntity::class,
            parentColumns = ["id"],
            childColumns = ["audiobookId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["audiobookId"]),
        Index(value = ["createdAtMillis"]),
    ],
)
data class AudiobookBookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val audiobookId: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val positionMs: Long,
    val name: String,
    val note: String = "",
    val createdAtMillis: Long,
)

@Entity(
    tableName = "podcasts",
    indices = [
        Index(value = ["rssUrl"], unique = true),
        Index(value = ["lastRefreshedMillis"]),
    ],
)
data class PodcastFeedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rssUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val imageUrl: String? = null,
    val language: String = "",
    val lastRefreshedMillis: Long,
)

@Entity(
    tableName = "podcast_episodes",
    foreignKeys = [
        ForeignKey(
            entity = PodcastFeedEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["podcastId"]),
        Index(value = ["podcastId", "guid"], unique = true),
        Index(value = ["publishedAtMillis"]),
        Index(value = ["lastPlayedAtMillis"]),
    ],
)
data class PodcastEpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val podcastId: Long,
    val guid: String,
    val title: String,
    val description: String,
    val audioUrl: String,
    val mimeType: String = "audio/mpeg",
    val imageUrl: String? = null,
    val pubDateText: String = "",
    val publishedAtMillis: Long = 0L,
    val durationMillis: Long = 0L,
    val localFilePath: String? = null,
    val downloadStatus: String = "NOT_DOWNLOADED",
    val downloadProgress: Float = 0f,
    val lastPositionMs: Long = 0L,
    val isBookmarked: Boolean = false,
    val isPlayed: Boolean = false,
    val lastPlayedAtMillis: Long? = null,
)

@Entity(
    tableName = "radio_stations",
    indices = [
        Index(value = ["streamUrl"], unique = true),
        Index(value = ["category"]),
        Index(value = ["isFavorite"]),
        Index(value = ["lastPlayedAtMillis"]),
    ],
)
data class RadioStationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val streamUrl: String,
    val category: String = "Ümumi",
    val country: String = "",
    val bitrateKbps: Int? = null,
    val codecHint: String = "AUTO",
    val homepageUrl: String = "",
    val isFavorite: Boolean = false,
    val lastPlayedAtMillis: Long? = null,
    val playCount: Int = 0,
)

@Entity(
    tableName = "radio_history",
    indices = [
        Index(value = ["stationId"]),
        Index(value = ["playedAtMillis"]),
    ],
)
data class RadioHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val stationId: Long,
    val stationName: String,
    val streamUrl: String,
    val streamMetadataTitle: String = "",
    val playedAtMillis: Long,
)
