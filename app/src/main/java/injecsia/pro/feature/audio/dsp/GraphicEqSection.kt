package injecsia.pro.feature.audio.dsp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspPreset
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.GraphicEqBand
import injecsia.pro.dsp.BiquadFilter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphicEqSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    presets: List<DspPreset>,
    curveFrequenciesHz: List<Double>,
    compositeCurveDb: List<Float>,
    onToggleGraphicEq: (Boolean) -> Unit,
    onSelectBandCount: (GraphicBandCount) -> Unit,
    onChangeBandGain: (Int, Float) -> Unit,
    onToggleBandEnabled: (Int) -> Unit,
    onResetFlat: () -> Unit,
    onApplyPreset: (DspPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var numericEditBand by remember { mutableStateOf<GraphicEqBand?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showPresetPicker by remember { mutableStateOf(false) }
    val nyquist = telemetry.activeSampleRateHz * 0.5

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_graphic_eq_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Graphic Equalizer", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${config.graphicBandCount.label} • Aktiv filtrlər: ${telemetry.graphicActiveBands}" +
                            if (telemetry.skippedAboveNyquistCount > 0) " • ${telemetry.skippedAboveNyquistCount} Nyquist xaricində" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = config.graphicEqEnabled,
                    onCheckedChange = onToggleGraphicEq,
                    modifier = Modifier.testTag("graphic_eq_switch"),
                )
            }
        }

        EqFrequencyResponseCanvas(
            frequenciesHz = curveFrequenciesHz,
            responseDb = compositeCurveDb,
            isActive = config.dspEnabled && !config.bypassActive && config.graphicEqEnabled,
            nyquistHz = nyquist,
        )

        // Band Count Selector (10 / 15 / 20 / 31)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GraphicBandCount.entries.forEach { option ->
                FilterChip(
                    selected = config.graphicBandCount == option,
                    onClick = { onSelectBandCount(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("graphic_band_count_${option.count}"),
                )
            }
        }

        // Action row: Preset selector, Save Preset, Flat/Reset
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(
                onClick = { showPresetPicker = true },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("graphic_preset_button"),
            ) {
                Text("Preset: ${config.activePresetName}")
            }
            OutlinedButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("graphic_save_preset_button"),
            ) {
                Text("Preseta yaz")
            }
            OutlinedButton(
                onClick = onResetFlat,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("graphic_reset_flat_button"),
            ) {
                Text("Flat / Sıfırla")
            }
        }

        // Vertical Sliders Bank
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                config.graphicBands.forEach { band ->
                    val supported = BiquadFilter.isFrequencySupported(
                        band.frequencyHz.toDouble(),
                        telemetry.activeSampleRateHz.toDouble(),
                    )
                    VerticalEqBandColumn(
                        band = band,
                        supported = supported,
                        masterEnabled = config.graphicEqEnabled && !config.bypassActive,
                        onGainChange = { g -> onChangeBandGain(band.index, g) },
                        onToggleEnabled = { onToggleBandEnabled(band.index) },
                        onRequestNumericInput = { numericEditBand = band },
                    )
                }
            }
        }
    }

    numericEditBand?.let { band ->
        var textVal by remember(band) {
            mutableStateOf(String.format(Locale.US, "%.1f", band.gainDb))
        }
        AlertDialog(
            onDismissRequest = { numericEditBand = null },
            title = { Text("${formatHzLabel(band.frequencyHz)} Hz — Dəqiq Gain") },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text("Gain (-12.0 .. +12.0 dB)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = textVal.replace(',', '.').toFloatOrNull()
                        if (parsed != null) {
                            onChangeBandGain(band.index, parsed.coerceIn(-12f, 12f))
                        }
                        numericEditBand = null
                    },
                ) { Text("Tətbiq et") }
            },
            dismissButton = {
                TextButton(onClick = { numericEditBand = null }) { Text("Ləğv et") }
            },
        )
    }

    if (showSaveDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Yeni Preset Saxla") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Preset adı") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePreset(nameInput.ifBlank { "Custom EQ" })
                        showSaveDialog = false
                    },
                ) { Text("Saxla") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Ləğv et") }
            },
        )
    }

    if (showPresetPicker) {
        AlertDialog(
            onDismissRequest = { showPresetPicker = false },
            title = { Text("EQ Preseti Seç") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.take(16).forEach { preset ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (preset.id == config.activePresetId) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onApplyPreset(preset)
                                    showPresetPicker = false
                                }
                                .padding(vertical = 2.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(preset.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (preset.isBuiltIn) "Hazır" else "İstifadəçi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetPicker = false }) { Text("Bağla") }
            },
        )
    }
}

@Composable
private fun VerticalEqBandColumn(
    band: GraphicEqBand,
    supported: Boolean,
    masterEnabled: Boolean,
    onGainChange: (Float) -> Unit,
    onToggleEnabled: () -> Unit,
    onRequestNumericInput: () -> Unit,
) {
    val active = supported && masterEnabled && band.enabled
    Column(
        modifier = Modifier.width(54.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Gain value (tap for exact numeric entry)
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(onClick = onRequestNumericInput),
        ) {
            Text(
                text = String.format(Locale.US, "%+.1f", band.gainDb),
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            )
        }

        // True rotated vertical slider
        Box(
            modifier = Modifier
                .height(176.dp)
                .width(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Slider(
                value = band.gainDb,
                onValueChange = onGainChange,
                valueRange = -12f..12f,
                enabled = supported,
                modifier = Modifier
                    .graphicsLayer {
                        rotationZ = 270f
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            Constraints(
                                minWidth = constraints.minHeight,
                                maxWidth = constraints.maxHeight,
                                minHeight = constraints.minWidth,
                                maxHeight = constraints.maxWidth,
                            ),
                        )
                        layout(placeable.height, placeable.width) {
                            placeable.place(
                                -(placeable.width - placeable.height) / 2,
                                -(placeable.height - placeable.width) / 2,
                            )
                        }
                    }
                    .width(170.dp)
                    .height(48.dp)
                    .testTag("graphic_band_slider_${band.index}"),
            )
        }

        Text(
            text = formatHzLabel(band.frequencyHz),
            style = MaterialTheme.typography.labelSmall,
            color = if (supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            maxLines = 1,
        )

        // Band Enable/Disable toggle button
        Surface(
            shape = CircleShape,
            color = when {
                !supported -> MaterialTheme.colorScheme.errorContainer
                band.enabled -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(28.dp)
                .clip(CircleShape)
                .clickable(enabled = supported, onClick = onToggleEnabled),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (!supported) "X" else if (band.enabled) "ON" else "OFF",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}
