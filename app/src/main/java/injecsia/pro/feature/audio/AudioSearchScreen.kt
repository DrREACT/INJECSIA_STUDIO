package injecsia.pro.feature.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioSortField
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.SearchField
import injecsia.pro.core.model.SortDirection

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioSearchScreen(
    viewModel: AudioViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
    onEditTags: (String) -> Unit = {},
    onOpenFileManager: (String?) -> Unit = {},
    onOpenTechnicalInfo: (String) -> Unit = {},
) {
    val searchConfig by viewModel.searchConfig.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearchQueries.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val totalTracks by viewModel.totalTrackCount.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    var showFilterDialog by remember { mutableStateOf(false) }
    var showFieldsRow by remember { mutableStateOf(false) }
    var inspectTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistTargetTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_search_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    InjecsiaSectionHeader(
                        title = stringResource(R.string.audio_search_screen_title),
                        subtitle = stringResource(R.string.audio_search_screen_subtitle, results.tracks.size),
                        onBackClick = onBack,
                        backTestTag = "audio_search_back",
                    )
                }

                item {
                    OutlinedTextField(
                        value = searchConfig.query,
                        onValueChange = { viewModel.updateSearchQuery(it) },
                        modifier = Modifier.fillMaxWidth().testTag("advanced_search_input"),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.audio_search_advanced_placeholder)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchConfig.query.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.audio_search_clear_cd))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { viewModel.submitSearchQuery() },
                        ),
                    )
                }

                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = searchConfig.fuzzyEnabled,
                            onClick = {
                                viewModel.updateSearchConfig(
                                    searchConfig.copy(fuzzyEnabled = !searchConfig.fuzzyEnabled),
                                )
                            },
                            label = { Text(stringResource(R.string.audio_search_fuzzy_label)) },
                        )
                        FilterChip(
                            selected = showFieldsRow,
                            onClick = { showFieldsRow = !showFieldsRow },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.audio_search_fields_count,
                                        searchConfig.selectedFields.size,
                                    ),
                                )
                            },
                        )
                        FilterChip(
                            selected = searchConfig.filterCriteria.isActive,
                            onClick = { showFilterDialog = true },
                            leadingIcon = {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = {
                                val count = searchConfig.filterCriteria.activeFilterCount
                                Text(
                                    if (count > 0) {
                                        stringResource(R.string.audio_filters_active_count, count)
                                    } else {
                                        stringResource(R.string.audio_filters_label)
                                    },
                                )
                            },
                        )
                        if (results.tracks.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.submitSearchQuery()
                                    viewModel.playTracks(results.tracks, 0)
                                },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.audio_action_play_all))
                            }
                        }
                    }
                }

                if (showFieldsRow) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SearchField.entries.forEach { field ->
                                val selected = field in searchConfig.selectedFields
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        val next = if (selected && searchConfig.selectedFields.size > 1) {
                                            searchConfig.selectedFields - field
                                        } else {
                                            searchConfig.selectedFields + field
                                        }
                                        viewModel.updateSearchConfig(searchConfig.copy(selectedFields = next))
                                    },
                                    label = { Text(searchFieldLabel(field)) },
                                )
                            }
                        }
                    }
                }

                if (recentSearches.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.audio_search_history_title),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                TextButton(onClick = viewModel::clearSearchHistory) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(stringResource(R.string.audio_queue_clear))
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                recentSearches.forEach { past ->
                                    InputChip(
                                        selected = false,
                                        onClick = { viewModel.updateSearchQuery(past) },
                                        leadingIcon = {
                                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text(past) },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { viewModel.deleteSearchHistory(past) },
                                                modifier = Modifier.size(20.dp),
                                            ) {
                                                Icon(
                                                    Icons.Filled.Close,
                                                    contentDescription = stringResource(R.string.audio_search_clear_cd),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (searchConfig.query.isNotBlank() && results.tracks.isNotEmpty()) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            results.artists.take(5).forEach { artist ->
                                StatusPill(text = "İfaçı: $artist")
                            }
                            results.albums.take(4).forEach { album ->
                                StatusPill(
                                    text = "Albom: $album",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            results.genres.take(4).forEach { genre ->
                                StatusPill(
                                    text = "Janr: $genre",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }

                if (results.tracks.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.audio_empty_search_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    itemsIndexed(results.tracks, key = { _, item -> item.id }) { index, track ->
                        AudioTrackListItem(
                            track = track,
                            isCurrentTrack = playbackState.currentTrack?.contentUri == track.contentUri,
                            isFavorite = track.contentUri in favoriteUris,
                            rating = ratingsByUri[track.contentUri] ?: 0,
                            onPlayClick = {
                                viewModel.submitSearchQuery()
                                viewModel.playTracks(results.tracks, index)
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

    if (showFilterDialog) {
        SortAndFilterDialog(
            currentSort = AudioSortOption(AudioSortField.TITLE, SortDirection.ASCENDING),
            currentFilter = searchConfig.filterCriteria,
            availableFormats = totalTracks.map { it.fileFormat }.distinct().sorted(),
            onApply = { _, newFilter ->
                viewModel.updateSearchConfig(searchConfig.copy(filterCriteria = newFilter))
                showFilterDialog = false
            },
            onDismiss = { showFilterDialog = false },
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
            },
            onCreatePlaylist = { name, desc, allowDup ->
                viewModel.createPlaylistAndAdd(name, desc, chosen, allowDup)
                playlistTargetTracks = null
            },
            onDismiss = { playlistTargetTracks = null },
        )
    }
}

private fun searchFieldLabel(field: SearchField): String {
    return when (field) {
        SearchField.TITLE -> "Ad"
        SearchField.ARTIST -> "İfaçı"
        SearchField.ALBUM_ARTIST -> "Albom ifaçısı"
        SearchField.ALBUM -> "Albom"
        SearchField.GENRE -> "Janr"
        SearchField.COMPOSER -> "Bəstəkar"
        SearchField.YEAR -> "İl"
        SearchField.FILE_NAME -> "Fayl adı"
    }
}
