package injecsia.pro.data.audio

import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaybackEndStatus
import injecsia.pro.data.local.PlaybackStatsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Tracks real listening time & play counts without double-counting pauses, seeks, or duplicate Player events.
 */
class PlaybackStatsTracker(
    private val statsDao: PlaybackStatsDao,
    private val preferencesStore: LibraryPreferencesStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class ActiveSession(
        val track: AudioTrack,
        val startedAtMillis: Long,
        var activeSegmentStartMillis: Long? = null,
        var accumulatedListeningMillis: Long = 0L,
    )

    private var activeSession: ActiveSession? = null

    @Synchronized
    fun onTrackTransition(newTrack: AudioTrack?, isCurrentlyPlaying: Boolean, forceNewSession: Boolean = false) {
        val now = clockMillis()
        val existing = activeSession
        if (existing != null) {
            if (!forceNewSession && newTrack != null && existing.track.contentUri == newTrack.contentUri) {
                return
            }
            val endStatus = if (newTrack == null) PlaybackEndStatus.STOPPED else PlaybackEndStatus.SKIPPED
            finalizeSessionLocked(existing, endStatus, now, endedNaturally = false)
            activeSession = null
        }

        if (newTrack != null) {
            activeSession = ActiveSession(
                track = newTrack,
                startedAtMillis = now,
                activeSegmentStartMillis = if (isCurrentlyPlaying) now else null,
            )
        }
    }

    @Synchronized
    fun onIsPlayingChanged(isPlaying: Boolean) {
        val session = activeSession ?: return
        val now = clockMillis()
        if (isPlaying) {
            if (session.activeSegmentStartMillis == null) {
                session.activeSegmentStartMillis = now
            }
        } else {
            accumulateCurrentSegmentLocked(session, now)
        }
    }

    @Synchronized
    fun onTrackEndedNaturally() {
        val session = activeSession ?: return
        val now = clockMillis()
        finalizeSessionLocked(session, PlaybackEndStatus.COMPLETED, now, endedNaturally = true)
        activeSession = null
    }

    @Synchronized
    fun onPlaybackError() {
        val session = activeSession ?: return
        val now = clockMillis()
        finalizeSessionLocked(session, PlaybackEndStatus.ERROR, now, endedNaturally = false)
        activeSession = null
    }

    @Synchronized
    fun onServiceStopping() {
        val session = activeSession ?: return
        val now = clockMillis()
        finalizeSessionLocked(session, PlaybackEndStatus.STOPPED, now, endedNaturally = false)
        activeSession = null
    }

    private fun accumulateCurrentSegmentLocked(session: ActiveSession, nowMillis: Long) {
        val segmentStart = session.activeSegmentStartMillis ?: return
        if (nowMillis > segmentStart) {
            session.accumulatedListeningMillis += (nowMillis - segmentStart)
        }
        session.activeSegmentStartMillis = null
    }

    private fun finalizeSessionLocked(
        session: ActiveSession,
        endStatus: PlaybackEndStatus,
        nowMillis: Long,
        endedNaturally: Boolean,
    ) {
        accumulateCurrentSegmentLocked(session, nowMillis)
        val decision = evaluateSession(
            trackDurationMillis = session.track.durationMillis,
            listenedDurationMillis = session.accumulatedListeningMillis,
            endedNaturally = endedNaturally,
            endStatus = endStatus,
        )
        if (!decision.incrementPlayCount && !decision.recordHistoryRow && decision.listenedMillis <= 0L) {
            return
        }

        val track = session.track
        scope.launch {
            val retentionDays = runCatching {
                preferencesStore.historyRetentionDaysFlow.first()
            }.getOrDefault(LibraryPreferencesStore.DEFAULT_RETENTION_DAYS)
            val cutoffMillis = nowMillis - retentionDays * 86_400_000L

            runCatching {
                statsDao.recordListeningSession(
                    trackUri = track.contentUri,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    startedAtMillis = session.startedAtMillis,
                    endedAtMillis = nowMillis,
                    endStatus = endStatus.name,
                    listenedDurationMillis = decision.listenedMillis,
                    incrementPlayCount = decision.incrementPlayCount,
                    recordHistoryRow = decision.recordHistoryRow,
                    retentionCutoffMillis = cutoffMillis,
                )
            }
        }
    }

    data class SessionDecision(
        val incrementPlayCount: Boolean,
        val recordHistoryRow: Boolean,
        val listenedMillis: Long,
    )

    companion object {
        private const val MIN_PLAY_COUNT_MS = 15_000L
        private const val MIN_HISTORY_RECORD_MS = 2_000L

        internal fun evaluateSession(
            trackDurationMillis: Long,
            listenedDurationMillis: Long,
            endedNaturally: Boolean,
            endStatus: PlaybackEndStatus,
        ): SessionDecision {
            val safeListened = listenedDurationMillis.coerceAtLeast(0L)
            val countThreshold = if (trackDurationMillis in 1L..25_000L) {
                (trackDurationMillis * 0.4).toLong().coerceAtLeast(1_500L)
            } else {
                MIN_PLAY_COUNT_MS
            }
            val incrementPlayCount = (safeListened >= countThreshold) ||
                (endedNaturally && safeListened >= 1_000L)
            val recordHistoryRow = incrementPlayCount ||
                safeListened >= MIN_HISTORY_RECORD_MS ||
                endStatus == PlaybackEndStatus.ERROR

            return SessionDecision(
                incrementPlayCount = incrementPlayCount,
                recordHistoryRow = recordHistoryRow,
                listenedMillis = safeListened,
            )
        }
    }
}
