package injecsia.pro.data.audio

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.PlaybackQueue
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.PlaybackStatus
import injecsia.pro.core.model.RepeatModeState
import injecsia.pro.media.service.AudioPlaybackService
import injecsia.pro.media.service.MediaItemMapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlaybackRepository(
    context: Context,
    private val persistenceStore: PlaybackPersistenceStore,
    private val audioScanner: AudioScanner = AudioScanner(context),
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var hasAttemptedRestore = false

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private val _queue = MutableStateFlow(PlaybackQueue())
    val queue: StateFlow<PlaybackQueue> = _queue.asStateFlow()

    init {
        connectController()
    }

    fun connectController() {
        if (controller != null || controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, AudioPlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future

        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { mediaController ->
                        controller = mediaController
                        mediaController.addListener(ControllerListener())
                        syncFromController(mediaController)
                        if (!hasAttemptedRestore) {
                            hasAttemptedRestore = true
                            restoreQueueIfEmpty(mediaController)
                        }
                    }
                    .onFailure { error ->
                        controllerFuture = null
                        Log.e(TAG, "Failed to connect MediaController", error)
                        _playbackState.value = _playbackState.value.copy(
                            isServiceConnected = false,
                            status = PlaybackStatus.ERROR,
                            errorMessage = "Audio xidməti ilə bağlantı qurula bilmədi.",
                        )
                    }
            },
            MoreExecutors.directExecutor(),
        )
    }

    private fun restoreQueueIfEmpty(player: MediaController) {
        if (player.mediaItemCount > 0) return
        scope.launch(Dispatchers.IO) {
            val persisted = persistenceStore.loadPlaybackSnapshot()
            if (persisted.queue.isEmpty()) return@launch

            val validTracks = persisted.queue
                .filter { it.mediaCategory != MediaItemCategory.RADIO }
                .filter {
                    it.contentUri.startsWith("http://", ignoreCase = true) ||
                        it.contentUri.startsWith("https://", ignoreCase = true) ||
                        audioScanner.isUriAccessible(it.contentUri)
                }
            val skippedCount = persisted.queue.size - validTracks.size

            scope.launch(Dispatchers.Main.immediate) {
                if (player.mediaItemCount > 0) return@launch
                if (validTracks.isEmpty()) {
                    _playbackState.value = _playbackState.value.copy(
                        errorMessage = "Əvvəlki növbədəki fayllara giriş artıq mövcud deyil.",
                    )
                    return@launch
                }

                val targetTrack = persisted.queue.getOrNull(persisted.currentIndex)
                val restoredIndex = targetTrack?.let { target ->
                    validTracks.indexOfFirst { it.contentUri == target.contentUri }.takeIf { it >= 0 }
                } ?: 0

                player.repeatMode = persisted.repeatMode.toPlayerRepeatMode()
                player.shuffleModeEnabled = persisted.shuffleEnabled
                player.setMediaItems(
                    validTracks.map { MediaItemMapper.toMediaItem(it) },
                    restoredIndex,
                    persisted.positionMillis,
                )
                player.prepare()
                player.playWhenReady = false
                syncFromController(player)

                if (skippedCount > 0) {
                    _playbackState.value = _playbackState.value.copy(
                        errorMessage = "$skippedCount əlçatmaz mahnı bərpa zamanı ötürüldü.",
                    )
                }
            }
        }
    }

    fun playTracks(
        tracks: List<AudioTrack>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
    ) {
        if (tracks.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, tracks.lastIndex)
        val player = controller ?: run {
            connectController()
            _playbackState.value = _playbackState.value.copy(
                errorMessage = "Audio xidməti hazırlanır, yenidən cəhd edin.",
            )
            return
        }

        val mediaItems = tracks.map { MediaItemMapper.toMediaItem(it) }
        player.setMediaItems(mediaItems, safeIndex, startPositionMs.coerceAtLeast(0L))
        player.prepare()
        player.play()
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun playTrackNext(track: AudioTrack) {
        val player = controller ?: run {
            connectController()
            return
        }
        if (player.mediaItemCount == 0) {
            playTracks(listOf(track), 0)
            return
        }
        val insertIndex = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItem(insertIndex, MediaItemMapper.toMediaItem(track))
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun addToQueue(track: AudioTrack) {
        val player = controller ?: run {
            connectController()
            return
        }
        if (player.mediaItemCount == 0) {
            player.setMediaItems(listOf(MediaItemMapper.toMediaItem(track)), 0, 0L)
            player.prepare()
        } else {
            player.addMediaItem(MediaItemMapper.toMediaItem(track))
        }
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun addTracksToQueue(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        val player = controller ?: run {
            connectController()
            return
        }
        val mediaItems = tracks.map { MediaItemMapper.toMediaItem(it) }
        if (player.mediaItemCount == 0) {
            player.setMediaItems(mediaItems, 0, 0L)
            player.prepare()
        } else {
            player.addMediaItems(mediaItems)
        }
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun skipToQueueIndex(index: Int) {
        val player = controller ?: return
        if (index !in 0 until player.mediaItemCount) return
        player.seekToDefaultPosition(index)
        if (player.playbackState == Player.STATE_IDLE) {
            player.prepare()
        }
        player.play()
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun reorderQueue(fromIndex: Int, toIndex: Int) {
        val player = controller ?: return
        val count = player.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        player.moveMediaItem(fromIndex, toIndex)
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun removeFromQueue(indices: Set<Int>) {
        val player = controller ?: return
        if (indices.isEmpty()) return
        val validDescending = indices
            .filter { it in 0 until player.mediaItemCount }
            .sortedDescending()
        if (validDescending.isEmpty()) return

        validDescending.forEach { idx ->
            player.removeMediaItem(idx)
        }
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun clearQueue() {
        val player = controller ?: return
        player.stop()
        player.clearMediaItems()
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun isUriActivelyPlaying(uri: String): Boolean {
        val player = controller ?: return false
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx !in 0 until player.mediaItemCount) return false
        val currentTrack = MediaItemMapper.fromMediaItem(player.getMediaItemAt(currentIdx))
        return currentTrack.contentUri == uri && (player.isPlaying || player.playWhenReady)
    }

    fun pauseIfPlayingUri(uri: String) {
        val player = controller ?: return
        val currentIdx = player.currentMediaItemIndex
        if (currentIdx !in 0 until player.mediaItemCount) return
        val currentTrack = MediaItemMapper.fromMediaItem(player.getMediaItemAt(currentIdx))
        if (currentTrack.contentUri == uri && player.isPlaying) {
            player.pause()
            syncFromController(player)
        }
    }

    fun refreshTrackInQueue(oldUri: String, updatedTrack: AudioTrack, artworkBytes: ByteArray? = null) {
        val player = controller ?: return
        val count = player.mediaItemCount
        var changed = false
        for (idx in 0 until count) {
            val itemTrack = MediaItemMapper.fromMediaItem(player.getMediaItemAt(idx))
            if (itemTrack.contentUri == oldUri || itemTrack.contentUri == updatedTrack.contentUri) {
                player.replaceMediaItem(idx, MediaItemMapper.toMediaItem(updatedTrack, artworkBytes))
                changed = true
            }
        }
        if (changed) {
            syncFromController(player)
            persistSnapshotNow(player)
        }
    }

    fun removeUrisFromQueue(uris: Set<String>) {
        if (uris.isEmpty()) return
        val player = controller ?: return
        val indices = (0 until player.mediaItemCount).filter { idx ->
            MediaItemMapper.fromMediaItem(player.getMediaItemAt(idx)).contentUri in uris
        }
        if (indices.isEmpty()) return
        removeFromQueue(indices.toSet())
    }

    fun togglePlayPause() {
        val player = controller ?: run {
            connectController()
            return
        }
        if (player.mediaItemCount == 0) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                if (player.playbackState == Player.STATE_ENDED) {
                    player.seekToDefaultPosition(0)
                }
                player.prepare()
            }
            player.play()
        }
        syncFromController(player)
    }

    fun stopPlayback() {
        val player = controller ?: return
        player.stop()
        player.seekTo(0L)
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun seekToNext() {
        val player = controller ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
        syncFromController(player)
    }

    fun seekToPrevious() {
        val player = controller ?: return
        if (player.currentPosition > PREVIOUS_RESTART_THRESHOLD_MS || !player.hasPreviousMediaItem()) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
        syncFromController(player)
    }

    fun seekTo(positionMillis: Long) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.seekTo(positionMillis.coerceIn(0L, duration))
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun seekForward(deltaMillis: Long = DEFAULT_SEEK_STEP_MS) {
        val player = controller ?: return
        val duration = player.duration.takeIf { it > 0L }
        val target = (player.currentPosition + deltaMillis).let { pos ->
            if (duration != null) pos.coerceAtMost(duration) else pos
        }
        player.seekTo(target)
        syncFromController(player)
    }

    fun seekBackward(deltaMillis: Long = DEFAULT_SEEK_STEP_MS) {
        val player = controller ?: return
        val target = (player.currentPosition - deltaMillis).coerceAtLeast(0L)
        player.seekTo(target)
        syncFromController(player)
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        val next = when (_playbackState.value.repeatMode) {
            RepeatModeState.OFF -> RepeatModeState.ALL
            RepeatModeState.ALL -> RepeatModeState.ONE
            RepeatModeState.ONE -> RepeatModeState.OFF
        }
        player.repeatMode = next.toPlayerRepeatMode()
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
        syncFromController(player)
        persistSnapshotNow(player)
    }

    fun setPlaybackSpeed(speed: Float, preservePitch: Boolean = true) {
        val player = controller ?: return
        val clamped = speed.coerceIn(0.25f, 3.0f)
        val pitch = if (preservePitch) 1.0f else clamped
        player.playbackParameters = PlaybackParameters(clamped, pitch)
        syncFromController(player)
    }

    fun dismissError() {
        _playbackState.value = _playbackState.value.copy(errorMessage = null)
    }

    private fun syncFromController(player: MediaController) {
        val count = player.mediaItemCount
        val tracks = (0 until count).map { idx ->
            MediaItemMapper.fromMediaItem(player.getMediaItemAt(idx))
        }
        val currentIdx = if (count > 0) player.currentMediaItemIndex.coerceIn(0, count - 1) else -1
        val currentTrack = tracks.getOrNull(currentIdx)
        val duration = player.duration.takeIf { it > 0L }
            ?: currentTrack?.durationMillis
            ?: 0L

        val status = when {
            player.playerError != null -> PlaybackStatus.ERROR
            player.isPlaying -> PlaybackStatus.PLAYING
            player.playbackState == Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
            player.playbackState == Player.STATE_ENDED -> PlaybackStatus.ENDED
            player.playbackState == Player.STATE_READY -> {
                if (player.playWhenReady) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED
            }
            count > 0 -> PlaybackStatus.READY
            else -> PlaybackStatus.IDLE
        }

        val repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }

        _queue.value = PlaybackQueue(items = tracks, currentIndex = currentIdx)
        _playbackState.value = _playbackState.value.copy(
            currentTrack = currentTrack,
            currentIndex = currentIdx,
            positionMillis = player.currentPosition.coerceAtLeast(0L),
            durationMillis = duration,
            bufferedPositionMillis = player.bufferedPosition.coerceAtLeast(0L),
            status = status,
            repeatMode = repeatMode,
            shuffleEnabled = player.shuffleModeEnabled,
            playbackSpeed = player.playbackParameters.speed,
            errorMessage = player.playerError?.let(::mapPlayerError) ?: _playbackState.value.errorMessage,
            isServiceConnected = true,
        )

        updatePositionTicker(player.isPlaying)
    }

    private fun updatePositionTicker(isPlaying: Boolean) {
        if (!isPlaying) {
            positionTickerJob?.cancel()
            positionTickerJob = null
            return
        }
        if (positionTickerJob?.isActive == true) return
        positionTickerJob = scope.launch {
            while (isActive) {
                val player = controller ?: break
                if (!player.isPlaying) break
                val duration = player.duration.takeIf { it > 0L }
                    ?: _playbackState.value.currentTrack?.durationMillis
                    ?: 0L
                _playbackState.value = _playbackState.value.copy(
                    positionMillis = player.currentPosition.coerceAtLeast(0L),
                    durationMillis = duration,
                    bufferedPositionMillis = player.bufferedPosition.coerceAtLeast(0L),
                )
                delay(POSITION_TICK_MS)
            }
        }
    }

    private fun persistSnapshotNow(player: MediaController) {
        val tracks = (0 until player.mediaItemCount).map { idx ->
            MediaItemMapper.fromMediaItem(player.getMediaItemAt(idx))
        }
        val currentIdx = if (tracks.isNotEmpty()) player.currentMediaItemIndex else -1
        val pos = player.currentPosition.coerceAtLeast(0L)
        val repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }
        val shuffle = player.shuffleModeEnabled

        scope.launch(Dispatchers.IO) {
            runCatching {
                persistenceStore.savePlaybackSnapshot(
                    queue = tracks,
                    currentIndex = currentIdx,
                    positionMillis = pos,
                    repeatMode = repeatMode,
                    shuffleEnabled = shuffle,
                )
            }
        }
    }

    private fun mapPlayerError(error: PlaybackException): String {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Audio fayl tapılmadı və ya silinib."
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "Audio fayla giriş icazəsi yoxdur."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Şəbəkə bağlantısı xətası. İnternet əlaqəsini yoxlayın."
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Server axını rədd etdi (HTTP xətası)."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                "Bu audio format və ya kodek cihaz tərəfindən dəstəklənmir."
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Audio fayl zədələnib və ya oxuna bilmir."
            else ->
                "Oxutma xətası baş verdi (kod: ${error.errorCodeName})."
        }
    }

    private inner class ControllerListener : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            controller?.let(::syncFromController)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            controller?.let(::syncFromController)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            controller?.let {
                _playbackState.value = _playbackState.value.copy(errorMessage = null)
                syncFromController(it)
                persistSnapshotNow(it)
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            controller?.let(::syncFromController)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            controller?.let(::syncFromController)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            controller?.let(::syncFromController)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Playback error: ${error.errorCodeName}", error)
            controller?.let {
                _playbackState.value = _playbackState.value.copy(
                    status = PlaybackStatus.ERROR,
                    errorMessage = mapPlayerError(error),
                )
            }
        }
    }

    private fun RepeatModeState.toPlayerRepeatMode(): Int {
        return when (this) {
            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    companion object {
        private const val TAG = "PlaybackRepository"
        private const val POSITION_TICK_MS = 250L
        private const val DEFAULT_SEEK_STEP_MS = 10_000L
        private const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
    }
}
