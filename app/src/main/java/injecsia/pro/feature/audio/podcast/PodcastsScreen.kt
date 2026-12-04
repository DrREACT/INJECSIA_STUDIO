package injecsia.pro.feature.audio.podcast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.EpisodeDownloadStatus
import injecsia.pro.core.ui.formatDurationMmSs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PodcastsScreen(
    viewModel: PodcastViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
    val selectedPodcastId by viewModel.selectedPodcastId.collectAsStateWithLifecycle()
    val channelEpisodes by viewModel.selectedEpisodes.collectAsStateWithLifecycle()
    val downloadedEpisodes by viewModel.downloadedEpisodes.collectAsStateWithLifecycle()
    val recentEpisodes by viewModel.recentlyPlayedEpisodes.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    val selectedPodcast = podcasts.firstOrNull { it.id == selectedPodcastId } ?: podcasts.firstOrNull()
    var rssInput by remember { mutableStateOf("") }
    var filterTab by remember { mutableIntStateOf(0) } // 0 = Feed, 1 = Offline, 2 = History

    val visibleEpisodes = when (filterTab) {
        1 -> downloadedEpisodes
        2 -> recentEpisodes
        else -> channelEpisodes
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("podcasts_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Podcast Player",
                    subtitle = "RSS abunəlik, epizodlar, offline yükləmə və davam etmə",
                    onBackClick = onBack,
                    backTestTag = "podcasts_back",
                )
            }

            notice?.let { msg ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearNotice) { Text("Bağla") }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = rssInput,
                        onValueChange = { rssInput = it },
                        label = { Text("Podcast RSS XML Linki (https://...)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("podcast_rss_input"),
                    )
                    Button(
                        onClick = { viewModel.addOrRefreshFeed(rssInput) },
                        enabled = !isRefreshing && rssInput.isNotBlank(),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("podcast_add_rss_btn"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Əlavə et")
                    }
                }
                if (isRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterTab == 0,
                        onClick = { filterTab = 0 },
                        label = { Text("Kanallar (${podcasts.size})") },
                    )
                    FilterChip(
                        selected = filterTab == 1,
                        onClick = { filterTab = 1 },
                        label = { Text("Offline Yüklənənlər (${downloadedEpisodes.size})") },
                    )
                    FilterChip(
                        selected = filterTab == 2,
                        onClick = { filterTab = 2 },
                        label = { Text("Tarixçə (${recentEpisodes.size})") },
                    )
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        OutlinedButton(onClick = { viewModel.setPlaybackSpeed(spd) }) {
                            Text("${spd}x")
                        }
                    }
                    OutlinedButton(onClick = onOpenSleepTimer) {
                        Icon(Icons.Filled.Bedtime, contentDescription = "Yuxu Taymeri", modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (filterTab == 0 && podcasts.isNotEmpty()) {
                items(podcasts, key = { it.id }) { feed ->
                    val isSelected = feed.id == selectedPodcast?.id
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.selectPodcast(feed.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Podcasts, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(feed.title, style = MaterialTheme.typography.titleSmall)
                                Text(feed.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { viewModel.addOrRefreshFeed(feed.rssUrl) }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Yenilə")
                            }
                            IconButton(onClick = { viewModel.deletePodcast(feed.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Sil")
                            }
                        }
                    }
                }
            }

            if (visibleEpisodes.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (filterTab == 1) {
                                "Offline dinləmək üçün epizodları yükləyin."
                            } else {
                                "Podcast RSS linki əlavə edərək epizodları siyahılayın, yükləyin və ya birbaşa oxudun."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(visibleEpisodes, key = { it.id }) { ep ->
                    val parentFeed = podcasts.firstOrNull { it.id == ep.podcastId }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ep.title, style = MaterialTheme.typography.titleSmall)
                                    val sub = buildString {
                                        if (ep.pubDateText.isNotBlank()) append(ep.pubDateText.take(16))
                                        if (ep.durationMillis > 0L) {
                                            if (isNotEmpty()) append(" • ")
                                            append(formatDurationMmSs(ep.durationMillis))
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { viewModel.toggleBookmark(ep) }) {
                                    Icon(
                                        if (ep.isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                        contentDescription = "Əlfəcin",
                                    )
                                }
                            }
                            if (ep.description.isNotBlank()) {
                                Text(
                                    text = ep.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (ep.downloadStatus == EpisodeDownloadStatus.DOWNLOADING) {
                                LinearProgressIndicator(progress = { ep.downloadProgress }, modifier = Modifier.fillMaxWidth())
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.playEpisode(parentFeed, ep)
                                        onOpenNowPlaying()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(if (ep.lastPositionMs > 0L && !ep.isPlayed) "Davam" else "Oxut")
                                }
                                when (ep.downloadStatus) {
                                    EpisodeDownloadStatus.COMPLETED -> {
                                        StatusPill(text = "Offline")
                                        IconButton(onClick = { viewModel.deleteDownload(ep) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Yükləməni sil")
                                        }
                                    }
                                    EpisodeDownloadStatus.DOWNLOADING -> {
                                        OutlinedButton(onClick = { viewModel.cancelDownload(ep) }) {
                                            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Dayandır")
                                        }
                                    }
                                    else -> {
                                        OutlinedButton(onClick = { viewModel.startDownload(ep) }) {
                                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Yüklə")
                                        }
                                    }
                                }
                                if (ep.downloadStatus == EpisodeDownloadStatus.COMPLETED) {
                                    Icon(Icons.Filled.OfflinePin, contentDescription = "Offline hazırdır", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
