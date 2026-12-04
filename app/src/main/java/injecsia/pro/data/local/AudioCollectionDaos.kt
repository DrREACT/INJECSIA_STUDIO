package injecsia.pro.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtMillis DESC, name COLLATE NOCASE ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylist(playlistId: Long): List<PlaylistTrackEntity>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert
    suspend fun insertPlaylistTracks(entries: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
    suspend fun deletePlaylistTrackById(entryId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("UPDATE playlist_tracks SET position = :position WHERE id = :entryId")
    suspend fun updateTrackPosition(entryId: Long, position: Int)

    @Query(
        "UPDATE playlist_tracks SET trackUri = :newUri, titleSnapshot = :title, " +
            "artistSnapshot = :artist, albumSnapshot = :album, " +
            "durationMillisSnapshot = :durationMillis, displayNameSnapshot = :displayName " +
            "WHERE id = :entryId",
    )
    suspend fun relinkPlaylistTrack(
        entryId: Long,
        newUri: String,
        title: String,
        artist: String,
        album: String,
        durationMillis: Long,
        displayName: String,
    )

    @Query("UPDATE playlists SET updatedAtMillis = :updatedAtMillis WHERE id = :playlistId")
    suspend fun touchPlaylistUpdatedAt(playlistId: Long, updatedAtMillis: Long)

    @Query(
        "UPDATE playlist_tracks SET trackUri = :newUri, displayNameSnapshot = :newDisplayName " +
            "WHERE trackUri = :oldUri",
    )
    suspend fun updateTrackUriAcrossPlaylists(oldUri: String, newUri: String, newDisplayName: String)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int

    @Transaction
    suspend fun appendTracksToPlaylist(
        playlistId: Long,
        entries: List<PlaylistTrackEntity>,
        allowDuplicates: Boolean,
        nowMillis: Long,
    ): Int {
        val existing = getTracksForPlaylist(playlistId)
        val existingUris = existing.mapTo(HashSet()) { it.trackUri }
        var nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
        val toInsert = mutableListOf<PlaylistTrackEntity>()
        for (entry in entries) {
            if (!allowDuplicates && !existingUris.add(entry.trackUri)) continue
            toInsert.add(entry.copy(id = 0L, playlistId = playlistId, position = nextPos++))
        }
        if (toInsert.isNotEmpty()) {
            insertPlaylistTracks(toInsert)
            touchPlaylistUpdatedAt(playlistId, nowMillis)
        }
        return toInsert.size
    }

    @Transaction
    suspend fun removeEntryAndReindex(playlistId: Long, entryId: Long, nowMillis: Long) {
        deletePlaylistTrackById(entryId)
        val remaining = getTracksForPlaylist(playlistId)
        remaining.forEachIndexed { idx, item ->
            if (item.position != idx) {
                updateTrackPosition(item.id, idx)
            }
        }
        touchPlaylistUpdatedAt(playlistId, nowMillis)
    }

    @Transaction
    suspend fun reorderPlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int, nowMillis: Long) {
        val items = getTracksForPlaylist(playlistId).toMutableList()
        if (fromIndex !in items.indices || toIndex !in items.indices || fromIndex == toIndex) return
        val moved = items.removeAt(fromIndex)
        items.add(toIndex, moved)
        items.forEachIndexed { idx, item ->
            if (item.position != idx) {
                updateTrackPosition(item.id, idx)
            }
        }
        touchPlaylistUpdatedAt(playlistId, nowMillis)
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAtMillis DESC")
    fun observeAllFavorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackUri = :trackUri)")
    suspend fun isFavorite(trackUri: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorites(favorites: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE trackUri = :trackUri")
    suspend fun removeFavorite(trackUri: String)

    @Query("DELETE FROM favorites WHERE trackUri IN (:trackUris)")
    suspend fun removeFavorites(trackUris: List<String>)

    @Query("UPDATE OR REPLACE favorites SET trackUri = :newUri WHERE trackUri = :oldUri")
    suspend fun updateFavoriteTrackUri(oldUri: String, newUri: String)
}

@Dao
interface RatingDao {
    @Query("SELECT * FROM ratings")
    fun observeAllRatings(): Flow<List<RatingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRating(rating: RatingEntity)

    @Query("DELETE FROM ratings WHERE trackUri = :trackUri")
    suspend fun clearRating(trackUri: String)

    @Query("UPDATE OR REPLACE ratings SET trackUri = :newUri WHERE trackUri = :oldUri")
    suspend fun updateRatingTrackUri(oldUri: String, newUri: String)
}

@Dao
interface PlaybackStatsDao {
    @Query("SELECT * FROM track_statistics")
    fun observeAllTrackStats(): Flow<List<TrackStatisticsEntity>>

    @Query("SELECT * FROM track_statistics WHERE trackUri = :trackUri")
    suspend fun getTrackStats(trackUri: String): TrackStatisticsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackStats(stats: TrackStatisticsEntity)

    @Query("SELECT * FROM playback_history ORDER BY startedAtMillis DESC LIMIT :limit")
    fun observeHistory(limit: Int = 500): Flow<List<PlaybackHistoryEntity>>

    @Insert
    suspend fun insertHistory(entry: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history")
    suspend fun clearHistory()

    @Query("DELETE FROM playback_history WHERE startedAtMillis < :cutoffMillis")
    suspend fun pruneHistoryOlderThan(cutoffMillis: Long)

    @Query("DELETE FROM track_statistics")
    suspend fun clearAllTrackStats()

    @Transaction
    suspend fun resetAllStatistics() {
        clearAllTrackStats()
        clearHistory()
    }

    @Transaction
    suspend fun recordListeningSession(
        trackUri: String,
        title: String,
        artist: String,
        album: String,
        startedAtMillis: Long,
        endedAtMillis: Long,
        endStatus: String,
        listenedDurationMillis: Long,
        incrementPlayCount: Boolean,
        recordHistoryRow: Boolean,
        retentionCutoffMillis: Long,
    ) {
        if (listenedDurationMillis > 0L || incrementPlayCount) {
            val existing = getTrackStats(trackUri)
            val updated = if (existing == null) {
                TrackStatisticsEntity(
                    trackUri = trackUri,
                    playCount = if (incrementPlayCount) 1 else 0,
                    lastPlayedAt = if (incrementPlayCount) endedAtMillis else null,
                    firstPlayedAt = if (incrementPlayCount) startedAtMillis else null,
                    totalListeningTimeMillis = listenedDurationMillis.coerceAtLeast(0L),
                )
            } else {
                existing.copy(
                    playCount = existing.playCount + if (incrementPlayCount) 1 else 0,
                    lastPlayedAt = if (incrementPlayCount) endedAtMillis else existing.lastPlayedAt,
                    firstPlayedAt = existing.firstPlayedAt
                        ?: if (incrementPlayCount) startedAtMillis else null,
                    totalListeningTimeMillis = existing.totalListeningTimeMillis +
                        listenedDurationMillis.coerceAtLeast(0L),
                )
            }
            upsertTrackStats(updated)
        }

        if (recordHistoryRow) {
            insertHistory(
                PlaybackHistoryEntity(
                    trackUri = trackUri,
                    title = title,
                    artist = artist,
                    album = album,
                    startedAtMillis = startedAtMillis,
                    endStatus = endStatus,
                    listenedDurationMillis = listenedDurationMillis.coerceAtLeast(0L),
                ),
            )
            pruneHistoryOlderThan(retentionCutoffMillis)
        }
    }
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtMillis DESC LIMIT :limit")
    fun observeRecentSearches(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSearchQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()
}

@Dao
interface SmartPlaylistDao {
    @Query("SELECT * FROM smart_playlists ORDER BY updatedAtMillis DESC, name COLLATE NOCASE ASC")
    fun observeAllSmartPlaylists(): Flow<List<SmartPlaylistEntity>>

    @Query("SELECT * FROM smart_playlists WHERE id = :id")
    fun observeSmartPlaylist(id: Long): Flow<SmartPlaylistEntity?>

    @Insert
    suspend fun insertSmartPlaylist(entity: SmartPlaylistEntity): Long

    @Update
    suspend fun updateSmartPlaylist(entity: SmartPlaylistEntity)

    @Query("DELETE FROM smart_playlists WHERE id = :id")
    suspend fun deleteSmartPlaylist(id: Long)
}

@Dao
interface TagAuditDao {
    @Query("SELECT * FROM tag_audit_history ORDER BY createdAtMillis DESC, id DESC LIMIT :limit")
    fun observeAuditHistory(limit: Int = 250): Flow<List<TagAuditEntity>>

    @Insert
    suspend fun insertAudit(entity: TagAuditEntity): Long

    @Insert
    suspend fun insertSnapshot(snapshot: MetadataSnapshotEntity): Long

    @Query("SELECT * FROM metadata_snapshots WHERE id = :snapshotId")
    suspend fun getSnapshotById(snapshotId: Long): MetadataSnapshotEntity?

    @Query("SELECT * FROM tag_audit_history WHERE id = :auditId")
    suspend fun getAuditById(auditId: Long): TagAuditEntity?

    @Query("UPDATE tag_audit_history SET isUndone = :isUndone WHERE id = :auditId")
    suspend fun setAuditUndone(auditId: Long, isUndone: Boolean)

    @Query("UPDATE tag_audit_history SET trackUri = :newUri, displayName = :newDisplayName WHERE trackUri = :oldUri")
    suspend fun updateTrackUriInAudits(oldUri: String, newUri: String, newDisplayName: String)

    @Query("UPDATE metadata_snapshots SET trackUri = :newUri WHERE trackUri = :oldUri")
    suspend fun updateTrackUriInSnapshots(oldUri: String, newUri: String)

    @Query("DELETE FROM tag_audit_history")
    suspend fun clearAuditHistory()

    @Query("DELETE FROM metadata_snapshots")
    suspend fun clearSnapshots()
}

@Dao
interface DspDao {
    @Query("SELECT * FROM dsp_presets ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    fun observeAllPresets(): Flow<List<DspPresetEntity>>

    @Query("SELECT * FROM dsp_presets ORDER BY isBuiltIn DESC, name COLLATE NOCASE ASC")
    suspend fun getAllPresetsOnce(): List<DspPresetEntity>

    @Query("SELECT * FROM dsp_presets WHERE id = :id")
    suspend fun getPresetById(id: Long): DspPresetEntity?

    @Query("SELECT COUNT(*) FROM dsp_presets")
    suspend fun getPresetCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(entity: DspPresetEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPresets(entities: List<DspPresetEntity>)

    @Update
    suspend fun updatePreset(entity: DspPresetEntity)

    @Query("DELETE FROM dsp_presets WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomPreset(id: Long)

    @Query("SELECT * FROM dsp_profiles")
    fun observeAllProfiles(): Flow<List<DspProfileEntity>>

    @Query("SELECT * FROM dsp_profiles WHERE routeType = :routeType")
    suspend fun getProfile(routeType: String): DspProfileEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProfiles(entities: List<DspProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(entity: DspProfileEntity)
}

@Dao
interface AudiophileDao {
    @Query("SELECT * FROM output_device_profiles ORDER BY updatedAtMillis DESC")
    fun observeAllDeviceProfiles(): Flow<List<OutputDeviceProfileEntity>>

    @Query("SELECT * FROM output_device_profiles WHERE deviceKey = :deviceKey")
    suspend fun getProfileByDeviceKey(deviceKey: String): OutputDeviceProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeviceProfile(entity: OutputDeviceProfileEntity)

    @Query("DELETE FROM output_device_profiles WHERE deviceKey = :deviceKey")
    suspend fun deleteDeviceProfile(deviceKey: String)
}


