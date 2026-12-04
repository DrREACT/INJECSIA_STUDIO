package injecsia.pro.feature.audio.dsp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.CompressorState
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.LimiterState
import injecsia.pro.core.model.MultibandExpansionSpec
import injecsia.pro.core.model.PreampGainState
import injecsia.pro.core.model.SoftClipperState
import java.util.Locale

@Composable
fun PreampAndGainSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    onUpdatePreamp: (PreampGainState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preamp = config.preamp
    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_preamp_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (telemetry.clippingWarning) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Clipping Xəbərdarlığı: Müsbət gain/EQ artımı (${String.format(Locale.US, "+%.1f dB", telemetry.estimatedPositiveGainDb)}) rəqəmsal overload yarada bilər. Auto Gain Compensation və ya Limiter aktiv saxlayın.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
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
                Text("Çıxış Səviyyəsi Monitorinqi (Digital PCM)", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Qeyd: Bu yalnız DSP daxili rəqəmsal qazancdır (Android sistem/hardware səs səviyyəsini idarə etmir).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val inNorm = ((telemetry.peakInputDb + 60f) / 60f).coerceIn(0f, 1f)
                val outNorm = ((telemetry.peakOutputDb + 60f) / 60f).coerceIn(0f, 1f)
                Text("Input Peak: ${String.format(Locale.US, "%.1f dBFS", telemetry.peakInputDb)}", style = MaterialTheme.typography.labelSmall)
                LinearProgressIndicator(progress = { inNorm }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Output Peak: ${String.format(Locale.US, "%.1f dBFS", telemetry.peakOutputDb)} • Clipped: ${telemetry.clippedSamplesCount}",
                    style = MaterialTheme.typography.labelSmall,
                )
                LinearProgressIndicator(
                    progress = { outNorm },
                    color = if (telemetry.clippingWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledDspSlider(
                    title = "Master Preamp Gain (-24..+12 dB)",
                    value = preamp.preampDb,
                    range = -24f..12f,
                    unit = "dB",
                    onChange = { onUpdatePreamp(preamp.copy(preampDb = it)) },
                )
                LabeledDspSlider(
                    title = "EQ Preamp (-24..+12 dB)",
                    value = preamp.eqPreampDb,
                    range = -24f..12f,
                    unit = "dB",
                    onChange = { onUpdatePreamp(preamp.copy(eqPreampDb = it)) },
                )
                LabeledDspSlider(
                    title = "Input Gain (-24..+12 dB)",
                    value = preamp.inputGainDb,
                    range = -24f..12f,
                    unit = "dB",
                    onChange = { onUpdatePreamp(preamp.copy(inputGainDb = it)) },
                )
                LabeledDspSlider(
                    title = "Output Gain (-24..+12 dB)",
                    value = preamp.outputGainDb,
                    range = -24f..12f,
                    unit = "dB",
                    onChange = { onUpdatePreamp(preamp.copy(outputGainDb = it)) },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Automatic Gain Compensation", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Aktiv kompensasiya: ${String.format(Locale.US, "%+.1f dB", telemetry.autoGainCompensationDb)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preamp.autoGainCompensation,
                        onCheckedChange = { onUpdatePreamp(preamp.copy(autoGainCompensation = it)) },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("A/B Bypass Loudness Match", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "A/B müqayisəsində səs səviyyəsi fərqini tarazlamaq üçün referens rejimi",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preamp.loudnessMatchOnBypass,
                        onCheckedChange = { onUpdatePreamp(preamp.copy(loudnessMatchOnBypass = it)) },
                    )
                }
            }
        }
    }
}

@Composable
fun DynamicsSection(
    config: DspConfiguration,
    telemetry: DspTelemetrySnapshot,
    onUpdateCompressor: (CompressorState) -> Unit,
    onUpdateLimiter: (LimiterState) -> Unit,
    onUpdateSoftClipper: (SoftClipperState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val comp = config.compressor
    val lim = config.limiter
    val sc = config.softClipper

    Column(
        modifier = modifier.fillMaxWidth().testTag("dsp_dynamics_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Single-Band Dynamics & Protection", style = MaterialTheme.typography.titleSmall)
                    StatusPill(text = "GR: -${String.format(Locale.US, "%.1f", telemetry.compressorGainReductionDb)} dB")
                }
                Text(
                    text = "Compressor dinamik diapazonu sıxır; Limiter zəncir sonundakı yüksək rəqəmsal pikləri Ceiling altında tutur (mütləq 0-clip zəmanəti vermir); Soft Clipper ayrıca harmonik yumşaq doyma əyrisi tətbiq edir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 1. Single-Band Compressor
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
                    Text("Compressor (Single-Band)", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = comp.enabled,
                        onCheckedChange = { onUpdateCompressor(comp.copy(enabled = it)) },
                        modifier = Modifier.testTag("dynamics_comp_switch"),
                    )
                }
                LabeledDspSlider("Threshold", comp.thresholdDb, -60f..0f, "dB") {
                    onUpdateCompressor(comp.copy(thresholdDb = it))
                }
                LabeledDspSlider("Ratio", comp.ratio, 1f..20f, ":1") {
                    onUpdateCompressor(comp.copy(ratio = it))
                }
                LabeledDspSlider("Attack", comp.attackMs, 0.5f..250f, "ms") {
                    onUpdateCompressor(comp.copy(attackMs = it))
                }
                LabeledDspSlider("Release", comp.releaseMs, 10f..2000f, "ms") {
                    onUpdateCompressor(comp.copy(releaseMs = it))
                }
                LabeledDspSlider("Knee", comp.kneeDb, 0f..24f, "dB") {
                    onUpdateCompressor(comp.copy(kneeDb = it))
                }
                LabeledDspSlider("Makeup Gain", comp.makeupGainDb, -12f..24f, "dB") {
                    onUpdateCompressor(comp.copy(makeupGainDb = it))
                }
            }
        }

        // 2. Peak Limiter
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
                    Text("Peak Limiter", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = lim.enabled,
                        onCheckedChange = { onUpdateLimiter(lim.copy(enabled = it)) },
                        modifier = Modifier.testTag("dynamics_limiter_switch"),
                    )
                }
                LabeledDspSlider("Threshold", lim.thresholdDb, -24f..0f, "dB") {
                    onUpdateLimiter(lim.copy(thresholdDb = it))
                }
                LabeledDspSlider("Ceiling", lim.ceilingDb, -12f..0f, "dB") {
                    onUpdateLimiter(lim.copy(ceilingDb = it))
                }
                LabeledDspSlider("Release", lim.releaseMs, 5f..500f, "ms") {
                    onUpdateLimiter(lim.copy(releaseMs = it))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Clipping Protection (Hard Ceiling Clamp)", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = lim.clippingProtectionEnabled,
                        onCheckedChange = { onUpdateLimiter(lim.copy(clippingProtectionEnabled = it)) },
                    )
                }
            }
        }

        // 3. Soft Clipper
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
                        Text("Soft Clipper (Non-Linear Saturation)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Limiter-dən fərqli olaraq siqnalı tanh əyrisi ilə yumşaq şəkildə kəsir.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = sc.enabled,
                        onCheckedChange = { onUpdateSoftClipper(sc.copy(enabled = it)) },
                        modifier = Modifier.testTag("dynamics_soft_clipper_switch"),
                    )
                }
                LabeledDspSlider("Drive", sc.driveDb, 0f..18f, "dB") {
                    onUpdateSoftClipper(sc.copy(driveDb = it))
                }
                LabeledDspSlider("Saturation Threshold", sc.thresholdDb, -12f..0f, "dB") {
                    onUpdateSoftClipper(sc.copy(thresholdDb = it))
                }
            }
        }

        // Multiband Extensibility Note (Section 8.4 — honest architectural note, not fake UI)
        val spec = MultibandExpansionSpec()
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Multiband Dynamics (${spec.plannedBandCount}-band @ ${spec.crossoverFrequenciesHz.joinToString("/")} Hz): ${spec.phaseStatusNote}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
fun LabeledDspSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(
                text = if (unit.isEmpty()) String.format(Locale.US, "%.2f", value)
                else String.format(Locale.US, "%.1f %s", value, unit),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
        )
    }
}
