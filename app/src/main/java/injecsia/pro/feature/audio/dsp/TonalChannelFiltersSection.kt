package injecsia.pro.feature.audio.dsp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.ChannelControlState
import injecsia.pro.core.model.DedicatedFiltersState
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.FilterSlope
import injecsia.pro.core.model.FilterStageConfig
import injecsia.pro.core.model.TonalControlState
import java.util.Locale

@Composable
fun TonalControlSection(
    config: DspConfiguration,
    onUpdateTonal: (TonalControlState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = config.tonal
    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_tonal_section"),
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
                    Text("Bass, Treble & Tonal Control", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "EQ və PEQ ilə eyni DSP zəncirində işləyir (ikiqat tətbiq olmadan).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = t.enabled,
                    onCheckedChange = { onUpdateTonal(t.copy(enabled = it)) },
                    modifier = Modifier.testTag("tonal_master_switch"),
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledDspSlider("Bass Boost", t.bassBoostDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(bassBoostDb = it))
                }
                LabeledDspSlider("Treble Boost", t.trebleBoostDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(trebleBoostDb = it))
                }
                LabeledDspSlider("Sub-bass (45 Hz)", t.subBassDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(subBassDb = it))
                }
                LabeledDspSlider("Mid-bass (115 Hz)", t.midBassDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(midBassDb = it))
                }
                LabeledDspSlider("Midrange (900 Hz)", t.midrangeDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(midrangeDb = it))
                }
                LabeledDspSlider("Presence (3.5 kHz)", t.presenceDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(presenceDb = it))
                }
                LabeledDspSlider("Brilliance (10.5 kHz)", t.brillianceDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(brillianceDb = it))
                }
                LabeledDspSlider("Low Shelf (95 Hz)", t.lowShelfDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(lowShelfDb = it))
                }
                LabeledDspSlider("High Shelf (7.8 kHz)", t.highShelfDb, -12f..12f, "dB") {
                    onUpdateTonal(t.copy(highShelfDb = it))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Loudness Compensation", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = t.loudnessCompensationEnabled,
                        onCheckedChange = { onUpdateTonal(t.copy(loudnessCompensationEnabled = it)) },
                    )
                }
                if (t.loudnessCompensationEnabled) {
                    LabeledDspSlider("Loudness İntensivliyi", t.loudnessIntensityPercent, 0f..100f, "%") {
                        onUpdateTonal(t.copy(loudnessIntensityPercent = it))
                    }
                }
            }
        }
    }
}

@Composable
fun ChannelControlSection(
    config: DspConfiguration,
    onUpdateChannel: (ChannelControlState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = config.channel
    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_channel_section"),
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
                    Text("Channel & Stereo Processing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Mid/Side stereo genişliyi, All-Pass/Haas mono-to-stereo və faza emalı real PCM sample-lar üzərində aparılır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = c.enabled,
                    onCheckedChange = { onUpdateChannel(c.copy(enabled = it)) },
                    modifier = Modifier.testTag("channel_master_switch"),
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledDspSlider("Left / Right Balance (-1 L .. +1 R)", c.balance, -1f..1f, "") {
                    onUpdateChannel(c.copy(balance = it))
                }
                LabeledDspSlider("Left Channel Gain", c.leftGainDb, -12f..12f, "dB") {
                    onUpdateChannel(c.copy(leftGainDb = it))
                }
                LabeledDspSlider("Right Channel Gain", c.rightGainDb, -12f..12f, "dB") {
                    onUpdateChannel(c.copy(rightGainDb = it))
                }
                LabeledDspSlider("Stereo Width (Mid/Side: 0 = Mono, 1 = Original, 2 = Wide)", c.stereoWidth, 0f..2f, "x") {
                    onUpdateChannel(c.copy(stereoWidth = it))
                }

                ChannelToggleRow("Stereo-to-Mono", c.stereoToMono) {
                    onUpdateChannel(c.copy(stereoToMono = it, monoToStereo = if (it) false else c.monoToStereo))
                }
                ChannelToggleRow("Mono-to-Stereo (All-Pass + Haas Decorrelation)", c.monoToStereo) {
                    onUpdateChannel(c.copy(monoToStereo = it, stereoToMono = if (it) false else c.stereoToMono))
                }
                ChannelToggleRow("Left / Right Channel Swap", c.swapChannels) {
                    onUpdateChannel(c.copy(swapChannels = it))
                }
                ChannelToggleRow("Left Channel Phase Inversion (180°)", c.invertLeftPhase) {
                    onUpdateChannel(c.copy(invertLeftPhase = it))
                }
                ChannelToggleRow("Right Channel Phase Inversion (180°)", c.invertRightPhase) {
                    onUpdateChannel(c.copy(invertRightPhase = it))
                }
            }
        }
    }
}

@Composable
private fun ChannelToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DedicatedFiltersSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    onUpdateFilters: (DedicatedFiltersState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val f = config.filters
    val maxFreq = (telemetry.activeSampleRateHz * 0.48f).coerceAtLeast(18000f)

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_filters_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Subsonic, High-Pass, Low-Pass və Ultrasonic filtrləri aktiv sample rate (${telemetry.activeSampleRateHz} Hz) və Nyquist limitinə (${telemetry.activeSampleRateHz / 2} Hz) uyğun hesablanır. Fiziki dinamik və ya qulaqlıq qorunmasına dair zəmanət verilmir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }

        FilterStageCard(
            title = "Subsonic Filter (High-Pass)",
            stage = f.subsonic,
            freqRange = 10f..80f,
            nyquistHz = telemetry.activeSampleRateHz * 0.5,
            onChange = { onUpdateFilters(f.copy(subsonic = it)) },
        )
        FilterStageCard(
            title = "High-Pass Filter",
            stage = f.highPass,
            freqRange = 20f..500f,
            nyquistHz = telemetry.activeSampleRateHz * 0.5,
            onChange = { onUpdateFilters(f.copy(highPass = it)) },
        )
        FilterStageCard(
            title = "Low-Pass Filter",
            stage = f.lowPass,
            freqRange = 1000f..maxFreq.coerceAtMost(22000f),
            nyquistHz = telemetry.activeSampleRateHz * 0.5,
            onChange = { onUpdateFilters(f.copy(lowPass = it)) },
        )
        FilterStageCard(
            title = "Ultrasonic Filter (Low-Pass)",
            stage = f.ultrasonic,
            freqRange = 18000f..maxFreq.coerceAtLeast(19000f),
            nyquistHz = telemetry.activeSampleRateHz * 0.5,
            onChange = { onUpdateFilters(f.copy(ultrasonic = it)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterStageCard(
    title: String,
    stage: FilterStageConfig,
    freqRange: ClosedFloatingPointRange<Float>,
    nyquistHz: Double,
    onChange: (FilterStageConfig) -> Unit,
) {
    val supported = stage.frequencyHz < nyquistHz * 0.98
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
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
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (supported) "${String.format(Locale.US, "%.0f Hz", stage.frequencyHz)} • ${stage.slope.label}"
                        else "Nyquist limitindən (${nyquistHz.toInt()} Hz) yuxarıdır — ötürülür",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (supported) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
                Switch(
                    checked = stage.enabled,
                    onCheckedChange = { onChange(stage.copy(enabled = it)) },
                )
            }
            LabeledDspSlider(
                title = "Tezlik (Hz)",
                value = stage.frequencyHz.coerceIn(freqRange.start, freqRange.endInclusive),
                range = freqRange,
                unit = "Hz",
                onChange = { onChange(stage.copy(frequencyHz = it)) },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterSlope.entries.forEach { slope ->
                    FilterChip(
                        selected = stage.slope == slope,
                        onClick = { onChange(stage.copy(slope = slope)) },
                        label = { Text(slope.label) },
                    )
                }
            }
        }
    }
}
