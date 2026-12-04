package injecsia.pro.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playlists",
    indices = [
        Index(value = ["name"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val coverUri: String? = null,
    val allowDuplicates: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["trackUri"]),
        Index(value = ["playlistId", "position"]),
    ],
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val trackUri: String,
    val position: Int,
    val titleSnapshot: String,
    val artistSnapshot: String,
    val albumSnapshot: String,
    val durationMillisSnapshot: Long,
    val displayNameSnapshot: String,
    val addedAtMillis: Long,
)

@Entity(
    tableName = "favorites",
    indices = [
        Index(value = ["addedAtMillis"]),
    ],
)
data class FavoriteEntity(
    @PrimaryKey val trackUri: String,
    val addedAtMillis: Long,
)

@Entity(
    tableName = "ratings",
    indices = [
        Index(value = ["rating"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class RatingEntity(
    @PrimaryKey val trackUri: String,
    val rating: Int,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "playback_history",
    indices = [
        Index(value = ["trackUri"]),
        Index(value = ["startedAtMillis"]),
    ],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val startedAtMillis: Long,
    val endStatus: String,
    val listenedDurationMillis: Long,
)

@Entity(
    tableName = "track_statistics",
    indices = [
        Index(value = ["playCount"]),
        Index(value = ["lastPlayedAt"]),
    ],
)
data class TrackStatisticsEntity(
    @PrimaryKey val trackUri: String,
    val playCount: Int = 0,
    val lastPlayedAt: Long? = null,
    val firstPlayedAt: Long? = null,
    val totalListeningTimeMillis: Long = 0L,
)

@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["searchedAtMillis"]),
    ],
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAtMillis: Long,
)

@Entity(
    tableName = "smart_playlists",
    indices = [
        Index(value = ["name"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class SmartPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val combinator: String,
    val rulesJson: String,
    val maxResults: Int? = null,
    val sortOrder: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "tag_audit_history",
    indices = [
        Index(value = ["trackUri"]),
        Index(value = ["createdAtMillis"]),
        Index(value = ["batchGroupId"]),
    ],
)
data class TagAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val batchGroupId: String? = null,
    val trackUri: String,
    val displayName: String,
    val actionType: String,
    val status: String,
    val changedFieldsJson: String,
    val errorMessage: String? = null,
    val backupFilePath: String? = null,
    val undoSnapshotId: Long? = null,
    val isUndone: Boolean = false,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "metadata_snapshots",
    indices = [
        Index(value = ["trackUri"]),
        Index(value = ["createdAtMillis"]),
    ],
)
data class MetadataSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackUri: String,
    val beforeFieldsJson: String,
    val afterFieldsJson: String,
    val beforeCoverHash: String? = null,
    val afterCoverHash: String? = null,
    val beforeCoverBackupPath: String? = null,
    val afterCoverBackupPath: String? = null,
    val canRestore: Boolean = true,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "dsp_presets",
    indices = [
        Index(value = ["name"]),
        Index(value = ["isBuiltIn"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class DspPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val isBuiltIn: Boolean = false,
    val payloadSerialized: String,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "dsp_profiles",
    indices = [
        Index(value = ["linkedPresetId"]),
    ],
)
data class DspProfileEntity(
    @PrimaryKey val routeType: String,
    val name: String,
    val autoSwitchEnabled: Boolean = true,
    val linkedPresetId: Long? = null,
    val linkedPresetName: String = "Flat",
    val futureAutoRulesJson: String = "",
)

@Entity(
    tableName = "output_device_profiles",
    indices = [
        Index(value = ["deviceType"]),
        Index(value = ["updatedAtMillis"]),
    ],
)
data class OutputDeviceProfileEntity(
    @PrimaryKey val deviceKey: String,
    val deviceName: String,
    val deviceType: String,
    val sampleRatePreferenceHz: Int? = null,
    val outputBitDepth: String,
    val preferredMixerBehavior: String,
    val hiResMode: String,
    val bitPerfectRequested: Boolean = false,
    val resamplerMode: String,
    val ditherEnabled: Boolean = false,
    val tpdfEnabled: Boolean = true,
    val noiseShapingEnabled: Boolean = false,
    val lastUsedSampleRateHz: Int? = null,
    val lastUsedFormatLabel: String = "Auto",
    val updatedAtMillis: Long,
)

