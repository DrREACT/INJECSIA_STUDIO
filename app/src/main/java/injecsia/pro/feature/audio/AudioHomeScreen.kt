package injecsia.pro.feature.audio

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.RecentActors
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LibraryViewMode
import injecsia.pro.core.model.ScanRoot
import injecsia.pro.data.audio.LibraryPreferencesStore
import injecsia.pro.data.audio.MediaStoreAudioDataSource

@Composable
fun AudioHomeScreen(
    viewModel: AudioViewModel,
    onOpenCategory: (AudioCategoryTab) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onBatchEditTags: (List<String>) -> Unit = {},
    onOpenFileManager: (String?) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
    onOpenTagAuditHistory: () -> Unit = {},
    onOpenDspStudio: () -> Unit = {},
    onOpenAudiophileOutput: () -> Unit = {},
    onOpenPathInspector: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenCueManager: () -> Unit = {},
    onOpenAudiobooks: () -> Unit = {},
    onOpenPodcasts: () -> Unit = {},
    onOpenRadio: () -> Unit = {},
    onOpenVisualizer: () -> Unit = {},
) {
    val tracks by viewModel.sortedFilteredAllSongs.collectAsStateWithLifecycle()
    val totalTracks by viewModel.totalTrackCount.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val albumArtists by viewModel.albumArtists.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayedTracks.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val leastPlayed by viewModel.leastPlayedTracks.collectAsStateWithLifecycle()
    val neverPlayed by viewModel.neverPlayedTracks.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAddedTracks.collectAsStateWithLifecycle()
    val history by viewModel.playbackHistory.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val categorySorts by viewModel.categorySorts.collectAsStateWithLifecycle()
    val allSongsFilter by viewModel.allSongsFilter.collectAsStateWithLifecycle()

    val scanRoots by viewModel.scanRoots.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val uiNotice by viewModel.uiNotice.collectAsStateWithLifecycle()

    var showSortFilterDialog by remember { mutableStateOf(false) }
    var inspectTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistTargetTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissionState()
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onPermissionResult(granted) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) viewModel.addSafFolder(uri) }

    val requestNotificationIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_home_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            if (multiSelectMode) {
                val chosen = tracks.filter { it.contentUri in selectedUris }
                MultiSelectActionBar(
                    selectedCount = chosen.size,
                    onSelectAll = { selectedUris = tracks.mapTo(LinkedHashSet()) { it.contentUri } },
                    onPlaySelected = {
                        requestNotificationIfNeeded()
                        viewModel.playTracks(chosen, 0)
                        multiSelectMode = false
                        selectedUris = emptySet()
                    },
                    onQueueSelected = {
                        viewModel.addTracksToQueue(chosen)
                        multiSelectMode = false
                        selectedUris = emptySet()
                    },
                    onFavoriteSelected = {
                        viewModel.addFavorites(chosen)
                        multiSelectMode = false
                        selectedUris = emptySet()
                    },
                    onAddToPlaylistSelected = { playlistTargetTracks = chosen },
                    onBatchEditTagsSelected = {
                        onBatchEditTags(chosen.map { it.contentUri })
                        multiSelectMode = false
                        selectedUris = emptySet()
                    },
                    onCancel = {
                        multiSelectMode = false
                        selectedUris = emptySet()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    InjecsiaSectionHeader(
                        title = stringResource(R.string.audio_library_title),
                        subtitle = stringResource(R.string.audio_library_subtitle),
                    )
                }

                uiNotice?.let { notice ->
                    item {
                        NoticeBanner(message = notice, onDismiss = viewModel::dismissUiNotice)
                    }
                }

                playbackState.errorMessage?.let { msg ->
                    item {
                        PlaybackErrorBanner(
                            message = msg,
                            onDismiss = viewModel::dismissPlaybackError,
                        )
                    }
                }

                if (!hasAudioPermission) {
                    item {
                        AudioPermissionRationaleCard(
                            onGrantClick = {
                                audioPermissionLauncher.launch(
                                    MediaStoreAudioDataSource.requiredAudioPermission(),
                                )
                            },
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { safTreeLauncher.launch(null) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_add_folder_button"),
                        ) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_add_folder), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { viewModel.rescanLibrary() },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_rescan_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_rescan), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onOpenPlaylists,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_playlists_button"),
                        ) {
                            Icon(Icons.Outlined.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = "${stringResource(R.string.audio_playlists_title)} (${playlists.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenSearch,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_advanced_search_button"),
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_advanced_search_short), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenQueue,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_queue_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_queue))
                        }
                        FilledTonalButton(
                            onClick = onOpenNowPlaying,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_now_playing_button"),
                        ) {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_now_playing))
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onOpenFileManager(null) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_file_manager_button"),
                        ) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_file_manager), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenTagAuditHistory,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_tag_audit_button"),
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_tag_audit), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    FilledTonalButton(
                        onClick = onOpenDspStudio,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("audio_open_dsp_studio_button"),
                    ) {
                        Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.audio_open_dsp_studio))
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenAudiophileOutput,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_audiophile_button"),
                        ) {
                            Icon(Icons.Outlined.Usb, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_audiophile_output), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenPathInspector,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("audio_open_path_inspector_button"),
                        ) {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.audio_open_path_inspector), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.audio_advanced_modules_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenAudiobooks,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_audiobooks_btn"),
                            ) {
                                Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Audiokitab", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenPodcasts,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_podcasts_btn"),
                            ) {
                                Icon(Icons.Filled.Podcasts, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Podkastlar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenRadio,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_radio_btn"),
                            ) {
                                Icon(Icons.Filled.Radio, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("İnternet Radio", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenVisualizer,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_visualizer_btn"),
                            ) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Visualizer", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenLyrics,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_lyrics_btn"),
                            ) {
                                Icon(Icons.Filled.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Lyrics / Karaoke", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenCueManager,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audio_open_cue_btn"),
                            ) {
                                Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("CUE Sheet", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                if (scanStatus.isScanning || totalTracks.isNotEmpty() || scanStatus.revokedRoots.isNotEmpty()) {
                    item {
                        ScanSummaryCard(
                            isScanning = scanStatus.isScanning,
                            scannedCount = scanStatus.scannedCount,
                            foundCount = totalTracks.size,
                            errorCount = scanStatus.errorCount,
                            revokedRoots = scanStatus.revokedRoots,
                        )
                    }
                }

                if (scanRoots.isNotEmpty()) {
                    item {
                        SafRootsCard(roots = scanRoots, onRemoveRoot = viewModel::removeSafFolder)
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audio_search_input"),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.audio_search_placeholder)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.audio_search_clear_cd))
                                }
                            }
                        },
                    )
                }

                item {
                    AudioCategoryGrid(
                        counts = mapOf(
                            AudioCategoryTab.ALL_SONGS to totalTracks.size,
                            AudioCategoryTab.FOLDERS to folders.size,
                            AudioCategoryTab.ARTISTS to artists.size,
                            AudioCategoryTab.ALBUMS to albums.size,
                            AudioCategoryTab.ALBUM_ARTISTS to albumArtists.size,
                            AudioCategoryTab.GENRES to genres.size,
                            AudioCategoryTab.FAVORITES to favoriteTracks.size,
                            AudioCategoryTab.RECENTLY_PLAYED to recentlyPlayed.size,
                            AudioCategoryTab.MOST_PLAYED to mostPlayed.size,
                            AudioCategoryTab.LEAST_PLAYED to leastPlayed.size,
                            AudioCategoryTab.NEVER_PLAYED to neverPlayed.size,
                            AudioCategoryTab.RECENTLY_ADDED to recentlyAdded.size,
                            AudioCategoryTab.PLAYBACK_HISTORY to history.size,
                        ),
                        onOpenCategory = onOpenCategory,
                    )
                }

                if (tracks.isEmpty() && !scanStatus.isScanning) {
                    item {
                        EmptyAudioLibraryCard(
                            isSearchFiltered = searchQuery.isNotBlank() || allSongsFilter.isActive,
                        )
                    }
                } else if (tracks.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${stringResource(R.string.audio_cat_all_songs)} (${tracks.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { showSortFilterDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = stringResource(R.string.audio_sort_filter_cd),
                                        tint = if (allSongsFilter.isActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::toggleViewMode,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = if (viewMode == LibraryViewMode.LIST) {
                                            Icons.Filled.GridView
                                        } else {
                                            Icons.Filled.ViewList
                                        },
                                        contentDescription = stringResource(R.string.audio_toggle_view_mode_cd),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        multiSelectMode = !multiSelectMode
                                        if (!multiSelectMode) selectedUris = emptySet()
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckBox,
                                        contentDescription = stringResource(R.string.audio_multiselect_cd),
                                        tint = if (multiSelectMode) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        requestNotificationIfNeeded()
                                        viewModel.playTracks(tracks, 0)
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("audio_play_all_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(stringResource(R.string.audio_action_play_all))
                                }
                            }
                        }
                    }

                    if (viewMode == LibraryViewMode.LIST) {
                        itemsIndexed(items = tracks, key = { _, item -> item.id }) { index, track ->
                            AudioTrackListItem(
                                track = track,
                                isCurrentTrack = playbackState.currentTrack?.contentUri == track.contentUri,
                                isFavorite = track.contentUri in favoriteUris,
                                rating = ratingsByUri[track.contentUri] ?: 0,
                                multiSelectMode = multiSelectMode,
                                isSelected = track.contentUri in selectedUris,
                                onToggleSelect = {
                                    selectedUris = if (track.contentUri in selectedUris) {
                                        selectedUris - track.contentUri
                                    } else {
                                        selectedUris + track.contentUri
                                    }
                                },
                                onLongPress = {
                                    multiSelectMode = true
                                    selectedUris = selectedUris + track.contentUri
                                },
                                onPlayClick = {
                                    requestNotificationIfNeeded()
                                    viewModel.playTracks(tracks, index)
                                },
                                onPlayNextClick = { viewModel.playTrackNext(track) },
                                onAddToQueueClick = { viewModel.addToQueue(track) },
                                onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                                onAddToPlaylistClick = { playlistTargetTracks = listOf(track) },
                                onTrackInfoClick = { inspectTrack = track },
                                onEditTagsClick = { onEditTags(track.contentUri) },
                                onFileActionsClick = { onOpenFileManager(track.contentUri) },
                            )
                        }
                    } else {
                        val rows = tracks.chunked(2)
                        itemsIndexed(items = rows, key = { idx, pair -> "${idx}_${pair.first().id}" }) { rowIndex, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pair.forEachIndexed { colIndex, track ->
                                    val absoluteIndex = rowIndex * 2 + colIndex
                                    AudioTrackGridCard(
                                        track = track,
                                        isCurrentTrack = playbackState.currentTrack?.contentUri == track.contentUri,
                                        isFavorite = track.contentUri in favoriteUris,
                                        multiSelectMode = multiSelectMode,
                                        isSelected = track.contentUri in selectedUris,
                                        onToggleSelect = {
                                            selectedUris = if (track.contentUri in selectedUris) {
                                                selectedUris - track.contentUri
                                            } else {
                                                selectedUris + track.contentUri
                                            }
                                        },
                                        onLongPress = {
                                            multiSelectMode = true
                                            selectedUris = selectedUris + track.contentUri
                                        },
                                        onPlayClick = {
                                            requestNotificationIfNeeded()
                                            viewModel.playTracks(tracks, absoluteIndex)
                                        },
                                        onPlayNextClick = { viewModel.playTrackNext(track) },
                                        onAddToQueueClick = { viewModel.addToQueue(track) },
                                        onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                                        onAddToPlaylistClick = { playlistTargetTracks = listOf(track) },
                                        onTrackInfoClick = { inspectTrack = track },
                                        onEditTagsClick = { onEditTags(track.contentUri) },
                                        onFileActionsClick = { onOpenFileManager(track.contentUri) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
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

    if (showSortFilterDialog) {
        val currentSort = categorySorts[AudioCategoryTab.ALL_SONGS]
            ?: LibraryPreferencesStore.defaultSortFor(AudioCategoryTab.ALL_SONGS)
        SortAndFilterDialog(
            currentSort = currentSort,
            currentFilter = allSongsFilter,
            availableFormats = totalTracks.map { it.fileFormat }.distinct().sorted(),
            onApply = { sortOpt, filterCrit ->
                viewModel.setCategorySort(AudioCategoryTab.ALL_SONGS, sortOpt)
                viewModel.updateAllSongsFilter(filterCrit)
                showSortFilterDialog = false
            },
            onDismiss = { showSortFilterDialog = false },
        )
    }

    inspectTrack?.let { track ->
        TrackInfoDialog(
            track = track,
            isFavorite = track.contentUri in favoriteUris,
            rating = ratingsByUri[track.contentUri] ?: 0,
            stats = statsByUri[track.contentUri],
            onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
            onSetRating = { r -> viewModel.setRating(track.contentUri, r) },
            onDismiss = { inspectTrack = null },
            onEditTags = { onEditTags(track.contentUri) },
            onOpenTechnicalInfo = { onOpenTechnicalInfo(track.contentUri) },
        )
    }

    playlistTargetTracks?.let { chosenTracks ->
        AddToPlaylistDialog(
            tracks = chosenTracks,
            playlists = playlists,
            onPickPlaylist = { pl ->
                viewModel.addTracksToExistingPlaylist(pl.id, pl.name, chosenTracks)
                playlistTargetTracks = null
                multiSelectMode = false
                selectedUris = emptySet()
            },
            onCreatePlaylist = { name, desc, allowDup ->
                viewModel.createPlaylistAndAdd(name, desc, chosenTracks, allowDup)
                playlistTargetTracks = null
                multiSelectMode = false
                selectedUris = emptySet()
            },
            onDismiss = { playlistTargetTracks = null },
        )
    }
}

@Composable
private fun NoticeBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.audio_error_dismiss))
            }
        }
    }
}

@Composable
private fun AudioPermissionRationaleCard(onGrantClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("audio_permission_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.audio_perm_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.audio_perm_rationale), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = onGrantClick,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_grant_permission_button"),
            ) {
                Text(stringResource(R.string.audio_perm_grant_button))
            }
        }
    }
}

@Composable
private fun ScanSummaryCard(
    isScanning: Boolean,
    scannedCount: Int,
    foundCount: Int,
    errorCount: Int,
    revokedRoots: List<String>,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (isScanning) {
                Text(stringResource(R.string.audio_scanning_progress, scannedCount), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(text = stringResource(R.string.audio_found_tracks_count, foundCount))
                    if (errorCount > 0) {
                        StatusPill(
                            text = stringResource(R.string.audio_scan_errors_count, errorCount),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
            if (revokedRoots.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.audio_revoked_roots_warning, revokedRoots.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SafRootsCard(roots: List<ScanRoot>, onRemoveRoot: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.audio_saf_roots_title), style = MaterialTheme.typography.labelLarge)
            roots.forEach { root ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(root.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!root.hasValidPermission) {
                            Text(stringResource(R.string.audio_saf_permission_lost), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    IconButton(onClick = { onRemoveRoot(root.treeUri) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.audio_remove_folder_cd))
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioCategoryGrid(
    counts: Map<AudioCategoryTab, Int>,
    onOpenCategory: (AudioCategoryTab) -> Unit,
) {
    val entries = listOf(
        AudioCategoryTab.ALL_SONGS to Icons.Outlined.LibraryMusic,
        AudioCategoryTab.FOLDERS to Icons.Outlined.Folder,
        AudioCategoryTab.ARTISTS to Icons.Outlined.Person,
        AudioCategoryTab.ALBUMS to Icons.Outlined.Album,
        AudioCategoryTab.ALBUM_ARTISTS to Icons.Outlined.RecentActors,
        AudioCategoryTab.GENRES to Icons.Outlined.Category,
        AudioCategoryTab.FAVORITES to Icons.Filled.Favorite,
        AudioCategoryTab.RECENTLY_PLAYED to Icons.Outlined.Schedule,
        AudioCategoryTab.MOST_PLAYED to Icons.Outlined.Whatshot,
        AudioCategoryTab.LEAST_PLAYED to Icons.Outlined.TrendingDown,
        AudioCategoryTab.NEVER_PLAYED to Icons.Outlined.HourglassEmpty,
        AudioCategoryTab.RECENTLY_ADDED to Icons.Outlined.NewReleases,
        AudioCategoryTab.PLAYBACK_HISTORY to Icons.Filled.History,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (tab, icon) ->
                    CategoryChipCard(
                        title = categoryTabTitle(tab),
                        count = counts[tab] ?: 0,
                        icon = icon,
                        onClick = { onOpenCategory(tab) },
                        testTag = "audio_cat_${tab.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun categoryTabTitle(tab: AudioCategoryTab): String {
    return when (tab) {
        AudioCategoryTab.ALL_SONGS -> stringResource(R.string.audio_cat_all_songs)
        AudioCategoryTab.FOLDERS -> stringResource(R.string.audio_cat_folders)
        AudioCategoryTab.ARTISTS -> stringResource(R.string.audio_cat_artists)
        AudioCategoryTab.ALBUMS -> stringResource(R.string.audio_cat_albums)
        AudioCategoryTab.ALBUM_ARTISTS -> stringResource(R.string.audio_cat_album_artists)
        AudioCategoryTab.GENRES -> stringResource(R.string.audio_cat_genres)
        AudioCategoryTab.FAVORITES -> stringResource(R.string.audio_cat_favorites)
        AudioCategoryTab.RECENTLY_PLAYED -> stringResource(R.string.audio_cat_recently_played)
        AudioCategoryTab.MOST_PLAYED -> stringResource(R.string.audio_cat_most_played)
        AudioCategoryTab.LEAST_PLAYED -> stringResource(R.string.audio_cat_least_played)
        AudioCategoryTab.NEVER_PLAYED -> stringResource(R.string.audio_cat_never_played)
        AudioCategoryTab.RECENTLY_ADDED -> stringResource(R.string.audio_cat_recently_added)
        AudioCategoryTab.PLAYBACK_HISTORY -> stringResource(R.string.audio_cat_history)
    }
}

@Composable
private fun CategoryChipCard(
    title: String,
    count: Int,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun EmptyAudioLibraryCard(isSearchFiltered: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("audio_empty_state_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.LibraryMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Text(stringResource(R.string.audio_empty_library_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (isSearchFiltered) stringResource(R.string.audio_empty_search_desc) else stringResource(R.string.audio_empty_library_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
