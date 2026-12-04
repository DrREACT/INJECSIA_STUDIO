package injecsia.pro.media.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import injecsia.pro.MainActivity
import injecsia.pro.R
import injecsia.pro.advanced.audiobook.AudiobookRepository
import injecsia.pro.advanced.podcast.PodcastRepository
import injecsia.pro.advanced.radio.RadioRepository
import injecsia.pro.advanced.timer.SleepTimerManager
import injecsia.pro.audiophile.AudioOutputManager
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.RepeatModeState
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.AudioScanner
import injecsia.pro.data.audio.PlaybackPersistenceStore
import injecsia.pro.data.audio.PlaybackStatsTracker
import injecsia.pro.dsp.DspEngine
import injecsia.pro.dsp.DspProfileManager
import injecsia.pro.media.artwork.AudioArtworkLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var persistenceStore: PlaybackPersistenceStore
    private lateinit var audioScanner: AudioScanner
    private lateinit var statsTracker: PlaybackStatsTracker
    private lateinit var dspEngine: DspEngine
    private lateinit var dspProfileManager: DspProfileManager
    private lateinit var audioOutputManager: AudioOutputManager
    private lateinit var sleepTimerManager: SleepTimerManager
    private lateinit var audiobookRepository: AudiobookRepository
    private lateinit var podcastRepository: PodcastRepository
    private lateinit var radioRepository: RadioRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionPersistJob: Job? = null
    private var artworkEnrichJob: Job? = null
    private var radioReconnectJob: Job? = null
    private var radioReconnectAttempts: Int = 0
    @Volatile
    private var radioAutoReconnectEnabled: Boolean = true
    private var radioPrefsObserveJob: Job? = null
    private var dspOffloadObserveJob: Job? = null
    private var audiophileObserveJob: Job? = null
    private var preferredDeviceObserveJob: Job? = null
    private var sinkReconfigObserveJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val deps = AudioModuleProvider.get(applicationContext)
        persistenceStore = deps.persistenceStore
        audioScanner = deps.audioScanner
        statsTracker = deps.playbackStatsTracker
        dspEngine = deps.dspEngine
        dspProfileManager = deps.dspProfileManager
        audioOutputManager = deps.audioOutputManager
        sleepTimerManager = deps.sleepTimerManager
        audiobookRepository = deps.audiobookRepository
        podcastRepository = deps.podcastRepository
        radioRepository = deps.radioRepository

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(deps.media3AudioProcessor))
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        applyAudioOffloadPolicy(
            player,
            dspActive = dspProfileManager.configuration.value.let { it.dspEnabled && !it.bypassActive } ||
                audioOutputManager.requiresPcmProcessorPipeline.value,
        )

        dspOffloadObserveJob = serviceScope.launch {
            combine(
                dspProfileManager.configuration.map { it.dspEnabled && !it.bypassActive },
                audioOutputManager.requiresPcmProcessorPipeline,
            ) { dspActive, audiophileNeedsPcm -> dspActive || audiophileNeedsPcm }
                .distinctUntilChanged()
                .collect { disableOffload ->
                    applyAudioOffloadPolicy(player, disableOffload)
                }
        }

        audiophileObserveJob = serviceScope.launch {
            audioOutputManager.configuration
                .map { it.bitPerfectRequested }
                .distinctUntilChanged()
                .collect { bitPerfectReq ->
                    if (bitPerfectReq && kotlin.math.abs(player.volume - 1.0f) > 0.001f) {
                        player.volume = 1.0f
                    }
                    audioOutputManager.reportPlayerVolume(player.volume)
                }
        }

        preferredDeviceObserveJob = serviceScope.launch {
            audioOutputManager.preferredAudioDeviceRoute.collect { rawDevice: AudioDeviceInfo? ->
                runCatching { player.setPreferredAudioDevice(rawDevice) }
            }
        }

        sinkReconfigObserveJob = serviceScope.launch {
            audioOutputManager.sinkConfigVersion
                .drop(1)
                .collect {
                    if (player.mediaItemCount > 0 &&
                        (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
                    ) {
                        val idx = player.currentMediaItemIndex.coerceAtLeast(0)
                        val pos = player.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = player.playWhenReady
                        player.stop()
                        player.prepare()
                        player.seekTo(idx, pos)
                        player.playWhenReady = wasPlaying
                    }
                }
        }

        sleepTimerManager.attachPlaybackCallbacks(
            applyFadeVolume = { factor ->
                if (!audioOutputManager.configuration.value.bitPerfectRequested) {
                    player.volume = factor.coerceIn(0f, 1f)
                }
            },
            expireStopPlayback = {
                player.pause()
                saveSpecializedResumeProgress(player)
            },
        )

        radioPrefsObserveJob = serviceScope.launch {
            radioRepository.autoReconnectEnabled.collect { enabled ->
                radioAutoReconnectEnabled = enabled
            }
        }

        player.addListener(ServicePlayerListener(player))
        player.addAnalyticsListener(ServiceAnalyticsListener(player))

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_notification_audio)
            }
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionPendingIntent)
            .setCallback(AudioSessionCallback())
            .build()
    }

    private fun applyAudioOffloadPolicy(player: ExoPlayer, dspActive: Boolean) {
        val mode = if (dspActive) {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        } else {
            AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        }
        val prefs = AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(mode)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(prefs)
            .build()
        dspEngine.setOffloadDisabledStatus(dspActive)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null) {
            persistCurrentStateBlocking(player)
            if (!player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
                stopSelf()
            }
        } else {
            stopSelf()
        }
    }

    override fun onDestroy() {
        dspOffloadObserveJob?.cancel()
        audiophileObserveJob?.cancel()
        preferredDeviceObserveJob?.cancel()
        sinkReconfigObserveJob?.cancel()
        positionPersistJob?.cancel()
        artworkEnrichJob?.cancel()
        radioReconnectJob?.cancel()
        radioPrefsObserveJob?.cancel()
        if (::statsTracker.isInitialized) {
            statsTracker.onServiceStopping()
        }
        mediaSession?.let { session ->
            persistCurrentStateBlocking(session.player)
            session.player.release()
            session.release()
        }
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun persistCurrentStateBlocking(player: Player) {
        val count = player.mediaItemCount
        val tracks = (0 until count).map { index ->
            MediaItemMapper.fromMediaItem(player.getMediaItemAt(index))
        }
        val currentIndex = if (count > 0) player.currentMediaItemIndex else -1
        val position = player.currentPosition.coerceAtLeast(0L)
        val repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }
        val shuffle = player.shuffleModeEnabled

        runBlocking(Dispatchers.IO) {
            runCatching {
                persistenceStore.savePlaybackSnapshot(
                    queue = tracks,
                    currentIndex = currentIndex,
                    positionMillis = position,
                    repeatMode = repeatMode,
                    shuffleEnabled = shuffle,
                )
            }
        }
    }

    private fun schedulePeriodicPositionSave(player: Player) {
        positionPersistJob?.cancel()
        if (!player.isPlaying) return
        positionPersistJob = serviceScope.launch {
            while (isActive && player.isPlaying) {
                delay(5_000L)
                val index = if (player.mediaItemCount > 0) player.currentMediaItemIndex else -1
                val pos = player.currentPosition.coerceAtLeast(0L)
                launch(Dispatchers.IO) {
                    runCatching { persistenceStore.savePositionOnly(index, pos) }
                }
                saveSpecializedResumeProgress(player)
            }
        }
    }

    private fun saveSpecializedResumeProgress(player: Player) {
        val item = player.currentMediaItem ?: return
        val track = MediaItemMapper.fromMediaItem(item)
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0L } ?: track.durationMillis
        val entityId = track.sourceEntityId ?: return
        when (track.mediaCategory) {
            MediaItemCategory.AUDIOBOOK -> {
                val chapterIdx = track.chapterIndex ?: 0
                serviceScope.launch(Dispatchers.IO) {
                    runCatching {
                        audiobookRepository.updateProgress(
                            audiobookId = entityId,
                            chapterIndex = chapterIdx,
                            positionMs = pos,
                        )
                    }
                }
            }
            MediaItemCategory.PODCAST -> {
                serviceScope.launch(Dispatchers.IO) {
                    runCatching {
                        podcastRepository.updateEpisodeProgress(
                            episodeId = entityId,
                            positionMs = pos,
                            durationMs = dur,
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    private fun enrichCurrentItemArtwork(player: Player) {
        val index = player.currentMediaItemIndex
        if (index !in 0 until player.mediaItemCount) return
        val currentItem = player.getMediaItemAt(index)
        if (currentItem.mediaMetadata.artworkData != null) return

        val track = MediaItemMapper.fromMediaItem(currentItem)
        artworkEnrichJob?.cancel()
        artworkEnrichJob = serviceScope.launch {
            val bytes = AudioArtworkLoader.extractNotificationArtworkBytes(applicationContext, track)
                ?: return@launch
            if (player.currentMediaItemIndex != index) return@launch
            val existing = player.getMediaItemAt(index)
            if (existing.mediaId != currentItem.mediaId) return@launch
            val updatedItem = MediaItemMapper.toMediaItem(track, bytes)
            player.replaceMediaItem(index, updatedItem)
        }
    }

    private inner class ServicePlayerListener(private val player: Player) : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            statsTracker.onIsPlayingChanged(isPlaying)
            schedulePeriodicPositionSave(player)
            val currentTrack = player.currentMediaItem?.let(MediaItemMapper::fromMediaItem)
            if (currentTrack?.mediaCategory == MediaItemCategory.RADIO) {
                radioRepository.reportStreamState(
                    isPlaying = isPlaying,
                    isBuffering = player.playbackState == Player.STATE_BUFFERING,
                )
                if (isPlaying) {
                    radioReconnectAttempts = 0
                    radioReconnectJob?.cancel()
                }
            }
            if (!isPlaying) {
                val index = if (player.mediaItemCount > 0) player.currentMediaItemIndex else -1
                val pos = player.currentPosition.coerceAtLeast(0L)
                serviceScope.launch(Dispatchers.IO) {
                    runCatching { persistenceStore.savePositionOnly(index, pos) }
                }
                saveSpecializedResumeProgress(player)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            enrichCurrentItemArtwork(player)
            val nextTrack = mediaItem?.let(MediaItemMapper::fromMediaItem)
            audioOutputManager.reportActiveTrack(nextTrack)
            radioReconnectAttempts = 0
            radioReconnectJob?.cancel()
            if (nextTrack?.mediaCategory != MediaItemCategory.RADIO) {
                radioRepository.clearLivePlayback()
            }
            val completedPrevious = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            if (completedPrevious) {
                statsTracker.onTrackEndedNaturally()
                sleepTimerManager.onMediaItemNaturalEndedOrTransitioned(true)
            }
            statsTracker.onTrackTransition(
                newTrack = nextTrack,
                isCurrentlyPlaying = player.isPlaying,
                forceNewSession = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
            )
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val currentTrack = player.currentMediaItem?.let(MediaItemMapper::fromMediaItem) ?: return
            if (currentTrack.mediaCategory == MediaItemCategory.RADIO) {
                val rawTitle = mediaMetadata.title?.toString()?.trim()
                val rawArtist = mediaMetadata.artist?.toString()?.trim()
                if (!rawTitle.isNullOrBlank() || !rawArtist.isNullOrBlank()) {
                    radioRepository.reportStreamMetadata(rawTitle, rawArtist)
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val selectedAudioFormat = tracks.groups
                .asSequence()
                .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
                .flatMap { group ->
                    (0 until group.length)
                        .asSequence()
                        .filter { group.isTrackSelected(it) }
                        .map { group.getTrackFormat(it) }
                }
                .firstOrNull()
            if (selectedAudioFormat != null) {
                audioOutputManager.reportTrackFormat(selectedAudioFormat)
            }
        }

        override fun onVolumeChanged(volume: Float) {
            if (audioOutputManager.configuration.value.bitPerfectRequested && kotlin.math.abs(volume - 1.0f) > 0.001f) {
                player.volume = 1.0f
                audioOutputManager.reportPlayerVolume(1.0f)
            } else {
                audioOutputManager.reportPlayerVolume(volume)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val currentTrack = player.currentMediaItem?.let(MediaItemMapper::fromMediaItem)
            if (currentTrack?.mediaCategory == MediaItemCategory.RADIO) {
                radioRepository.reportStreamState(
                    isPlaying = player.isPlaying,
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                )
            }
            when (playbackState) {
                Player.STATE_READY -> enrichCurrentItemArtwork(player)
                Player.STATE_ENDED -> {
                    statsTracker.onTrackEndedNaturally()
                    sleepTimerManager.onMediaItemNaturalEndedOrTransitioned(true)
                    saveSpecializedResumeProgress(player)
                }
                Player.STATE_IDLE -> if (player.mediaItemCount == 0) {
                    statsTracker.onTrackTransition(null, false)
                    audioOutputManager.reportActiveTrack(null)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            statsTracker.onPlaybackError()
            Log.e(TAG, "ExoPlayer error code=${error.errorCode}", error)
            val currentTrack = player.currentMediaItem?.let(MediaItemMapper::fromMediaItem)
            if (currentTrack?.mediaCategory == MediaItemCategory.RADIO) {
                val isNetworkErr = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                val online = radioRepository.liveStatus.value.isNetworkOnline
                if (radioAutoReconnectEnabled && isNetworkErr && online && radioReconnectAttempts < 3) {
                    radioReconnectAttempts++
                    val attempt = radioReconnectAttempts
                    radioRepository.reportReconnecting(
                        attempt = attempt,
                        reason = "Axın kəsildi — avtomatik yenidən qoşulur ($attempt/3)…",
                    )
                    radioReconnectJob?.cancel()
                    radioReconnectJob = serviceScope.launch {
                        delay(attempt * 2_000L)
                        if (player.mediaItemCount > 0) {
                            player.prepare()
                            player.play()
                        }
                    }
                } else {
                    radioRepository.reportStreamState(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = if (!online) {
                            "İnternet bağlantısı yoxdur. Canlı radio offline işləmir."
                        } else {
                            "Radio axını xətası (${error.errorCodeName})."
                        },
                    )
                }
            }
        }
    }

    private inner class ServiceAnalyticsListener(private val player: Player) : AnalyticsListener {
        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            audioOutputManager.reportDecoderName(decoderName)
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            audioOutputManager.reportDecoderInputFormat(format)
        }

        override fun onMetadata(eventTime: AnalyticsListener.EventTime, metadata: Metadata) {
            val currentTrack = player.currentMediaItem?.let(MediaItemMapper::fromMediaItem) ?: return
            if (currentTrack.mediaCategory != MediaItemCategory.RADIO) return
            for (i in 0 until metadata.length()) {
                val entry = metadata[i]
                if (entry is IcyInfo && !entry.title.isNullOrBlank()) {
                    val raw = entry.title!!.trim()
                    val parts = raw.split(" - ", limit = 2)
                    if (parts.size == 2) {
                        radioRepository.reportStreamMetadata(parts[1].trim(), parts[0].trim())
                    } else {
                        radioRepository.reportStreamMetadata(raw, null)
                    }
                }
            }
        }
    }

    private inner class AudioSessionCallback : MediaSession.Callback {
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaItemsWithStartPosition>()
            serviceScope.launch(Dispatchers.IO) {
                try {
                    val persisted = persistenceStore.loadPlaybackSnapshot()
                    val validTracks = persisted.queue.filter { audioScanner.isUriAccessible(it.contentUri) }
                    if (validTracks.isEmpty()) {
                        future.setException(IllegalStateException("No resumable tracks available"))
                        return@launch
                    }

                    val targetTrack = persisted.queue.getOrNull(persisted.currentIndex)
                    val restoredIndex = targetTrack?.let { t ->
                        validTracks.indexOfFirst { it.contentUri == t.contentUri }.takeIf { it >= 0 }
                    } ?: 0

                    val mediaItems = validTracks.mapIndexed { idx, track ->
                        val bytes = if (idx == restoredIndex) {
                            AudioArtworkLoader.extractNotificationArtworkBytes(applicationContext, track)
                        } else {
                            null
                        }
                        MediaItemMapper.toMediaItem(track, bytes)
                    }

                    serviceScope.launch(Dispatchers.Main.immediate) {
                        val player = mediaSession.player
                        player.repeatMode = when (persisted.repeatMode) {
                            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
                            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
                            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
                        }
                        player.shuffleModeEnabled = persisted.shuffleEnabled
                        future.set(
                            MediaItemsWithStartPosition(
                                mediaItems,
                                restoredIndex,
                                persisted.positionMillis,
                            ),
                        )
                    }
                } catch (t: Throwable) {
                    future.setException(t)
                }
            }
            return future
        }
    }

    companion object {
        private const val TAG = "AudioPlaybackService"
    }
}
