package injecsia.pro.feature.audio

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioSortField
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaylistTrackEntry
import injecsia.pro.core.model.SortDirection
import injecsia.pro.core.ui.formatDurationMmSs

@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: PlaylistViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlist by viewModel.observePlaylist(playlistId).collectAsStateWithLifecycle(initialValue = null)
    val rawEntries by viewModel.observePlaylistEntries(playlistId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allLibraryTracks by viewModel.allLibraryTracks.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var useCustomOrder by remember { mutableStateOf(true) }
    var sortOption by remember { mutableStateOf(AudioSortOption(AudioSortField.TITLE, SortDirection.ASCENDING)) }
    var filterCriteria by remember { mutableStateOf(AudioFilterCriteria()) }

    var showSortFilterDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showAddTracksDialog by remember { mutableStateOf(false) }
    var showCoverDialog by remember { mutableStateOf(false) }

    val displayedEntries = remember(rawEntries, query, sortOption, filterCriteria, useCustomOrder) {
        viewModel.filterAndSortPlaylistEntries(
            entries = rawEntries,
            query = query,
            sortOption = sortOption,
            filterCriteria = filterCriteria,
            isCustomOrder = useCustomOrder,
        )
    }
    val playableTracks = remember(displayedEntries) { displayedEntries.mapNotNull { it.track } }

    val exportM3u8Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        if (uri != null) viewModel.exportPlaylist(playlistId, uri)
    }

    val exportM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { uri ->
        if (uri != null) viewModel.exportPlaylist(playlistId, uri)
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_playlist_detail_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val subtitle = buildString {
                        append("${rawEntries.size} mahnı • ${formatDurationMmSs(playlist?.totalDurationMillis ?: 0L)}")
                        if (!playlist?.description.isNullOrBlank()) {
                            append(" • ${playlist?.description}")
                        }
                    }
                    InjecsiaSectionHeader(
                        title = playlist?.name ?: stringResource(R.string.audio_playlists_title),
                        subtitle = subtitle,
                        onBackClick = onBack,
                        backTestTag = "playlist_detail_back",
                    )
                }

                statusMessage?.let { msg ->
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = viewModel::dismissStatusMessage) {
                                    Text(stringResource(R.string.audio_error_dismiss))
                                }
                            }
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.playTracksNow(playableTracks, 0) },
                            enabled = playableTracks.isNotEmpty(),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_action_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { viewModel.addTracksToQueue(playableTracks) },
                            enabled = playableTracks.isNotEmpty(),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_open_queue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { showAddTracksDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.audio_playlist_add_tracks_cd))
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.audio_playlist_edit_cd))
                        }
                        OutlinedButton(
                            onClick = { showCoverDialog = true },
                            enabled = playableTracks.isNotEmpty(),
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Image, contentDescription = stringResource(R.string.audio_playlist_cover_cd))
                        }
                        OutlinedButton(
                            onClick = {
                                val safeName = (playlist?.name ?: "playlist").replace(" ", "_")
                                exportM3u8Launcher.launch("$safeName.m3u8")
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("M3U8")
                        }
                        OutlinedButton(
                            onClick = {
                                val safeName = (playlist?.name ?: "playlist").replace(" ", "_")
                                exportM3uLauncher.launch("$safeName.m3u")
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("M3U")
                        }
                    }
                }

                if ((playlist?.unavailableCount ?: 0) > 0) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.audio_playlist_unavailable_count,
                                        playlist?.unavailableCount ?: 0,
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { viewModel.relinkPlaylist(playlistId) }) {
                                    Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(stringResource(R.string.audio_playlist_relink_btn))
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.audio_playlist_search_placeholder)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (query.isNotEmpty()) {
                                    IconButton(onClick = { query = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.audio_search_clear_cd))
                                    }
                                }
                            },
                        )
                        IconButton(
                            onClick = { showSortFilterDialog = true },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.audio_sort_filter_cd),
                                tint = if (!useCustomOrder || filterCriteria.isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                if (!useCustomOrder) {
                    item {
                        TextButton(onClick = { useCustomOrder = true }) {
                            Text(stringResource(R.string.audio_playlist_restore_custom_order))
                        }
                    }
                }

                itemsIndexed(displayedEntries, key = { _, entry -> entry.entryId }) { index, entry ->
                    PlaylistEntryRow(
                        entry = entry,
                        canReorder = useCustomOrder && query.isBlank() && !filterCriteria.isActive,
                        index = index,
                        totalCount = displayedEntries.size,
                        onPlay = {
                            val track = entry.track ?: return@PlaylistEntryRow
                            val playIdx = playableTracks.indexOfFirst { it.contentUri == track.contentUri }
                            if (playIdx >= 0) {
                                viewModel.playTracksNow(playableTracks, playIdx)
                            }
                        },
                        onMoveUp = { viewModel.reorderEntry(playlistId, index, index - 1) },
                        onMoveDown = { viewModel.reorderEntry(playlistId, index, index + 1) },
                        onRemove = { viewModel.removeEntry(playlistId, entry.entryId) },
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
            availableFormats = allLibraryTracks.map { it.fileFormat }.distinct().sorted(),
            onApply = { newSort, newFilter ->
                sortOption = newSort
                filterCriteria = newFilter
                useCustomOrder = false
                showSortFilterDialog = false
            },
            onDismiss = { showSortFilterDialog = false },
        )
    }

    if (showEditDialog && playlist != null) {
        val current = playlist!!
        var editName by remember { mutableStateOf(current.name) }
        var editDesc by remember { mutableStateOf(current.description) }
        var allowDup by remember { mutableStateOf(current.allowDuplicates) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(stringResource(R.string.audio_playlist_edit_cd)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(stringResource(R.string.audio_playlist_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editDesc,
                        onValueChange = { editDesc = it },
                        label = { Text(stringResource(R.string.audio_playlist_desc_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { allowDup = !allowDup }) {
                        Checkbox(checked = allowDup, onCheckedChange = { allowDup = it })
                        Text(stringResource(R.string.audio_playlist_allow_duplicates), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text(stringResource(R.string.audio_queue_cancel_select)) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updatePlaylistDetails(playlistId, editName, editDesc, allowDup)
                        showEditDialog = false
                    },
                    enabled = editName.isNotBlank(),
                ) { Text(stringResource(R.string.audio_playlist_save_button)) }
            },
        )
    }

    if (showAddTracksDialog) {
        PickTracksForPlaylistDialog(
            libraryTracks = allLibraryTracks,
            onAddSelected = { selected ->
                viewModel.addTracksToPlaylist(playlistId, selected)
                showAddTracksDialog = false
            },
            onDismiss = { showAddTracksDialog = false },
        )
    }

    if (showCoverDialog) {
        AlertDialog(
            onDismissRequest = { showCoverDialog = false },
            title = { Text(stringResource(R.string.audio_playlist_cover_cd)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    playableTracks.distinctBy { it.album }.forEach { track ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {
                                viewModel.setPlaylistCover(playlistId, track.contentUri)
                                showCoverDialog = false
                            },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AudioArtworkBox(track = track, size = 40.dp)
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCoverDialog = false }) { Text(stringResource(R.string.audio_error_dismiss)) }
            },
        )
    }
}

@Composable
private fun PlaylistEntryRow(
    entry: PlaylistTrackEntry,
    canReorder: Boolean,
    index: Int,
    totalCount: Int,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = entry.isAvailable, onClick = onPlay),
        shape = MaterialTheme.shapes.medium,
        color = if (entry.isAvailable) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (entry.isAvailable) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.error,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AudioArtworkBox(track = entry.track, size = 44.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(entry.titleSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${entry.artistSnapshot} • ${formatDurationMmSs(entry.durationMillisSnapshot)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!entry.isAvailable) {
                    StatusPill(
                        text = stringResource(R.string.audio_playlist_entry_unavailable),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            if (canReorder) {
                IconButton(onClick = onMoveUp, enabled = index > 0, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = stringResource(R.string.audio_queue_move_up_cd))
                }
                IconButton(onClick = onMoveDown, enabled = index < totalCount - 1, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = stringResource(R.string.audio_queue_move_down_cd))
                }
            }
            IconButton(onClick = onRemove, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.audio_queue_remove_cd))
            }
        }
    }
}

@Composable
private fun PickTracksForPlaylistDialog(
    libraryTracks: List<AudioTrack>,
    onAddSelected: (List<AudioTrack>) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedUris by remember { mutableStateOf(emptySet<String>()) }
    var search by remember { mutableStateOf("") }
    val visible = remember(libraryTracks, search) {
        if (search.isBlank()) libraryTracks else libraryTracks.filter {
            it.title.contains(search, true) || it.artist.contains(search, true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_playlist_add_tracks_cd)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(stringResource(R.string.audio_search_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(visible, key = { _, t -> t.id }) { _, track ->
                        val checked = track.contentUri in selectedUris
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedUris = if (checked) selectedUris - track.contentUri else selectedUris + track.contentUri
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedUris = if (checked) selectedUris - track.contentUri else selectedUris + track.contentUri
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(track.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.audio_queue_cancel_select)) }
        },
        confirmButton = {
            Button(
                onClick = { onAddSelected(libraryTracks.filter { it.contentUri in selectedUris }) },
                enabled = selectedUris.isNotEmpty(),
            ) {
                Text("${stringResource(R.string.audio_apply)} (${selectedUris.size})")
            }
        },
    )
}
