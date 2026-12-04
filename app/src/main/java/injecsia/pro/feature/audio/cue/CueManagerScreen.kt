package injecsia.pro.feature.audio.cue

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.advanced.cue.CueParserAndSerializer
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.CueSheetDocument
import injecsia.pro.core.ui.formatDurationMmSs

@Composable
fun CueManagerScreen(
    viewModel: CueManagerViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cueSheets by viewModel.cueSheets.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedCueId.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    val selectedDoc = cueSheets.firstOrNull { it.id == selectedId } ?: cueSheets.firstOrNull()
    var showAddTrackDialog by remember { mutableStateOf(false) }
    var showEditMetaDialog by remember { mutableStateOf(false) }

    val importCueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importCueUri(uri) }

    val linkAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val doc = selectedDoc
        if (uri != null && doc != null) viewModel.linkAudioUri(doc.id, uri)
    }

    val exportCueLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val doc = selectedDoc
        if (uri != null && doc != null) viewModel.exportCue(doc, uri)
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("cue_manager_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "CUE Sheet Meneceri",
                    subtitle = "Virtual trek parçalanması, indeks və redaktor",
                    onBackClick = onBack,
                    backTestTag = "cue_back",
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
                FilledTonalButton(
                    onClick = { importCueLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cue_import_btn"),
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(".CUE Faylı İdxal Et")
                }
            }

            if (cueSheets.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Hələ CUE faylı əlavə edilməyib", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tək uzun FLAC/WAV/APE/MP3 albomlarını fiziki faylı kəsmədən ayrı-ayrı virtual treklər kimi oxutmaq və CUE indekslərini redaktə etmək üçün .cue faylı seçin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(cueSheets, key = { it.id }) { sheet ->
                    val isSelected = sheet.id == selectedDoc?.id
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectCue(sheet.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(sheet.title, style = MaterialTheme.typography.titleSmall)
                                Text("${sheet.performer} • ${sheet.tracks.size} trek", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { viewModel.deleteCueSheet(sheet.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "CUE sil")
                            }
                        }
                    }
                }

                selectedDoc?.let { doc ->
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("Seçilmiş CUE: ${doc.title}", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(
                                        text = if (doc.audioFileUri != null) "Audio Bağlıdır" else "Audio Bağlı Deyil",
                                        containerColor = if (doc.audioFileUri != null) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                    )
                                    if (doc.genre.isNotBlank()) {
                                        StatusPill(text = doc.genre, containerColor = MaterialTheme.colorScheme.secondaryContainer)
                                    }
                                }
                                Text(
                                    text = "Mənbə audio: ${doc.audioFileReference.ifBlank { "Göstərilməyib" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { linkAudioLauncher.launch(arrayOf("audio/*")) },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Audio Bağla")
                                    }
                                    OutlinedButton(
                                        onClick = { showEditMetaDialog = true },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Redaktə")
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = { showAddTrackDialog = true },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Trek Əlavə Et")
                                    }
                                    OutlinedButton(
                                        onClick = { exportCueLauncher.launch("${doc.title.take(24)}.cue") },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(".CUE İxrac")
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(doc.tracks) { idx, entry ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.playCueTrack(doc, idx)
                                        onOpenNowPlaying()
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "%02d".format(entry.trackNumber),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                                    val timeRange = buildString {
                                        append("INDEX 01: ${CueParserAndSerializer.millisToCueTime(entry.index01Ms)}")
                                        entry.effectiveDurationMs?.let { append(" • ${formatDurationMmSs(it)}") }
                                    }
                                    Text(
                                        text = "${entry.performer} • $timeRange",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.playCueTrack(doc, idx)
                                        onOpenNowPlaying()
                                    },
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Oxut")
                                }
                                IconButton(onClick = { viewModel.deleteCueTrack(doc, idx) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Sil")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTrackDialog && selectedDoc != null) {
        AddCueTrackDialog(
            defaultPerformer = selectedDoc.performer,
            onConfirm = { title, performer, startSec ->
                viewModel.addCueTrack(selectedDoc, title, performer, startSec * 1000L)
                showAddTrackDialog = false
            },
            onDismiss = { showAddTrackDialog = false },
        )
    }

    if (showEditMetaDialog && selectedDoc != null) {
        EditCueMetadataDialog(
            doc = selectedDoc,
            onSave = { updated ->
                viewModel.saveEditedCue(updated)
                showEditMetaDialog = false
            },
            onDismiss = { showEditMetaDialog = false },
        )
    }
}

@Composable
private fun AddCueTrackDialog(
    defaultPerformer: String,
    onConfirm: (String, String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var performer by remember { mutableStateOf(defaultPerformer) }
    var startSecText by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CUE Virtual Trek Əlavə Et") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Trek adı") }, singleLine = true)
                OutlinedTextField(value = performer, onValueChange = { performer = it }, label = { Text("İfaçı") }, singleLine = true)
                OutlinedTextField(
                    value = startSecText,
                    onValueChange = { startSecText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Başlama vaxtı (saniyə)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(title, performer, startSecText.toLongOrNull() ?: 0L) }) {
                Text("Əlavə et")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ləğv et") } },
    )
}

@Composable
private fun EditCueMetadataDialog(
    doc: CueSheetDocument,
    onSave: (CueSheetDocument) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(doc.title) }
    var performer by remember { mutableStateOf(doc.performer) }
    var genre by remember { mutableStateOf(doc.genre) }
    var date by remember { mutableStateOf(doc.date) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("CUE Albom Məlumatları") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Albom Başlığı") }, singleLine = true)
                OutlinedTextField(value = performer, onValueChange = { performer = it }, label = { Text("İfaçı") }, singleLine = true)
                OutlinedTextField(value = genre, onValueChange = { genre = it }, label = { Text("Janr") }, singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("İl") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(doc.copy(title = title, performer = performer, genre = genre, date = date)) }) {
                Text("Saxla")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ləğv et") } },
    )
}
