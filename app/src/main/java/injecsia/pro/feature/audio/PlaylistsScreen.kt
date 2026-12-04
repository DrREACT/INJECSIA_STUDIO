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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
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
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.UserPlaylist
import injecsia.pro.core.ui.formatDurationMmSs
import injecsia.pro.data.audio.SmartPlaylistEvaluator

@Composable
fun PlaylistsScreen(
    viewModel: PlaylistViewModel,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSmartPlaylist: (Long) -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val smartPlaylists by viewModel.smartPlaylists.collectAsStateWithLifecycle()
    val allTracks by viewModel.allLibraryTracks.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val statsByUri by viewModel.trackStatsByUri.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val importReport by viewModel.importReport.collectAsStateWithLifecycle()

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingSmartPlaylist by remember { mutableStateOf<SmartPlaylistDefinition?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importPlaylist(uri)
        }
    }

    val backupTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.backupAllPlaylists(treeUri)
        }
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_playlists_screen"),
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
                        title = stringResource(R.string.audio_playlists_title),
                        subtitle = stringResource(
                            R.string.audio_playlists_subtitle,
                            playlists.size,
                            smartPlaylists.size,
                        ),
                        onBackClick = onBack,
                        backTestTag = "audio_playlists_back",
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { showCreatePlaylistDialog = true },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("create_playlist_btn"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_playlist_new_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = {
                                editingSmartPlaylist = SmartPlaylistDefinition(
                                    id = 0L,
                                    name = "",
                                    description = "",
                                )
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("create_smart_playlist_btn"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_smart_playlist_new_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(
                                    arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "audio/mpegurl", "*/*"),
                                )
                            },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("import_m3u_btn"),
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_playlist_import_m3u), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { backupTreeLauncher.launch(null) },
                            enabled = playlists.isNotEmpty(),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_playlists_btn"),
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_playlist_backup_btn), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.audio_smart_playlists_section),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                if (smartPlaylists.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.audio_smart_playlist_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(smartPlaylists, key = { "smart_${it.id}" }) { def ->
                        val matched = remember(def, allTracks, favoriteUris, statsByUri, ratingsByUri) {
                            SmartPlaylistEvaluator.evaluate(
                                definition = def,
                                tracks = allTracks,
                                favorites = favoriteUris,
                                statsMap = statsByUri,
                                ratingsMap = ratingsByUri,
                            )
                        }
                        SmartPlaylistCard(
                            definition = def,
                            matchedCount = matched.size,
                            onClick = { onOpenSmartPlaylist(def.id) },
                            onPlay = { viewModel.playTracksNow(matched, 0) },
                            onAddToQueue = { viewModel.addTracksToQueue(matched) },
                            onDelete = { viewModel.deleteSmartPlaylist(def.id) },
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.audio_local_playlists_section),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                if (playlists.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.audio_playlist_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(playlists, key = { "pl_${it.id}" }) { playlist ->
                        UserPlaylistCard(
                            playlist = playlist,
                            onClick = { onOpenPlaylist(playlist.id) },
                            onDelete = { viewModel.deletePlaylist(playlist.id) },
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

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = { name, desc, allowDup ->
                viewModel.createPlaylist(name, desc, allowDup)
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }

    editingSmartPlaylist?.let { initialDef ->
        SmartPlaylistEditorDialog(
            initial = initialDef,
            onSave = { updated ->
                viewModel.saveSmartPlaylist(updated)
                editingSmartPlaylist = null
            },
            onDismiss = { editingSmartPlaylist = null },
        )
    }

    importReport?.let { report ->
        AlertDialog(
            onDismissRequest = viewModel::dismissImportReport,
            title = { Text(stringResource(R.string.audio_playlist_import_result_title)) },
            text = {
                Text(
                    report.errorMessage ?: stringResource(
                        R.string.audio_playlist_import_result_body,
                        report.playlistName,
                        report.totalEntries,
                        report.matchedCount,
                        report.relinkedCount,
                        report.unavailableCount,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissImportReport) {
                    Text(stringResource(R.string.audio_error_dismiss))
                }
            },
        )
    }
}

@Composable
private fun UserPlaylistCard(
    playlist: UserPlaylist,
    onClick: () -> Unit,
    onDelete: () -> Unit,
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
            val coverTrack = playlist.coverUri?.let { uri ->
                injecsia.pro.core.model.AudioTrack(
                    id = uri,
                    contentUri = uri,
                    title = playlist.name,
                    artist = "",
                    album = "",
                    albumArtist = "",
                    genre = "",
                    durationMillis = 0L,
                    fileSizeBytes = 0L,
                    mimeType = "audio/*",
                    displayName = "",
                    dateAddedSeconds = 0L,
                    trackNumber = 0,
                    folderName = "",
                    folderKey = "",
                )
            }
            AudioArtworkBox(track = coverTrack, size = 50.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${playlist.trackCount} mahnı • ${formatDurationMmSs(playlist.totalDurationMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (playlist.unavailableCount > 0) {
                    Text(
                        text = stringResource(R.string.audio_playlist_unavailable_count, playlist.unavailableCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.audio_playlist_delete_cd))
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    definition: SmartPlaylistDefinition,
    matchedCount: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onAddToQueue: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(definition.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    StatusPill(text = "SMART • ${definition.combinator.name}")
                }
                Text(
                    text = "$matchedCount mahnı • ${definition.rules.size} qayda",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onPlay, enabled = matchedCount > 0, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.audio_play_cd))
            }
            IconButton(onClick = onAddToQueue, enabled = matchedCount > 0, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.audio_action_add_queue))
            }
            IconButton(onClick = onDelete, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = stringResource(R.string.audio_playlist_delete_cd))
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    onCreate: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var allowDup by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_playlist_create_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.audio_playlist_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(stringResource(R.string.audio_playlist_desc_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { allowDup = !allowDup },
                ) {
                    Checkbox(checked = allowDup, onCheckedChange = { allowDup = it })
                    Text(stringResource(R.string.audio_playlist_allow_duplicates), style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.audio_queue_cancel_select))
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, desc, allowDup) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.audio_playlist_save_button))
            }
        },
    )
}
