package injecsia.pro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_entries ORDER BY updatedAtMillis DESC")
    fun observeAllLyrics(): Flow<List<LyricsEntryEntity>>

    @Query("SELECT * FROM lyrics_entries WHERE trackUri = :trackUri LIMIT 1")
    suspend fun getLyricsForTrack(trackUri: String): LyricsEntryEntity?

    @Query("SELECT * FROM lyrics_entries WHERE trackUri = :trackUri LIMIT 1")
    fun observeLyricsForTrack(trackUri: String): Flow<LyricsEntryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entity: LyricsEntryEntity)

    @Query("DELETE FROM lyrics_entries WHERE trackUri = :trackUri")
    suspend fun deleteLyrics(trackUri: String)
}

@Dao
interface CueSheetDao {
    @Query("SELECT * FROM cue_sheets ORDER BY updatedAtMillis DESC")
    fun observeAllCueSheets(): Flow<List<CueSheetEntity>>

    @Query("SELECT * FROM cue_sheets WHERE id = :id LIMIT 1")
    suspend fun getCueSheetById(id: Long): CueSheetEntity?

    @Query("SELECT * FROM cue_sheets WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun getCueSheetBySourceUri(sourceUri: String): CueSheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCueSheet(entity: CueSheetEntity): Long

    @Query("DELETE FROM cue_sheets WHERE id = :id")
    suspend fun deleteCueSheet(id: Long)
}

@Dao
interface AudiobookDao {
    @Query("SELECT * FROM audiobooks ORDER BY COALESCE(lastPlayedAtMillis, 0) DESC, createdAtMillis DESC")
    fun observeAllAudiobooks(): Flow<List<AudiobookEntity>>

    @Query("SELECT * FROM audiobooks WHERE id = :id LIMIT 1")
    suspend fun getAudiobookById(id: Long): AudiobookEntity?

    @Query("SELECT * FROM audiobooks WHERE sourceUri = :sourceUri LIMIT 1")
    suspend fun getAudiobookBySourceUri(sourceUri: String): AudiobookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAudiobook(entity: AudiobookEntity): Long

    @Update
    suspend fun updateAudiobook(entity: AudiobookEntity)

    @Query("DELETE FROM audiobooks WHERE id = :id")
    suspend fun deleteAudiobook(id: Long)

    @Query(
        "UPDATE audiobooks SET currentChapterIndex = :chapterIndex, lastPositionMs = :positionMs, " +
            "lastPlayedAtMillis = :playedAtMillis WHERE id = :audiobookId",
    )
    suspend fun updatePlaybackProgress(
        audiobookId: Long,
        chapterIndex: Int,
        positionMs: Long,
        playedAtMillis: Long,
    )

    @Query("UPDATE audiobooks SET playbackSpeed = :speed WHERE id = :audiobookId")
    suspend fun updatePlaybackSpeed(audiobookId: Long, speed: Float)

    @Query("SELECT * FROM audiobook_chapters WHERE audiobookId = :audiobookId ORDER BY chapterIndex ASC")
    fun observeChapters(audiobookId: Long): Flow<List<AudiobookChapterEntity>>

    @Query("SELECT * FROM audiobook_chapters WHERE audiobookId = :audiobookId ORDER BY chapterIndex ASC")
    suspend fun getChaptersOnce(audiobookId: Long): List<AudiobookChapterEntity>

    @Insert
    suspend fun insertChapters(chapters: List<AudiobookChapterEntity>)

    @Query("DELETE FROM audiobook_chapters WHERE audiobookId = :audiobookId")
    suspend fun deleteChaptersForAudiobook(audiobookId: Long)

    @Transaction
    suspend fun replaceChapters(audiobookId: Long, chapters: List<AudiobookChapterEntity>) {
        deleteChaptersForAudiobook(audiobookId)
        if (chapters.isNotEmpty()) {
            insertChapters(chapters.map { it.copy(id = 0L, audiobookId = audiobookId) })
        }
    }

    @Query("SELECT * FROM audiobook_bookmarks WHERE audiobookId = :audiobookId ORDER BY chapterIndex ASC, positionMs ASC")
    fun observeBookmarks(audiobookId: Long): Flow<List<AudiobookBookmarkEntity>>

    @Query("SELECT * FROM audiobook_bookmarks ORDER BY createdAtMillis DESC")
    fun observeAllBookmarks(): Flow<List<AudiobookBookmarkEntity>>

    @Insert
    suspend fun insertBookmark(bookmark: AudiobookBookmarkEntity): Long

    @Query("DELETE FROM audiobook_bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: Long)
}

@Dao
interface PodcastDao {
    @Query("SELECT * FROM podcasts ORDER BY title COLLATE NOCASE ASC")
    fun observeAllPodcasts(): Flow<List<PodcastFeedEntity>>

    @Query("SELECT * FROM podcasts WHERE id = :id LIMIT 1")
    suspend fun getPodcastById(id: Long): PodcastFeedEntity?

    @Query("SELECT * FROM podcasts WHERE rssUrl = :rssUrl LIMIT 1")
    suspend fun getPodcastByUrl(rssUrl: String): PodcastFeedEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPodcast(feed: PodcastFeedEntity): Long

    @Query("DELETE FROM podcasts WHERE id = :id")
    suspend fun deletePodcast(id: Long)

    @Query("SELECT * FROM podcast_episodes WHERE podcastId = :podcastId ORDER BY publishedAtMillis DESC, id ASC")
    fun observeEpisodesForPodcast(podcastId: Long): Flow<List<PodcastEpisodeEntity>>

    @Query("SELECT * FROM podcast_episodes ORDER BY publishedAtMillis DESC")
    fun observeAllEpisodes(): Flow<List<PodcastEpisodeEntity>>

    @Query("SELECT * FROM podcast_episodes WHERE downloadStatus = 'COMPLETED' ORDER BY publishedAtMillis DESC")
    fun observeDownloadedEpisodes(): Flow<List<PodcastEpisodeEntity>>

    @Query("SELECT * FROM podcast_episodes WHERE lastPlayedAtMillis IS NOT NULL ORDER BY lastPlayedAtMillis DESC LIMIT 50")
    fun observeRecentlyPlayedEpisodes(): Flow<List<PodcastEpisodeEntity>>

    @Query("SELECT * FROM podcast_episodes WHERE id = :episodeId LIMIT 1")
    suspend fun getEpisodeById(episodeId: Long): PodcastEpisodeEntity?

    @Query("SELECT * FROM podcast_episodes WHERE podcastId = :podcastId AND guid = :guid LIMIT 1")
    suspend fun getEpisodeByGuid(podcastId: Long, guid: String): PodcastEpisodeEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEpisode(episode: PodcastEpisodeEntity): Long

    @Update
    suspend fun updateEpisode(episode: PodcastEpisodeEntity)

    @Query(
        "UPDATE podcast_episodes SET downloadStatus = :status, downloadProgress = :progress, " +
            "localFilePath = :localFilePath WHERE id = :episodeId",
    )
    suspend fun updateDownloadState(
        episodeId: Long,
        status: String,
        progress: Float,
        localFilePath: String?,
    )

    @Query(
        "UPDATE podcast_episodes SET lastPositionMs = :positionMs, lastPlayedAtMillis = :playedAtMillis, " +
            "isPlayed = :isPlayed WHERE id = :episodeId",
    )
    suspend fun updatePlaybackProgress(
        episodeId: Long,
        positionMs: Long,
        playedAtMillis: Long,
        isPlayed: Boolean,
    )

    @Query("UPDATE podcast_episodes SET isBookmarked = :bookmarked WHERE id = :episodeId")
    suspend fun setEpisodeBookmarked(episodeId: Long, bookmarked: Boolean)
}

@Dao
interface RadioDao {
    @Query("SELECT * FROM radio_stations ORDER BY isFavorite DESC, name COLLATE NOCASE ASC")
    fun observeAllStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE isFavorite = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeFavoriteStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE lastPlayedAtMillis IS NOT NULL ORDER BY lastPlayedAtMillis DESC LIMIT 20")
    fun observeRecentStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE id = :id LIMIT 1")
    suspend fun getStationById(id: Long): RadioStationEntity?

    @Query("SELECT * FROM radio_stations WHERE streamUrl = :streamUrl LIMIT 1")
    suspend fun getStationByUrl(streamUrl: String): RadioStationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStation(station: RadioStationEntity): Long

    @Query("DELETE FROM radio_stations WHERE id = :id")
    suspend fun deleteStation(id: Long)

    @Query("UPDATE radio_stations SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE radio_stations SET lastPlayedAtMillis = :playedAtMillis, playCount = playCount + 1 WHERE id = :id")
    suspend fun recordStationPlay(id: Long, playedAtMillis: Long)

    @Query("SELECT * FROM radio_history ORDER BY playedAtMillis DESC LIMIT 50")
    fun observeRadioHistory(): Flow<List<RadioHistoryEntity>>

    @Insert
    suspend fun insertRadioHistory(entry: RadioHistoryEntity)

    @Query("DELETE FROM radio_history")
    suspend fun clearRadioHistory()
}
