package injecsia.pro.feature.audio.files

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.FileConflictStrategy
import injecsia.pro.core.model.SafDocumentCapability

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileManagerScreen(
    focusTrackUri: String?,
    viewModel: FileManagerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scanRoots by viewModel.scanRoots.collectAsStateWithLifecycle()

    var showRenameTrackDialog by remember { mutableStateOf<AudioTrack?>(null) }
    var renameText by remember { mutableStateOf("") }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameFolderTarget by remember { mutableStateOf<SafDocumentCapability?>(null) }
    var renameFolderText by remember { mutableStateOf("") }
    var confirmDeleteTracks by remember { mutableStateOf<List<AudioTrack>?>(null) }
    var confirmDeleteFolder by remember { mutableStateOf<SafDocumentCapability?>(null) }
    var copyOrMoveMode by remember { mutableStateOf<Pair<AudioTrack, Boolean>?>(null) } // (track, isMove)

    LaunchedEffect(focusTrackUri) {
        viewModel.setFocusTrackByUri(focusTrackUri)
    }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onPlatformConsentCompleted(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(state.pendingConsentSender) {
        val sender = state.pendingConsentSender ?: return@LaunchedEffect
        consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    BackHandler(enabled = state.dirStack.size > 1) {
        viewModel.navigateUpDirectory()
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("file_manager_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Media Fayl və Qovluq Meneceri",
                    subtitle = state.currentListing?.directoryName ?: "Yalnız icazəli SAF & MediaStore sahələri",
                    onBackClick = {
                        if (!viewModel.navigateUpDirectory()) onBack()
                    },
                    backTestTag = "file_manager_back",
                )
            }

            if (state.isBusy) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            state.errorMessage?.let { err ->
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(err, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearMessages) { Text("Bağla") }
                        }
                    }
                }
            }

            state.statusMessage?.let { msg ->
                item {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearMessages) { Text("Bağla") }
                        }
                    }
                }
            }

            state.focusTrack?.let { focus ->
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Seçilmiş fayl: ${focus.displayName}", style = MaterialTheme.typography.titleSmall)
                            Text("${focus.sourceType.name} • ${focus.folderName} • ${focus.fileSizeBytes / 1024} KB", style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        renameText = focus.displayName.substringBeforeLast('.')
                                        showRenameTrackDialog = focus
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("fm_rename_btn"),
                                ) {
                                    Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Adını dəyiş")
                                }
                                OutlinedButton(
                                    onClick = { copyOrMoveMode = focus to false },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("fm_copy_btn"),
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Kopyala")
                                }
                                OutlinedButton(
                                    onClick = { copyOrMoveMode = focus to true },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("fm_move_btn"),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Köçür")
                                }
                                OutlinedButton(
                                    onClick = { confirmDeleteTracks = listOf(focus) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("fm_delete_btn"),
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Sil")
                                }
                            }
                            copyOrMoveMode?.let { (track, isMove) ->
                                val listing = state.currentListing
                                if (listing != null) {
                                    Button(
                                        onClick = {
                                            if (isMove) {
                                                viewModel.moveTrackToFolder(track, listing.treeUri, listing.directoryUri)
                                            } else {
                                                viewModel.copyTrackToFolder(track, listing.treeUri, listing.directoryUri)
                                            }
                                            copyOrMoveMode = null
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("fm_confirm_paste_btn"),
                                    ) {
                                        Text(
                                            if (isMove) "Buraya köçür: ${listing.directoryName}" else "Buraya kopyala: ${listing.directoryName}",
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "Aşağıdan hədəf SAF qovluğu seçin.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Səlahiyyətli SAF Qovluqları", style = MaterialTheme.typography.titleSmall)
                if (scanRoots.isEmpty()) {
                    Text(
                        text = "Qovluq əməliyyatları üçün Audio Kitabxanadan ən azı bir SAF qovluğu əlavə edin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        scanRoots.filter { it.hasValidPermission }.forEach { root ->
                            FilterChip(
                                selected = state.currentListing?.treeUri == root.treeUri,
                                onClick = { viewModel.openRoot(root.treeUri) },
                                label = { Text(root.displayName) },
                            )
                        }
                    }
                }
            }

            state.currentListing?.let { listing ->
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Qovluq: ${listing.directoryName}", style = MaterialTheme.typography.titleMedium)
                            listing.capabilities?.let { cap ->
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (cap.supportsWrite) StatusPill(text = "WRITE")
                                    if (cap.supportsCreateChild) StatusPill(text = "CREATE DIR")
                                    if (cap.supportsRename) StatusPill(text = "RENAME")
                                }
                            }
                        }
                        if (listing.capabilities?.supportsCreateChild != false) {
                            OutlinedButton(
                                onClick = {
                                    newFolderName = ""
                                    showCreateFolderDialog = true
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("fm_create_folder_btn"),
                            ) {
                                Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Yeni qovluq")
                            }
                        }
                    }
                }

                items(listing.entries, key = { it.documentUri }) { entry ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = entry.isDirectory) {
                                viewModel.openSubDirectory(entry.documentUri)
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.AudioFile,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (entry.isDirectory) "Qovluq" else "${entry.sizeBytes / 1024} KB • ${entry.mimeType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.isDirectory) {
                                if (entry.supportsRename) {
                                    IconButton(
                                        onClick = {
                                            renameFolderText = entry.displayName
                                            renameFolderTarget = entry
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = "Qovluq adını dəyiş")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.copyFolderToCurrentDir(listing.treeUri, entry.documentUri)
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Filled.FolderCopy, contentDescription = "Qovluğu dublikat kopyala")
                                }
                                if (entry.supportsDelete) {
                                    IconButton(
                                        onClick = { confirmDeleteFolder = entry },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Boş qovluğu sil")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    showRenameTrackDialog?.let { track ->
        AlertDialog(
            onDismissRequest = { showRenameTrackDialog = null },
            title = { Text("Faylın adını dəyiş") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Uzantı (.${track.displayName.substringAfterLast('.', "")}) avtomatik qorunacaq.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text("Yeni fayl adı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showRenameTrackDialog = null }) { Text("Ləğv et") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameTrack(track, renameText)
                        showRenameTrackDialog = null
                    },
                    enabled = renameText.isNotBlank(),
                ) { Text("Dəyiş") }
            },
        )
    }

    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Yeni Qovluq Yarat") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Qovluq adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { showCreateFolderDialog = false }) { Text("Ləğv et") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createFolder(newFolderName)
                        showCreateFolderDialog = false
                    },
                    enabled = newFolderName.isNotBlank(),
                ) { Text("Yarat") }
            },
        )
    }

    renameFolderTarget?.let { dir ->
        AlertDialog(
            onDismissRequest = { renameFolderTarget = null },
            title = { Text("Qovluq Adını Dəyiş") },
            text = {
                OutlinedTextField(
                    value = renameFolderText,
                    onValueChange = { renameFolderText = it },
                    label = { Text("Yeni ad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = { TextButton(onClick = { renameFolderTarget = null }) { Text("Ləğv et") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameFolder(dir.documentUri, renameFolderText)
                        renameFolderTarget = null
                    },
                    enabled = renameFolderText.isNotBlank(),
                ) { Text("Saxla") }
            },
        )
    }

    confirmDeleteTracks?.let { targets ->
        AlertDialog(
            onDismissRequest = { confirmDeleteTracks = null },
            title = { Text("Fayl silinməsini təsdiqləyin") },
            text = {
                Text("${targets.size} fayl cihazdan qalıcı olaraq silinəcək. Playlist strukturu pozulmayacaq (fayl əlçatmaz kimi qeyd ediləcək). Davam edilsin?")
            },
            dismissButton = { TextButton(onClick = { confirmDeleteTracks = null }) { Text("Ləğv et") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteTracks(targets)
                        confirmDeleteTracks = null
                    },
                ) { Text("Sil") }
            },
        )
    }

    confirmDeleteFolder?.let { dir ->
        AlertDialog(
            onDismissRequest = { confirmDeleteFolder = null },
            title = { Text("Boş qovluğu sil") },
            text = { Text("\"${dir.displayName}\" qovluğu yalnız tam boş olduqda silinəcək.") },
            dismissButton = { TextButton(onClick = { confirmDeleteFolder = null }) { Text("Ləğv et") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEmptyFolder(dir.documentUri)
                        confirmDeleteFolder = null
                    },
                ) { Text("Sil") }
            },
        )
    }

    state.conflictPrompt?.let { conflict ->
        AlertDialog(
            onDismissRequest = viewModel::dismissConflictPrompt,
            title = { Text("Fayl Adı Konflikti") },
            text = { Text("\"${conflict.conflictName}\" adlı fayl hədəf qovluqda artıq mövcuddur. Necə davam edilsin?") },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        if (conflict.isMove) {
                            viewModel.moveTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.SKIP)
                        } else {
                            viewModel.copyTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.SKIP)
                        }
                    }) { Text("Ötür") }
                    TextButton(onClick = {
                        if (conflict.isMove) {
                            viewModel.moveTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.AUTO_RENAME)
                        } else {
                            viewModel.copyTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.AUTO_RENAME)
                        }
                    }) { Text("Avto-adlandır") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (conflict.isMove) {
                        viewModel.moveTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.OVERWRITE)
                    } else {
                        viewModel.copyTrackToFolder(conflict.track, conflict.destTreeUri, conflict.destDirUri, FileConflictStrategy.OVERWRITE)
                    }
                }) { Text("Üzərinə yaz") }
            },
        )
    }
}
