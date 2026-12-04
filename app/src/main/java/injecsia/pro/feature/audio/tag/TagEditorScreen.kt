package injecsia.pro.feature.audio.tag

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import injecsia.pro.core.model.FormatCapabilityStatus
import injecsia.pro.core.model.TagField
import injecsia.pro.feature.audio.AudioArtworkBox

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditorScreen(
    trackUri: String,
    viewModel: TagEditorViewModel,
    onBack: () -> Unit,
    onOpenTechnicalInfo: (String) -> Unit,
    onOpenFileManager: (String) -> Unit,
    onOpenAuditHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showDiffPreview by remember { mutableStateOf(false) }
    var showCoverDialog by remember { mutableStateOf(false) }

    LaunchedEffect(trackUri) {
        viewModel.loadTrackByUri(trackUri)
    }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        viewModel.onPlatformConsentCompleted(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(state.pendingIntentSender) {
        val sender = state.pendingIntentSender ?: return@LaunchedEffect
        consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    val handleBackAttempt = {
        if (state.hasUnsavedChanges) {
            showUnsavedDialog = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = true) {
        handleBackAttempt()
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("tag_editor_screen"),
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
                        title = "Tag Redaktoru",
                        subtitle = state.track?.displayName ?: "",
                        onBackClick = handleBackAttempt,
                        backTestTag = "tag_editor_back",
                    )
                }

                state.errorMessage?.let { err ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(err, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = viewModel::clearMessages) { Text("Bağla") }
                            }
                        }
                    }
                }

                state.noticeMessage?.let { msg ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = viewModel::clearMessages) { Text("Bağla") }
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    val doc = state.document
                    val track = state.track
                    if (doc != null && track != null) {
                        val profile = doc.inspection.supportProfile
                        item {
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AudioArtworkBox(track = track, size = 64.dp)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(doc.inspection.containerLabel, style = MaterialTheme.typography.titleSmall)
                                            Text(doc.inspection.tagStandard, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                StatusPill(
                                                    text = profile.status.badgeText,
                                                    containerColor = if (profile.status == FormatCapabilityStatus.READ_WRITE) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.tertiaryContainer
                                                    },
                                                )
                                                StatusPill(
                                                    text = if (state.pendingPictures.isEmpty()) "Üz qabığı: Yoxdur" else "Üz qabığı: ${state.pendingPictures.size}",
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                )
                                            }
                                        }
                                    }
                                    Text(profile.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        OutlinedButton(
                                            onClick = { showCoverDialog = true },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("tag_editor_cover_btn"),
                                        ) {
                                            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Üz Qabığı")
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenTechnicalInfo(track.contentUri) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Texniki info")
                                        }
                                        OutlinedButton(
                                            onClick = { onOpenFileManager(track.contentUri) },
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Fayl əməliyyatı")
                                        }
                                        OutlinedButton(
                                            onClick = onOpenAuditHistory,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Tarixçə")
                                        }
                                    }
                                }
                            }
                        }

                        if (!profile.canWriteTags) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Bu format yalnız oxuma üçün dəstəklənir; birbaşa yazma bloklanıb.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }

                        item {
                            Text("Əsas Metadata Sahələri", style = MaterialTheme.typography.titleMedium)
                        }

                        val groups = listOf(
                            listOf(
                                TagField.TITLE, TagField.ARTIST, TagField.ALBUM,
                                TagField.ALBUM_ARTIST, TagField.GENRE, TagField.COMPOSER, TagField.CONDUCTOR,
                            ),
                            listOf(
                                TagField.YEAR, TagField.RELEASE_DATE,
                                TagField.TRACK_NUMBER, TagField.TOTAL_TRACKS,
                                TagField.DISC_NUMBER, TagField.TOTAL_DISCS,
                            ),
                            listOf(
                                TagField.COMMENT, TagField.DESCRIPTION,
                                TagField.COPYRIGHT, TagField.PUBLISHER,
                                TagField.RECORD_LABEL, TagField.GROUPING,
                                TagField.BPM, TagField.RATING,
                            ),
                        )

                        groups.forEachIndexed { grpIdx, fieldList ->
                            if (grpIdx == 1) {
                                item { Text("Trek, Disk və Tarix", style = MaterialTheme.typography.titleMedium) }
                            } else if (grpIdx == 2) {
                                item { Text("Əlavə, Nəşr və Texniki Sahələr", style = MaterialTheme.typography.titleMedium) }
                            }

                            items(fieldList.size) { idx ->
                                val field = fieldList[idx]
                                val supported = field in profile.supportedFields && profile.canWriteTags
                                val value = state.editedFields[field].orEmpty()
                                val orig = doc.fields[field].orEmpty()
                                val modified = value.trim() != orig.trim()
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = { viewModel.updateField(field, it) },
                                    label = {
                                        Text(
                                            buildString {
                                                append(field.labelAz)
                                                if (!supported) append(" (Dəstəklənmir)")
                                                else if (modified) append(" *")
                                            },
                                        )
                                    },
                                    enabled = supported && !state.isSaving,
                                    singleLine = field != TagField.COMMENT && field != TagField.DESCRIPTION,
                                    keyboardOptions = if (field.isNumeric) {
                                        KeyboardOptions(keyboardType = KeyboardType.Number)
                                    } else {
                                        KeyboardOptions.Default
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("tag_field_${field.name.lowercase()}"),
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = state.keepFileBackup,
                                    onCheckedChange = viewModel::setKeepFileBackup,
                                )
                                Text(
                                    text = "Yazmadan əvvəl orijinal faylın təhlükəsiz ehtiyat nüsxəsini saxla",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Action Bar
            Surface(
                tonalElevation = 3.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.lastSavedAuditId?.let { auditId ->
                        OutlinedButton(
                            onClick = { viewModel.undoAudit(auditId) },
                            enabled = !state.isSaving,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("tag_editor_undo_btn"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Undo")
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::resetEdits,
                        enabled = state.hasUnsavedChanges && !state.isSaving,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Sıfırla")
                    }
                    OutlinedButton(
                        onClick = { showDiffPreview = true },
                        enabled = state.hasUnsavedChanges && !state.isSaving,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("tag_editor_preview_btn"),
                    ) {
                        Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Fərq (${state.diffs.size})")
                    }
                    Button(
                        onClick = { viewModel.saveCurrentTrack(forcePauseIfActive = false) },
                        enabled = state.hasUnsavedChanges && !state.isSaving && (state.document?.inspection?.supportProfile?.canWriteTags == true),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("tag_editor_save_btn"),
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Saxla")
                        }
                    }
                }
            }
        }
    }

    if (showDiffPreview) {
        AlertDialog(
            onDismissRequest = { showDiffPreview = false },
            title = { Text("Dəyişikliklər Önizləməsi") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.diffs.isEmpty() && !state.picturesChanged) {
                        Text("Dəyişiklik yoxdur.")
                    } else {
                        state.diffs.forEach { diff ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(diff.field.labelAz, style = MaterialTheme.typography.labelLarge)
                                Text("Əvvəl: ${diff.oldValue.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                                Text("Sonra: ${diff.newValue.ifBlank { "(Silinəcək)" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            HorizontalDivider()
                        }
                        if (state.picturesChanged) {
                            Text(
                                text = if (state.pendingPictures.isEmpty()) "Üz qabığı silinəcək" else "Yeni üz qabığı yazılacaq",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showDiffPreview = false }) { Text("Geri") } },
            confirmButton = {
                Button(
                    onClick = {
                        showDiffPreview = false
                        viewModel.saveCurrentTrack(forcePauseIfActive = false)
                    },
                ) { Text("Yaz") }
            },
        )
    }

    if (state.showPlaybackConflictPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissPlaybackConflictPrompt,
            title = { Text("Fayl hazırda oxudulur") },
            text = {
                Text("Bu audio fayl hazırda Audio Player tərəfindən oxudulur. Yazma zamanı xəta olmaması üçün oxutmanı dayandırıb davam etmək istəyirsiniz?")
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPlaybackConflictPrompt) {
                    Text("Təxirə sal")
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.saveCurrentTrack(forcePauseIfActive = true) }) {
                    Text("Fasilə ver və Yaz")
                }
            },
        )
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Saxlanmamış dəyişikliklər") },
            text = { Text("Etdiyiniz tag dəyişiklikləri hələ fayla yazılmayıb.") },
            dismissButton = {
                TextButton(
                    onClick = {
                        showUnsavedDialog = false
                        onBack()
                    },
                ) { Text("Yadda saxlamadan çıx") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsavedDialog = false
                        viewModel.saveCurrentTrack(forcePauseIfActive = false)
                    },
                ) { Text("Saxla") }
            },
        )
    }

    if (showCoverDialog) {
        val track = state.track
        val doc = state.document
        if (track != null && doc != null) {
            CoverArtManagerDialog(
                currentPictures = state.pendingPictures,
                candidates = state.coverCandidates,
                canWriteArtwork = doc.inspection.supportProfile.canWriteArtwork,
                albumLabel = track.album,
                onLoadCandidateBytes = { viewModel.loadCandidateRawBytes(it) },
                onApplyImageBytes = { bytes, options, applyToAlbum ->
                    viewModel.processPickedCoverBytes(bytes, options, applyToAlbum)
                },
                onRemoveCover = { applyToAlbum ->
                    viewModel.removeEmbeddedCover(applyToAlbum)
                },
                onDismiss = { showCoverDialog = false },
            )
        }
    }
}
