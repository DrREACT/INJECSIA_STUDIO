package injecsia.pro.feature.audio.dsp

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspPreset
import injecsia.pro.core.model.DspProfile
import injecsia.pro.core.model.DspTelemetrySnapshot

@Composable
fun DspProfilesSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    profiles: List<DspProfile>,
    presets: List<DspPreset>,
    onToggleAutoSwitch: (Boolean) -> Unit,
    onSelectManualProfile: (AudioOutputRouteType) -> Unit,
    onLinkPreset: (AudioOutputRouteType, DspPreset, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var linkingProfile by remember { mutableStateOf<DspProfile?>(null) }

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_profiles_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Avtomatik Çıxış Profili Keçidi", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Aşkarlanan marşrut: ${telemetry.detectedRouteType.labelAz} (${telemetry.detectedRouteDescription})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = config.autoProfileSwitchEnabled,
                        onCheckedChange = onToggleAutoSwitch,
                    )
                }
                Text(
                    text = "Bluetooth kodeki və ya USB DAC modeli hər cihazda sistemdən gəlməyə bilər; lazım olduqda profili əllə seçin.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        profiles.forEach { profile ->
            val isActive = config.activeProfileRoute == profile.routeType
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(profile.name, style = MaterialTheme.typography.titleSmall)
                            Text(profile.routeType.descriptionAz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isActive) {
                            StatusPill(text = "Aktiv")
                        }
                    }
                    Text(
                        text = "Bağlı preset: ${profile.linkedPresetName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSelectManualProfile(profile.routeType) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) { Text("Əllə aktivləşdir") }
                        OutlinedButton(
                            onClick = { linkingProfile = profile },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) { Text("Preset bağla") }
                    }
                }
            }
        }
    }

    linkingProfile?.let { prof ->
        AlertDialog(
            onDismissRequest = { linkingProfile = null },
            title = { Text("${prof.name} — Preset Seç") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.take(16).forEach { preset ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onLinkPreset(prof.routeType, preset, true)
                                    linkingProfile = null
                                },
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { linkingProfile = null }) { Text("Bağla") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetsSection(
    config: DspConfiguration,
    presets: List<DspPreset>,
    onApplyPreset: (DspPreset) -> Unit,
    onCreatePreset: (String) -> Unit,
    onRenamePreset: (Long, String) -> Unit,
    onDuplicatePreset: (DspPreset) -> Unit,
    onDeletePreset: (Long) -> Unit,
    onResetBuiltIn: (Long) -> Unit,
    onExportPreset: (android.net.Uri, String) -> Unit,
    onImportPreset: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renamingPreset by remember { mutableStateOf<DspPreset?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            onExportPreset(uri, config.activePresetName)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportPreset(uri)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_presets_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("presets_create_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("Yeni Preset")
            }
            OutlinedButton(
                onClick = { exportLauncher.launch("${config.activePresetName.replace(' ', '_')}.injecsia_eq") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("presets_export_button"),
            ) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("İxrac et")
            }
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("*/*")) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("presets_import_button"),
            ) {
                Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("İdxal et")
            }
        }

        presets.forEach { preset ->
            val selected = preset.id == config.activePresetId
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onApplyPreset(preset) }
                    .testTag("preset_card_${preset.id}"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(preset.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${if (preset.isBuiltIn) "Hazır şablon" else "İstifadəçi preseti"} • ${preset.graphicBandCount.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onDuplicatePreset(preset) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Kopyala")
                        }
                        if (preset.isBuiltIn) {
                            IconButton(
                                onClick = { onResetBuiltIn(preset.id) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.RestartAlt, contentDescription = "Sıfırla")
                            }
                        } else {
                            IconButton(
                                onClick = { renamingPreset = preset },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Adını dəyiş")
                            }
                            IconButton(
                                onClick = { onDeletePreset(preset.id) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Sil", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Cari Parametrləri Preset Kimi Saxla") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset adı") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreatePreset(name.ifBlank { "Custom EQ" })
                    showCreateDialog = false
                }) { Text("Saxla") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Ləğv et") }
            },
        )
    }

    renamingPreset?.let { preset ->
        var newName by remember(preset) { mutableStateOf(preset.name) }
        AlertDialog(
            onDismissRequest = { renamingPreset = null },
            title = { Text("Preset Adını Dəyiş") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Yeni ad") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newName.isNotBlank()) {
                        onRenamePreset(preset.id, newName)
                    }
                    renamingPreset = null
                }) { Text("Yadda saxla") }
            },
            dismissButton = {
                TextButton(onClick = { renamingPreset = null }) { Text("Ləğv et") }
            },
        )
    }
}
