package injecsia.pro.feature.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.PlaybackEndStatus
import injecsia.pro.core.ui.formatDurationMmSs
import java.text.DateFormat
import java.util.Date

@Composable
fun PlaybackHistoryScreen(
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val history by viewModel.playbackHistory.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val retentionDays by viewModel.historyRetentionDays.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var showResetConfirm by remember { mutableStateOf(false) }
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    val totalPlays = remember(statsByUri) { statsByUri.values.sumOf { it.playCount } }
    val totalListeningMs = remember(statsByUri) { statsByUri.values.sumOf { it.totalListeningTimeMillis } }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_history_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    InjecsiaSectionHeader(
                        title = stringResource(R.string.audio_cat_history),
                        subtitle = stringResource(R.string.audio_history_subtitle, history.size),
                        onBackClick = onBack,
                        backTestTag = "audio_history_back",
                    )
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(stringResource(R.string.audio_stats_summary_title), style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(text = stringResource(R.string.audio_stats_total_plays, totalPlays))
                                StatusPill(
                                    text = stringResource(
                                        R.string.audio_stats_total_time,
                                        formatDurationMmSs(totalListeningMs),
                                    ),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Text(
                                text = stringResource(R.string.audio_history_retention_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(30, 90, 180, 365).forEach { days ->
                                    FilterChip(
                                        selected = retentionDays == days,
                                        onClick = { viewModel.setHistoryRetentionDays(days) },
                                        label = { Text("$days g") },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::clearPlaybackHistory,
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                ) {
                                    Text(stringResource(R.string.audio_history_clear_btn))
                                }
                                OutlinedButton(
                                    onClick = { showResetConfirm = true },
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                ) {
                                    Text(stringResource(R.string.audio_stats_reset_btn))
                                }
                            }
                        }
                    }
                }

                if (history.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.audio_history_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    items(history, key = { it.id }) { item ->
                        val statusText = when (item.endStatus) {
                            PlaybackEndStatus.COMPLETED -> "Tamamlandı"
                            PlaybackEndStatus.SKIPPED -> "Keçildi"
                            PlaybackEndStatus.STOPPED -> "Dayandırıldı"
                            PlaybackEndStatus.ERROR -> "Xəta"
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${item.artist} • ${item.album}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${dateFormat.format(Date(item.startedAtMillis))} • ${formatDurationMmSs(item.listenedDurationMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(text = statusText)
                            }
                        }
                    }
                }
            }

            if (playbackState.hasActiveTrack) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    onOpenNowPlaying = onOpenNowPlaying,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::seekToNext,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.audio_stats_reset_btn)) },
            text = { Text(stringResource(R.string.audio_stats_reset_confirm)) },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.audio_queue_cancel_select))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAllStatistics()
                        showResetConfirm = false
                    },
                ) {
                    Text(stringResource(R.string.audio_apply))
                }
            },
        )
    }
}
