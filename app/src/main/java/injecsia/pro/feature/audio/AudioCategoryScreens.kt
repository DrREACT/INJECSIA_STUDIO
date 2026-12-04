package injecsia.pro.feature.audio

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioGroupItem
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.LibraryViewMode
import injecsia.pro.data.audio.AudioSortFilterEngine
import injecsia.pro.data.audio.LibraryPreferencesStore
import kotlinx.coroutines.launch

@Composable
fun AudioAllSongsScreen(
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onBatchEditTags: (List<String>) -> Unit = {},
    onOpenFileManager: (String?) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
) {
    AudioTrackCollectionScreen(
        category = AudioCategoryTab.ALL_SONGS,
        viewModel = viewModel,
        onBack = onBack,
        onOpenNowPlaying = onOpenNowPlaying,
        modifier = modifier,
        onEditTags = onEditTags,
        onBatchEditTags = onBatchEditTags,
        onOpenFileManager = onOpenFileManager,
        onOpenTechnicalInfo = onOpenTechnicalInfo,
    )
}

@Composable
fun AudioTrackCollectionScreen(
    category: AudioCategoryTab,
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onBatchEditTags: (List<String>) -> Unit = {},
    onOpenFileManager: (String?) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
) {
    val rawTracks by when (category) {
        AudioCategoryTab.ALL_SONGS -> viewModel.allTracks
        AudioCategoryTab.FAVORITES -> viewModel.favoriteTracks
        AudioCategoryTab.RECENTLY_PLAYED -> viewModel.recentlyPlayedTracks
        AudioCategoryTab.MOST_PLAYED -> viewModel.mostPlayedTracks
        AudioCategoryTab.LEAST_PLAYED -> viewModel.leastPlayedTracks
        AudioCategoryTab.NEVER_PLAYED -> viewModel.neverPlayedTracks
        AudioCategoryTab.RECENTLY_ADDED -> viewModel.recentlyAddedTracks
        else -> viewModel.allTracks
    }.collectAsStateWithLifecycle()

    val totalTracks by viewModel.totalTrackCount.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val categorySorts by viewModel.categorySorts.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var filterCriteria by remember(category) { mutableStateOf(AudioFilterCriteria()) }
    var showSortFilterDialog by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf(emptySet<String>()) }
    var inspectTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistTargetTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }

    val sortOption = categorySorts[category] ?: LibraryPreferencesStore.defaultSortFor(category)
    val tracks = remember(rawTracks, filterCriteria, sortOption, favoriteUris, statsByUri, ratingsByUri) {
        AudioSortFilterEngine.applyFilterAndSort(
            tracks = rawTracks,
            filter = filterCriteria,
            sort = sortOption,
            favorites = favoriteUris,
            statsMap = statsByUri,
            ratingsMap = ratingsByUri,
        )
    }
    val fastScrollSections = remember(tracks, sortOption.field) {
        AudioSortFilterEngine.buildFastScrollSections(tracks, sortOption.field)
    }

    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_collection_${category.name.lowercase()}_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                InjecsiaSectionHeader(
                    title = categoryTabTitle(category),
                    subtitle = stringResource(R.string.audio_found_tracks_count, tracks.size),
                    onBackClick = onBack,
                    backTestTag = "audio_collection_back",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (tracks.isNotEmpty()) {
                            FilledTonalButton(
                                onClick = { viewModel.playTracks(tracks, 0) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(stringResource(R.string.audio_action_play_all))
                            }
                        }
                        if (category == AudioCategoryTab.FAVORITES && tracks.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { playlistTargetTracks = tracks },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            OutlinedButton(
                                onClick = { viewModel.addTracksToQueue(tracks) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showSortFilterDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.audio_sort_filter_cd),
                                tint = if (filterCriteria.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = viewModel::toggleViewMode,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = if (viewMode == LibraryViewMode.LIST) Icons.Filled.GridView else Icons.Filled.ViewList,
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
                                tint = if (multiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (multiSelectMode) {
                val chosen = tracks.filter { it.contentUri in selectedUris }
                MultiSelectActionBar(
                    selectedCount = chosen.size,
                    onSelectAll = { selectedUris = tracks.mapTo(LinkedHashSet()) { it.contentUri } },
                    onPlaySelected = {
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
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (tracks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.audio_empty_category_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (viewMode == LibraryViewMode.LIST) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = if (fastScrollSections.isNotEmpty()) 36.dp else 16.dp,
                            top = 8.dp,
                            bottom = 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(tracks, key = { _, item -> item.id }) { index, track ->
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
                                onPlayClick = { viewModel.playTracks(tracks, index) },
                                onPlayNextClick = { viewModel.playTrackNext(track) },
                                onAddToQueueClick = { viewModel.addToQueue(track) },
                                onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                                onAddToPlaylistClick = { playlistTargetTracks = listOf(track) },
                                onTrackInfoClick = { inspectTrack = track },
                                onEditTagsClick = { onEditTags(track.contentUri) },
                                onFileActionsClick = { onOpenFileManager(track.contentUri) },
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = if (fastScrollSections.isNotEmpty()) 36.dp else 16.dp,
                            top = 8.dp,
                            bottom = 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        gridItemsIndexed(tracks, key = { _, item -> item.id }) { index, track ->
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
                                onPlayClick = { viewModel.playTracks(tracks, index) },
                                onPlayNextClick = { viewModel.playTrackNext(track) },
                                onAddToQueueClick = { viewModel.addToQueue(track) },
                                onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                                onAddToPlaylistClick = { playlistTargetTracks = listOf(track) },
                                onTrackInfoClick = { inspectTrack = track },
                                onEditTagsClick = { onEditTags(track.contentUri) },
                                onFileActionsClick = { onOpenFileManager(track.contentUri) },
                            )
                        }
                    }
                }

                if (fastScrollSections.isNotEmpty()) {
                    AlphabetFastScroller(
                        sections = fastScrollSections,
                        onJumpToIndex = { targetIndex ->
                            coroutineScope.launch {
                                if (viewMode == LibraryViewMode.LIST) {
                                    listState.scrollToItem(targetIndex)
                                } else {
                                    gridState.scrollToItem(targetIndex)
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                    )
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
        SortAndFilterDialog(
            currentSort = sortOption,
            currentFilter = filterCriteria,
            availableFormats = totalTracks.map { it.fileFormat }.distinct().sorted(),
            onApply = { newSort, newFilter ->
                viewModel.setCategorySort(category, newSort)
                filterCriteria = newFilter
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

    playlistTargetTracks?.let { chosen ->
        AddToPlaylistDialog(
            tracks = chosen,
            playlists = playlists,
            onPickPlaylist = { pl ->
                viewModel.addTracksToExistingPlaylist(pl.id, pl.name, chosen)
                playlistTargetTracks = null
                multiSelectMode = false
                selectedUris = emptySet()
            },
            onCreatePlaylist = { name, desc, allowDup ->
                viewModel.createPlaylistAndAdd(name, desc, chosen, allowDup)
                playlistTargetTracks = null
                multiSelectMode = false
                selectedUris = emptySet()
            },
            onDismiss = { playlistTargetTracks = null },
        )
    }
}

@Composable
fun AudioCategoryGroupsScreen(
    category: AudioCategoryTab,
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val groups by when (category) {
        AudioCategoryTab.FOLDERS -> viewModel.folders
        AudioCategoryTab.ARTISTS -> viewModel.artists
        AudioCategoryTab.ALBUMS -> viewModel.albums
        AudioCategoryTab.ALBUM_ARTISTS -> viewModel.albumArtists
        AudioCategoryTab.GENRES -> viewModel.genres
        else -> viewModel.folders
    }.collectAsStateWithLifecycle()

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_category_${category.name.lowercase()}_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InjecsiaSectionHeader(
                    title = categoryTabTitle(category),
                    subtitle = stringResource(R.string.audio_library_subtitle),
                    onBackClick = onBack,
                    backTestTag = "audio_category_back",
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = viewModel::toggleViewMode,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = if (viewMode == LibraryViewMode.LIST) Icons.Filled.GridView else Icons.Filled.ViewList,
                        contentDescription = stringResource(R.string.audio_toggle_view_mode_cd),
                    )
                }
            }

            if (viewMode == LibraryViewMode.LIST) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(groups, key = { it.key }) { group ->
                        AudioGroupRowCard(
                            group = group,
                            isArtistCategory = category == AudioCategoryTab.ARTISTS || category == AudioCategoryTab.ALBUM_ARTISTS,
                            onClick = { onOpenGroup(group.key) },
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(groups.size, key = { idx -> groups[idx].key }) { idx ->
                        val group = groups[idx]
                        AudioGroupGridCard(
                            group = group,
                            isArtistCategory = category == AudioCategoryTab.ARTISTS || category == AudioCategoryTab.ALBUM_ARTISTS,
                            onClick = { onOpenGroup(group.key) },
                        )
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
}

@Composable
fun AudioGroupTracksScreen(
    categoryKey: String,
    groupKey: String,
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onOpenFileManager: (String?) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
) {
    val groups by when (categoryKey) {
        "folders" -> viewModel.folders
        "artists" -> viewModel.artists
        "albums" -> viewModel.albums
        "album_artists" -> viewModel.albumArtists
        "genres" -> viewModel.genres
        else -> viewModel.folders
    }.collectAsStateWithLifecycle()

    val group = groups.firstOrNull { it.key == groupKey }
    val tracks = group?.tracks.orEmpty()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    var inspectTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistTargetTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_group_detail_screen"),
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
                        title = group?.title ?: stringResource(R.string.audio_cat_all_songs),
                        subtitle = group?.subtitle ?: "",
                        onBackClick = onBack,
                        backTestTag = "audio_group_detail_back",
                    )
                }

                if (tracks.isNotEmpty()) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = { viewModel.playTracks(tracks, 0) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.audio_action_play_all))
                            }
                            OutlinedButton(
                                onClick = { playlistTargetTracks = tracks },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.audio_playlists_short))
                            }
                        }
                    }
                }

                itemsIndexed(tracks, key = { _, item -> item.id }) { index, track ->
                    AudioTrackListItem(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.contentUri == track.contentUri,
                        isFavorite = track.contentUri in favoriteUris,
                        rating = ratingsByUri[track.contentUri] ?: 0,
                        onPlayClick = { viewModel.playTracks(tracks, index) },
                        onPlayNextClick = { viewModel.playTrackNext(track) },
                        onAddToQueueClick = { viewModel.addToQueue(track) },
                        onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                        onAddToPlaylistClick = { playlistTargetTracks = listOf(track) },
                        onTrackInfoClick = { inspectTrack = track },
                        onEditTagsClick = { onEditTags(track.contentUri) },
                        onFileActionsClick = { onOpenFileManager(track.contentUri) },
                    )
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

    playlistTargetTracks?.let { chosen ->
        AddToPlaylistDialog(
            tracks = chosen,
            playlists = playlists,
            onPickPlaylist = { pl ->
                viewModel.addTracksToExistingPlaylist(pl.id, pl.name, chosen)
                playlistTargetTracks = null
            },
            onCreatePlaylist = { name, desc, allowDup ->
                viewModel.createPlaylistAndAdd(name, desc, chosen, allowDup)
                playlistTargetTracks = null
            },
            onDismiss = { playlistTargetTracks = null },
        )
    }
}

@Composable
private fun AudioGroupRowCard(
    group: AudioGroupItem,
    isArtistCategory: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isArtistCategory && group.artworkTrack == null) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                AudioArtworkBox(track = group.artworkTrack, size = 48.dp)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(group.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(group.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AudioGroupGridCard(
    group: AudioGroupItem,
    isArtistCategory: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isArtistCategory && group.artworkTrack == null) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                    }
                }
            } else {
                AudioArtworkBox(track = group.artworkTrack, size = 72.dp, shape = MaterialTheme.shapes.medium, iconSize = 32.dp)
            }
            Text(group.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(group.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
