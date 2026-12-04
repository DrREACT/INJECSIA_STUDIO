package injecsia.pro.feature.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.PlaybackStatus
import injecsia.pro.core.model.RepeatModeState
import injecsia.pro.core.model.SleepTimerMode
import injecsia.pro.core.ui.formatDurationMmSs
import injecsia.pro.core.ui.formatPositionMmSs
import injecsia.pro.feature.audio.components.SleepTimerBottomSheet
import injecsia.pro.feature.audio.visualizer.VisualizerCanvas
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    viewModel: NowPlayingViewModel,
    onBack: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
    onOpenDspStudio: () -> Unit = {},
    onOpenAudiophileOutput: () -> Unit = {},
    onOpenPathInspector: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenKaraoke: () -> Unit = {},
    onOpenVisualizer: () -> Unit = {},
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isCurrentFavorite.collectAsStateWithLifecycle()
    val rating by viewModel.currentRating.collectAsStateWithLifecycle()
    val currentStats by viewModel.currentStats.collectAsStateWithLifecycle()
    val sleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val visualizerSettings by viewModel.visualizerSettings.collectAsStateWithLifecycle()
    val visualizerFrame by viewModel.visualizerFrame.collectAsStateWithLifecycle()
    val liveRadioStatus by viewModel.liveRadioStatus.collectAsStateWithLifecycle()

    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showInlineVisualizer by remember { mutableStateOf(false) }

    DisposableEffect(showInlineVisualizer) {
        if (showInlineVisualizer) {
            viewModel.setVisualizerEnabled(true)
            viewModel.registerVisualizerObserver()
        }
        onDispose {
            if (showInlineVisualizer) {
                viewModel.unregisterVisualizerObserver()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.ensureConnected()
    }

    val track = playbackState.currentTrack
    val totalDuration = playbackState.durationMillis.coerceAtLeast(0L)
    var isDragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }

    val displayedPosition = if (isDragging) {
        dragPosition
    } else {
        playbackState.positionMillis.coerceAtLeast(0L)
    }

    val statusText = when (playbackState.status) {
        PlaybackStatus.IDLE -> stringResource(R.string.audio_state_idle)
        PlaybackStatus.BUFFERING -> stringResource(R.string.audio_state_buffering)
        PlaybackStatus.READY -> stringResource(R.string.audio_state_ready)
        PlaybackStatus.PLAYING -> stringResource(R.string.audio_state_playing)
        PlaybackStatus.PAUSED -> stringResource(R.string.audio_state_paused)
        PlaybackStatus.ENDED -> stringResource(R.string.audio_state_ended)
        PlaybackStatus.ERROR -> stringResource(R.string.audio_state_error)
    }

    val repeatLabel = when (playbackState.repeatMode) {
        RepeatModeState.OFF -> stringResource(R.string.audio_repeat_off)
        RepeatModeState.ALL -> stringResource(R.string.audio_repeat_all)
        RepeatModeState.ONE -> stringResource(R.string.audio_repeat_one)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_now_playing_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            InjecsiaSectionHeader(
                title = stringResource(R.string.audio_now_playing_title),
                subtitle = statusText,
                onBackClick = onBack,
                backTestTag = "now_playing_back",
            )

            playbackState.errorMessage?.let { err ->
                PlaybackErrorBanner(
                    message = err,
                    onDismiss = viewModel::dismissError,
                )
            }

            if (track == null) {
                Spacer(modifier = Modifier.height(24.dp))
                AudioArtworkBox(
                    track = null,
                    size = 200.dp,
                    shape = MaterialTheme.shapes.large,
                    iconSize = 64.dp,
                )
                Text(
                    text = stringResource(R.string.audio_now_playing_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.audio_now_playing_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.audio_library_title))
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = !showInlineVisualizer,
                        onClick = { showInlineVisualizer = false },
                        label = { Text("Üz Qabığı") },
                        leadingIcon = { Icon(Icons.Outlined.Album, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("now_playing_mode_artwork"),
                    )
                    FilterChip(
                        selected = showInlineVisualizer,
                        onClick = { showInlineVisualizer = true },
                        label = { Text("Visualizer") },
                        leadingIcon = { Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("now_playing_mode_visualizer"),
                    )
                }

                if (showInlineVisualizer) {
                    Surface(
                        modifier = Modifier
                            .size(width = 300.dp, height = 248.dp)
                            .clip(MaterialTheme.shapes.extraLarge)
                            .testTag("now_playing_inline_visualizer"),
                        shape = MaterialTheme.shapes.extraLarge,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        VisualizerCanvas(
                            frame = visualizerFrame,
                            settings = visualizerSettings,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    AudioArtworkBox(
                        track = track,
                        size = 248.dp,
                        shape = MaterialTheme.shapes.extraLarge,
                        iconSize = 72.dp,
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("now_playing_title"),
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.album,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (track.mediaCategory == MediaItemCategory.RADIO) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("now_playing_radio_meta"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = when {
                                    !liveRadioStatus.isNetworkOnline -> "Şəbəkə bağlantısı yoxdur (Canlı radio offline işləmir)"
                                    liveRadioStatus.hasStreamMetadata -> {
                                        listOfNotNull(liveRadioStatus.streamArtist, liveRadioStatus.streamTitle)
                                            .joinToString(" — ")
                                    }
                                    liveRadioStatus.isReconnecting -> "Yenidən qoşulur (${liveRadioStatus.reconnectAttempt}/3)…"
                                    else -> "Canlı axın — hazırda track metadatası göndərilmir"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    val sliderMax = totalDuration.takeIf { it > 0L }?.toFloat() ?: 1f
                    val sliderValue = if (totalDuration > 0L) {
                        displayedPosition.coerceIn(0L, totalDuration).toFloat()
                    } else {
                        0f
                    }

                    Slider(
                        value = sliderValue,
                        onValueChange = { newVal ->
                            if (totalDuration > 0L) {
                                isDragging = true
                                dragPosition = newVal.toLong()
                            }
                        },
                        onValueChangeFinished = {
                            if (isDragging) {
                                viewModel.seekTo(dragPosition)
                                isDragging = false
                            }
                        },
                        valueRange = 0f..sliderMax,
                        enabled = totalDuration > 0L,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("now_playing_seekbar"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatPositionMmSs(displayedPosition),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("now_playing_position"),
                        )
                        Text(
                            text = formatDurationMmSs(totalDuration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("now_playing_duration"),
                        )
                    }
                }

                // Primary transport row: Shuffle, Previous, Play/Pause, Next, Repeat
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = viewModel::toggleShuffle,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_shuffle"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shuffle,
                            contentDescription = stringResource(R.string.audio_shuffle_cd),
                            tint = if (playbackState.shuffleEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }

                    IconButton(
                        onClick = viewModel::previous,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_previous"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = stringResource(R.string.audio_previous_cd),
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    FilledIconButton(
                        onClick = viewModel::togglePlayPause,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("now_playing_play_pause"),
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (playbackState.isPlaying) {
                                stringResource(R.string.audio_pause_cd)
                            } else {
                                stringResource(R.string.audio_play_cd)
                            },
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    IconButton(
                        onClick = viewModel::next,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_next"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.audio_next_cd),
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    IconButton(
                        onClick = viewModel::cycleRepeatMode,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_repeat"),
                    ) {
                        val repeatIcon = if (playbackState.repeatMode == RepeatModeState.ONE) {
                            Icons.Filled.RepeatOne
                        } else {
                            Icons.Filled.Repeat
                        }
                        Icon(
                            imageVector = repeatIcon,
                            contentDescription = stringResource(R.string.audio_repeat_cd),
                            tint = if (playbackState.repeatMode != RepeatModeState.OFF) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                // Secondary row: Seek Backward, Stop, Seek Forward, Queue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = viewModel::seekBackward,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_seek_back"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = stringResource(R.string.audio_seek_backward_cd),
                        )
                    }

                    IconButton(
                        onClick = viewModel::stop,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_stop"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = stringResource(R.string.audio_stop_cd),
                        )
                    }

                    IconButton(
                        onClick = viewModel::seekForward,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_seek_forward"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward10,
                            contentDescription = stringResource(R.string.audio_seek_forward_cd),
                        )
                    }

                    IconButton(
                        onClick = onOpenQueue,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_open_queue"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = stringResource(R.string.audio_open_queue),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = viewModel::toggleCurrentFavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_favorite"),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.audio_action_favorite_cd),
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RatingStarsBar(
                        rating = rating,
                        onSetRating = viewModel::setCurrentRating,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(text = statusText)
                    StatusPill(
                        text = repeatLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusPill(
                        text = stringResource(R.string.audio_play_count_pill, currentStats?.playCount ?: 0),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val speedOptions = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                    val nextSpeed = speedOptions.firstOrNull { it > playbackState.playbackSpeed + 0.05f }
                        ?: speedOptions.first()
                    FilterChip(
                        selected = abs(playbackState.playbackSpeed - 1.0f) > 0.05f,
                        onClick = { viewModel.setPlaybackSpeed(nextSpeed) },
                        label = { Text("Sürət: ${String.format("%.2fx", playbackState.playbackSpeed)}") },
                        leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("now_playing_speed_chip"),
                    )
                    val sleepLabel = if (sleepTimerState.isActive) {
                        when (sleepTimerState.mode) {
                            SleepTimerMode.DURATION_MINUTES -> "Yuxu: ${formatPositionMmSs(sleepTimerState.remainingMillis)}"
                            SleepTimerMode.END_OF_TRACK -> "Yuxu: Mahnı sonu"
                            SleepTimerMode.END_OF_CHAPTER -> "Yuxu: Fəsil sonu"
                        }
                    } else {
                        "Yuxu Taymeri"
                    }
                    FilterChip(
                        selected = sleepTimerState.isActive,
                        onClick = { showSleepTimerSheet = true },
                        label = { Text(sleepLabel) },
                        leadingIcon = { Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("now_playing_sleep_timer_chip"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenLyrics,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("now_playing_open_lyrics"),
                    ) {
                        Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Lyrics", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenKaraoke,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("now_playing_open_karaoke"),
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Karaoke", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenVisualizer,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("now_playing_open_visualizer"),
                    ) {
                        Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Visual", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onEditTags(track.contentUri) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("now_playing_edit_tags"),
                    ) {
                        Text(stringResource(R.string.audio_action_edit_tags))
                    }
                    OutlinedButton(
                        onClick = { onOpenTechnicalInfo(track.contentUri) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("now_playing_tech_info"),
                    ) {
                        Text(stringResource(R.string.audio_open_technical_info))
                    }
                }

                androidx.compose.material3.FilledTonalButton(
                    onClick = onOpenDspStudio,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_open_dsp"),
                ) {
                    Text(stringResource(R.string.audio_open_dsp_studio))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenAudiophileOutput,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_open_audiophile"),
                    ) {
                        Text(stringResource(R.string.audio_open_audiophile_output))
                    }
                    OutlinedButton(
                        onClick = onOpenPathInspector,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_open_path_inspector"),
                    ) {
                        Text(stringResource(R.string.audio_open_path_inspector))
                    }
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            timerState = sleepTimerState,
            onStartMinutes = viewModel::startSleepMinutes,
            onStartEndOfTrack = viewModel::startSleepEndOfTrack,
            onStartEndOfChapter = viewModel::startSleepEndOfChapter,
            onAddMinutes = viewModel::addSleepMinutes,
            onToggleFadeOut = viewModel::toggleSleepFade,
            onCancelTimer = viewModel::cancelSleepTimer,
            onDismiss = { showSleepTimerSheet = false },
        )
    }
}
