package injecsia.pro.feature.audio.dsp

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.ParametricEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParametricEqSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    selectedBandId: Long?,
    curveFrequenciesHz: List<Double>,
    compositeCurveDb: List<Float>,
    onTogglePeq: (Boolean) -> Unit,
    onAddBand: () -> Unit,
    onRemoveBand: (Long) -> Unit,
    onSelectBand: (Long) -> Unit,
    onUpdateBand: (ParametricEqBand) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeBand = config.parametricBands.firstOrNull { it.id == selectedBandId }
        ?: config.parametricBands.firstOrNull()

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_parametric_eq_section"),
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
                    Text("Parametric Equalizer (PEQ)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${config.parametricBands.size}/${DspConfiguration.USER_MAX_PEQ_BANDS} band aktiv (arxitektura 64+ band üçün hazırdır) • Sürüşdür & Redaktə et",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = config.parametricEqEnabled,
                    onCheckedChange = onTogglePeq,
                    modifier = Modifier.testTag("peq_master_switch"),
                )
            }
        }

        EqFrequencyResponseCanvas(
            frequenciesHz = curveFrequenciesHz,
            responseDb = compositeCurveDb,
            isActive = config.dspEnabled && !config.bypassActive && config.parametricEqEnabled,
            nyquistHz = telemetry.activeSampleRateHz * 0.5,
            height = 200.dp,
            peqNodes = config.parametricBands,
            selectedNodeId = activeBand?.id,
            onSelectNode = onSelectBand,
            onDragNode = { bandId, newFreqHz, newGainDb ->
                val target = config.parametricBands.firstOrNull { it.id == bandId } ?: return@EqFrequencyResponseCanvas
                onUpdateBand(
                    target.copy(
                        frequencyHz = newFreqHz.coerceIn(15f, (telemetry.activeSampleRateHz * 0.48f)),
                        gainDb = newGainDb.coerceIn(-18f, 18f),
                    ),
                )
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Bandlar (${config.parametricBands.size}/${DspConfiguration.USER_MAX_PEQ_BANDS})",
                style = MaterialTheme.typography.titleSmall,
            )
            Button(
                onClick = onAddBand,
                enabled = config.parametricBands.size < DspConfiguration.USER_MAX_PEQ_BANDS,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("peq_add_band_button"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text("Band əlavə et")
            }
        }

        if (config.parametricBands.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Parametrik band əlavə etmək üçün yuxarıdakı \"Band əlavə et\" düyməsini sıxın. Band nöqtələrini əyri üzərində sürükləyərək tezlik və gain-i dəyişə bilərsiniz.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                config.parametricBands.forEachIndexed { idx, band ->
                    FilterChip(
                        selected = activeBand?.id == band.id,
                        onClick = { onSelectBand(band.id) },
                        label = {
                            Text("B${idx + 1} ${formatHzLabel(band.frequencyHz)}Hz (${band.filterType.shortLabel})")
                        },
                    )
                }
            }

            activeBand?.let { band ->
                PeqBandEditorCard(
                    band = band,
                    maxFreqHz = (telemetry.activeSampleRateHz * 0.48f).coerceAtLeast(18000f),
                    onUpdate = onUpdateBand,
                    onDelete = { onRemoveBand(band.id) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeqBandEditorCard(
    band: ParametricEqBand,
    maxFreqHz: Float,
    onUpdate: (ParametricEqBand) -> Unit,
    onDelete: () -> Unit,
) {
    var freqText by remember(band.id, band.frequencyHz) {
        mutableStateOf(String.format(Locale.US, "%.0f", band.frequencyHz))
    }
    var gainText by remember(band.id, band.gainDb) {
        mutableStateOf(String.format(Locale.US, "%.1f", band.gainDb))
    }
    var qText by remember(band.id, band.qFactor) {
        mutableStateOf(String.format(Locale.US, "%.2f", band.qFactor))
    }
    var bwText by remember(band.id, band.qFactor) {
        mutableStateOf(String.format(Locale.US, "%.2f", band.bandwidthOctaves))
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("peq_band_editor_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(
                        checked = band.enabled,
                        onCheckedChange = { onUpdate(band.copy(enabled = it)) },
                    )
                    Text(
                        text = "${band.filterType.labelAz} • ${formatHzLabel(band.frequencyHz)} Hz",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("peq_delete_band_button"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Bandı sil", tint = MaterialTheme.colorScheme.error)
                }
            }

            Text("Filter Növü", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PeqFilterType.entries.forEach { fType ->
                    FilterChip(
                        selected = band.filterType == fType,
                        onClick = { onUpdate(band.copy(filterType = fType)) },
                        label = { Text(fType.shortLabel) },
                    )
                }
            }

            Text("Kanal Seçimi", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PeqChannelTarget.entries.forEach { target ->
                    FilterChip(
                        selected = band.channelTarget == target,
                        onClick = { onUpdate(band.copy(channelTarget = target)) },
                        label = { Text(target.labelAz) },
                    )
                }
            }

            // Numeric precision row: Frequency + Gain + Q + Bandwidth
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = freqText,
                    onValueChange = {
                        freqText = it
                        it.replace(',', '.').toFloatOrNull()?.let { f ->
                            onUpdate(band.copy(frequencyHz = f.coerceIn(15f, maxFreqHz)))
                        }
                    },
                    label = { Text("Hz") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = gainText,
                    onValueChange = {
                        gainText = it
                        it.replace(',', '.').toFloatOrNull()?.let { g ->
                            onUpdate(band.copy(gainDb = g.coerceIn(-24f, 24f)))
                        }
                    },
                    label = { Text("Gain dB") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qText,
                    onValueChange = {
                        qText = it
                        it.replace(',', '.').toFloatOrNull()?.let { q ->
                            onUpdate(band.copy(qFactor = q.coerceIn(0.1f, 24f)))
                        }
                    },
                    label = { Text("Q Factor") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = bwText,
                    onValueChange = {
                        bwText = it
                        it.replace(',', '.').toFloatOrNull()?.let { bw ->
                            onUpdate(band.copy(qFactor = ParametricEqBand.qFromBandwidthOctaves(bw)))
                        }
                    },
                    label = { Text("BW (oct)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            // Smooth Gain & Q sliders
            Text("Gain: ${String.format(Locale.US, "%+.1f dB", band.gainDb)}", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = band.gainDb.coerceIn(-18f, 18f),
                onValueChange = { onUpdate(band.copy(gainDb = it)) },
                valueRange = -18f..18f,
            )
            Text("Q Factor: ${String.format(Locale.US, "%.2f", band.qFactor)} (BW: ${String.format(Locale.US, "%.2f", band.bandwidthOctaves)} oct)", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = band.qFactor.coerceIn(0.2f, 12f),
                onValueChange = { onUpdate(band.copy(qFactor = it)) },
                valueRange = 0.2f..12f,
            )
        }
    }
}
