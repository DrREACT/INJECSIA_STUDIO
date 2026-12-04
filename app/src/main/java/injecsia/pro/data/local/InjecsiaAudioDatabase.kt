package injecsia.pro.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        FavoriteEntity::class,
        RatingEntity::class,
        PlaybackHistoryEntity::class,
        TrackStatisticsEntity::class,
        SearchHistoryEntity::class,
        SmartPlaylistEntity::class,
        TagAuditEntity::class,
        MetadataSnapshotEntity::class,
        DspPresetEntity::class,
        DspProfileEntity::class,
        OutputDeviceProfileEntity::class,
        LyricsEntryEntity::class,
        CueSheetEntity::class,
        AudiobookEntity::class,
        AudiobookChapterEntity::class,
        AudiobookBookmarkEntity::class,
        PodcastFeedEntity::class,
        PodcastEpisodeEntity::class,
        RadioStationEntity::class,
        RadioHistoryEntity::class,
    ],
    version = 5,
    exportSchema = true,
)
abstract class InjecsiaAudioDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun ratingDao(): RatingDao
    abstract fun playbackStatsDao(): PlaybackStatsDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun smartPlaylistDao(): SmartPlaylistDao
    abstract fun tagAuditDao(): TagAuditDao
    abstract fun dspDao(): DspDao
    abstract fun audiophileDao(): AudiophileDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun cueSheetDao(): CueSheetDao
    abstract fun audiobookDao(): AudiobookDao
    abstract fun podcastDao(): PodcastDao
    abstract fun radioDao(): RadioDao

    companion object {
        private const val DATABASE_NAME = "injecsia_audio_collection.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tag_audit_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `batchGroupId` TEXT,
                        `trackUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `changedFieldsJson` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `backupFilePath` TEXT,
                        `undoSnapshotId` INTEGER,
                        `isUndone` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tag_audit_history_trackUri` ON `tag_audit_history` (`trackUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tag_audit_history_createdAtMillis` ON `tag_audit_history` (`createdAtMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tag_audit_history_batchGroupId` ON `tag_audit_history` (`batchGroupId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `metadata_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `trackUri` TEXT NOT NULL,
                        `beforeFieldsJson` TEXT NOT NULL,
                        `afterFieldsJson` TEXT NOT NULL,
                        `beforeCoverHash` TEXT,
                        `afterCoverHash` TEXT,
                        `beforeCoverBackupPath` TEXT,
                        `afterCoverBackupPath` TEXT,
                        `canRestore` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_metadata_snapshots_trackUri` ON `metadata_snapshots` (`trackUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_metadata_snapshots_createdAtMillis` ON `metadata_snapshots` (`createdAtMillis`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dsp_presets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `payloadSerialized` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dsp_presets_name` ON `dsp_presets` (`name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dsp_presets_isBuiltIn` ON `dsp_presets` (`isBuiltIn`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dsp_presets_updatedAtMillis` ON `dsp_presets` (`updatedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dsp_profiles` (
                        `routeType` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `autoSwitchEnabled` INTEGER NOT NULL,
                        `linkedPresetId` INTEGER,
                        `linkedPresetName` TEXT NOT NULL,
                        `futureAutoRulesJson` TEXT NOT NULL,
                        PRIMARY KEY(`routeType`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_dsp_profiles_linkedPresetId` ON `dsp_profiles` (`linkedPresetId`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `output_device_profiles` (
                        `deviceKey` TEXT NOT NULL,
                        `deviceName` TEXT NOT NULL,
                        `deviceType` TEXT NOT NULL,
                        `sampleRatePreferenceHz` INTEGER,
                        `outputBitDepth` TEXT NOT NULL,
                        `preferredMixerBehavior` TEXT NOT NULL,
                        `hiResMode` TEXT NOT NULL,
                        `bitPerfectRequested` INTEGER NOT NULL,
                        `resamplerMode` TEXT NOT NULL,
                        `ditherEnabled` INTEGER NOT NULL,
                        `tpdfEnabled` INTEGER NOT NULL,
                        `noiseShapingEnabled` INTEGER NOT NULL,
                        `lastUsedSampleRateHz` INTEGER,
                        `lastUsedFormatLabel` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`deviceKey`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_output_device_profiles_deviceType` ON `output_device_profiles` (`deviceType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_output_device_profiles_updatedAtMillis` ON `output_device_profiles` (`updatedAtMillis`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyrics_entries` (
                        `trackUri` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `formatName` TEXT NOT NULL,
                        `offsetMs` INTEGER NOT NULL,
                        `isSynchronized` INTEGER NOT NULL,
                        `hasWordTiming` INTEGER NOT NULL,
                        `rawContent` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`trackUri`)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_entries_updatedAtMillis` ON `lyrics_entries` (`updatedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cue_sheets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `performer` TEXT NOT NULL,
                        `genre` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `audioFileReference` TEXT NOT NULL,
                        `audioFileUri` TEXT,
                        `audioDurationMs` INTEGER NOT NULL,
                        `tracksSerialized` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_cue_sheets_sourceUri` ON `cue_sheets` (`sourceUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cue_sheets_updatedAtMillis` ON `cue_sheets` (`updatedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audiobooks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `narrator` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `folderKey` TEXT NOT NULL,
                        `coverUri` TEXT,
                        `totalDurationMs` INTEGER NOT NULL,
                        `currentChapterIndex` INTEGER NOT NULL,
                        `lastPositionMs` INTEGER NOT NULL,
                        `playbackSpeed` REAL NOT NULL,
                        `lastPlayedAtMillis` INTEGER,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_audiobooks_sourceUri` ON `audiobooks` (`sourceUri`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobooks_category` ON `audiobooks` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobooks_lastPlayedAtMillis` ON `audiobooks` (`lastPlayedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audiobook_chapters` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `audiobookId` INTEGER NOT NULL,
                        `chapterIndex` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `startMs` INTEGER NOT NULL,
                        `endMs` INTEGER,
                        `durationMs` INTEGER NOT NULL,
                        FOREIGN KEY(`audiobookId`) REFERENCES `audiobooks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobook_chapters_audiobookId` ON `audiobook_chapters` (`audiobookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobook_chapters_audiobookId_chapterIndex` ON `audiobook_chapters` (`audiobookId`, `chapterIndex`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audiobook_bookmarks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `audiobookId` INTEGER NOT NULL,
                        `chapterIndex` INTEGER NOT NULL,
                        `chapterTitle` TEXT NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`audiobookId`) REFERENCES `audiobooks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobook_bookmarks_audiobookId` ON `audiobook_bookmarks` (`audiobookId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audiobook_bookmarks_createdAtMillis` ON `audiobook_bookmarks` (`createdAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `podcasts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `rssUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `imageUrl` TEXT,
                        `language` TEXT NOT NULL,
                        `lastRefreshedMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_podcasts_rssUrl` ON `podcasts` (`rssUrl`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_podcasts_lastRefreshedMillis` ON `podcasts` (`lastRefreshedMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `podcast_episodes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `podcastId` INTEGER NOT NULL,
                        `guid` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `audioUrl` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `imageUrl` TEXT,
                        `pubDateText` TEXT NOT NULL,
                        `publishedAtMillis` INTEGER NOT NULL,
                        `durationMillis` INTEGER NOT NULL,
                        `localFilePath` TEXT,
                        `downloadStatus` TEXT NOT NULL,
                        `downloadProgress` REAL NOT NULL,
                        `lastPositionMs` INTEGER NOT NULL,
                        `isBookmarked` INTEGER NOT NULL,
                        `isPlayed` INTEGER NOT NULL,
                        `lastPlayedAtMillis` INTEGER,
                        FOREIGN KEY(`podcastId`) REFERENCES `podcasts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_podcast_episodes_podcastId` ON `podcast_episodes` (`podcastId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_podcast_episodes_podcastId_guid` ON `podcast_episodes` (`podcastId`, `guid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_podcast_episodes_publishedAtMillis` ON `podcast_episodes` (`publishedAtMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_podcast_episodes_lastPlayedAtMillis` ON `podcast_episodes` (`lastPlayedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `radio_stations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `country` TEXT NOT NULL,
                        `bitrateKbps` INTEGER,
                        `codecHint` TEXT NOT NULL,
                        `homepageUrl` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `lastPlayedAtMillis` INTEGER,
                        `playCount` Int NOT NULL
                    )
                    """.trimIndent().replace("`playCount` Int NOT NULL", "`playCount` INTEGER NOT NULL"),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_radio_stations_streamUrl` ON `radio_stations` (`streamUrl`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_radio_stations_category` ON `radio_stations` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_radio_stations_isFavorite` ON `radio_stations` (`isFavorite`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_radio_stations_lastPlayedAtMillis` ON `radio_stations` (`lastPlayedAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `radio_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `stationId` INTEGER NOT NULL,
                        `stationName` TEXT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `streamMetadataTitle` TEXT NOT NULL,
                        `playedAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_radio_history_stationId` ON `radio_history` (`stationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_radio_history_playedAtMillis` ON `radio_history` (`playedAtMillis`)")
            }
        }

        @Volatile
        private var instance: InjecsiaAudioDatabase? = null

        fun getInstance(context: Context): InjecsiaAudioDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    InjecsiaAudioDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
