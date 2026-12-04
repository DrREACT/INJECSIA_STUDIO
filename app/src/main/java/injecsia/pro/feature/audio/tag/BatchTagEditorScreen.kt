package injecsia.pro.feature.audio.tag

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.BatchFieldMode
import injecsia.pro.core.model.BatchFileResultStatus
import injecsia.pro.core.model.TagField

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchTagEditorScreen(
    trackUris: List<String>,
    viewModel: TagEditorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.batchState.collectAsStateWithLifecycle()
    var showPreviewDialog by remember { mutableStateOf(false) }

    LaunchedEffect(trackUris) {
        viewModel.prepareBatchTracks(trackUris)
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("batch_tag_editor_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    InjecsiaSectionHeader(
                        title = "Toplu Tag Redaktoru",
                        subtitle = "${state.selectedTracks.size} trek seçilib",
                        onBackClick = onBack,
                        backTestTag = "batch_tag_back",
                    )
                }

                item {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Üçvəziyyətli sahə məntiqi:",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "• Saxla: mövcud dəyərə toxunulmur.\n• Yaz: seçilmiş treklərə yeni dəyər yazılır.\n• Sil: dəstəklənən formatlarda sahə boşaldılır. Boş input avtomatik silmə etmir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (state.isApplying) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Emal edilir: ${state.progressDone} / ${state.progressTotal}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val frac = if (state.progressTotal > 0) {
                                state.progressDone.toFloat() / state.progressTotal.toFloat()
                            } else {
                                0f
                            }
                            LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                items(TagField.entries, key = { it.name }) { field ->
                    val edit = state.fieldEdits[field] ?: return@items
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(field.labelAz, style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = edit.mode == BatchFieldMode.KEEP_UNCHANGED,
                                    onClick = { viewModel.updateBatchEdit(field, BatchFieldMode.KEEP_UNCHANGED, edit.value) },
                                    label = { Text("Saxla") },
                                )
                                FilterChip(
                                    selected = edit.mode == BatchFieldMode.SET_VALUE,
                                    onClick = { viewModel.updateBatchEdit(field, BatchFieldMode.SET_VALUE, edit.value) },
                                    label = { Text("Yaz") },
                                )
                                FilterChip(
                                    selected = edit.mode == BatchFieldMode.CLEAR_VALUE,
                                    onClick = { viewModel.updateBatchEdit(field, BatchFieldMode.CLEAR_VALUE, "") },
                                    label = { Text("Sil") },
                                )
                            }
                            if (edit.mode == BatchFieldMode.SET_VALUE) {
                                OutlinedTextField(
                                    value = edit.value,
                                    onValueChange = { viewModel.updateBatchEdit(field, BatchFieldMode.SET_VALUE, it) },
                                    label = { Text("Yeni dəyər") },
                                    singleLine = field != TagField.COMMENT && field != TagField.DESCRIPTION,
                                    keyboardOptions = if (field.isNumeric) {
                                        KeyboardOptions(keyboardType = KeyboardType.Number)
                                    } else {
                                        KeyboardOptions.Default
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("batch_input_${field.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = state.keepFileBackup, onCheckedChange = viewModel::setBatchBackup)
                        Text("Hər fayl üçün ehtiyat surəti saxla", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Surface(
                tonalElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            viewModel.generateBatchPreview()
                            showPreviewDialog = true
                        },
                        enabled = state.selectedTracks.isNotEmpty() && !state.isApplying,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("batch_preview_btn"),
                    ) {
                        Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Önizləmə")
                    }
                    Button(
                        onClick = viewModel::executeBatchEdits,
                        enabled = state.selectedTracks.isNotEmpty() && !state.isApplying &&
                            state.fieldEdits.values.any { it.mode != BatchFieldMode.KEEP_UNCHANGED },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("batch_apply_btn"),
                    ) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Tətbiq et")
                    }
                }
            }
        }
    }

    if (showPreviewDialog) {
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            title = { Text("Toplu Dəyişiklik Önizləməsi") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.isLoadingPreview) {
                        Text("Fayllar yoxlanılır...")
                    } else if (state.trackPlans.isEmpty()) {
                        Text("Önizləmə hazır deyil.")
                    } else {
                        state.trackPlans.forEach { plan ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(plan.track.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(text = plan.statusPreview.badgeText)
                                }
                                plan.reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                plan.diffs.forEach { d ->
                                    Text(
                                        text = "${d.field.labelAz}: ${d.oldValue.ifBlank { "—" }} → ${d.newValue.ifBlank { "(Silinəcək)" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showPreviewDialog = false }) { Text("Bağla") } },
            confirmButton = {
                Button(
                    onClick = {
                        showPreviewDialog = false
                        viewModel.executeBatchEdits()
                    },
                    enabled = !state.isLoadingPreview,
                ) { Text("Tətbiq et") }
            },
        )
    }

    state.resultSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = viewModel::clearBatchResult,
            title = { Text("Toplu Əməliyyat Hesabatı") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Cəmi: ${summary.totalCount} | SUCCESS: ${summary.successCount} | PARTIAL: ${summary.partialCount} | FAILED: ${summary.failedCount} | SKIPPED: ${summary.skippedCount}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    HorizontalDivider()
                    summary.outcomes.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(item.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(
                                text = item.status.badgeText,
                                containerColor = when (item.status) {
                                    BatchFileResultStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                                    BatchFileResultStatus.PARTIAL -> MaterialTheme.colorScheme.tertiaryContainer
                                    BatchFileResultStatus.FAILED -> MaterialTheme.colorScheme.errorContainer
                                    BatchFileResultStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            )
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                Button(onClick = viewModel::clearBatchResult) { Text("Bağla") }
            },
        )
    }
}
