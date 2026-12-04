package injecsia.pro.feature.audio.audiophile

import android.net.Uri
import android.os.Build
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import injecsia.pro.audiophile.MixerApplyOutcome
import injecsia.pro.audiophile.ResolvedOutputPlan
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudioPathInspection
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.BitPerfectEvaluation
import injecsia.pro.core.model.BitPerfectStatusCode
import injecsia.pro.core.model.DsdFileAnalysis
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.OutputDeviceProfile
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode

@Composable
internal fun AutomaticOutputSection(
    config: AudiophileConfiguration,
    outputDevices: List<OutputDeviceInfo>,
    activeDevice: OutputDeviceInfo?,
    onToggleAuto: (Boolean) -> Unit,
    onSelectDevice: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    AudiophileSectionCard(title = "1. Automatic Output (AudioDeviceCallback)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Avtomatik çıxış seçimi", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Prioritet: USB DAC → Simli qulaqlıq → HDMI → Bluetooth → Dinamik",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.automaticOutputEnabled,
                onCheckedChange = onToggleAuto,
                modifier = Modifier.testTag("audiophile_auto_output_switch"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Aşkarlanmış çıxış qurğuları (${outputDevices.size})",
                style = MaterialTheme.typography.labelLarge,
            )
            OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Yenilə")
            }
        }

        if (outputDevices.isEmpty()) {
            Text(
                "Heç bir çıxış qurğusu siyahılanmadı.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            outputDevices.forEach { dev ->
                val isSelected = activeDevice?.deviceKey == dev.deviceKey
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectDevice(dev.deviceKey) },
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onSelectDevice(dev.deviceKey) },
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(dev.deviceName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Rates: ${
                                    dev.supportedSampleRates.takeIf { it.isNotEmpty() }
                                        ?.joinToString(", ") { "${it / 1000.0}k".removeSuffix(".0") }
                                        ?: "Sistem defolt"
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Formats: ${dev.supportedPcmLabels.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Unknown"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (dev.isUsbDevice) {
                            Icon(Icons.Outlined.Usb, contentDescription = "USB DAC", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HiResPcmSection(
    config: AudiophileConfiguration,
    activeDevice: OutputDeviceInfo?,
    supportedRates: List<Int>,
    supportedBitDepths: List<OutputBitDepthOption>,
    outputPlan: ResolvedOutputPlan,
    onSelectHiResMode: (HiResMode) -> Unit,
    onSelectSampleRate: (Int?) -> Unit,
    onSelectBitDepth: (OutputBitDepthOption) -> Unit,
) {
    AudiophileSectionCard(title = "2. Hi-Res PCM Output") {
        Text(
            text = outputPlan.explanationAz,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )

        HiResMode.entries.forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectHiResMode(mode) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = config.hiResMode == mode,
                    onClick = { onSelectHiResMode(mode) },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.labelAz, style = MaterialTheme.typography.titleSmall)
                    Text(mode.descriptionAz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text(
            text = "Təsdiqlənmiş Sample Rate siyahısı (${activeDevice?.deviceName ?: "Cihaz seçilməyib"})",
            style = MaterialTheme.typography.labelLarge,
        )
        if (supportedRates.isEmpty()) {
            Text(
                text = "Aktiv cihaz ayrıca sample rate siyahısı bildirmir (Android AudioTrack standart tezlik istifadə edir).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = config.manualOutputSampleRateHz == null,
                    onClick = { onSelectSampleRate(null) },
                    label = { Text("Auto") },
                )
                supportedRates.forEach { rate ->
                    FilterChip(
                        selected = config.manualOutputSampleRateHz == rate,
                        onClick = { onSelectSampleRate(rate) },
                        label = { Text("${rate / 1000.0} kHz".removeSuffix(".0 kHz").let { if (it.endsWith("kHz")) it else "${rate} Hz" }) },
                    )
                }
            }
        }

        Text("Bit Depth seçimi", style = MaterialTheme.typography.labelLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            supportedBitDepths.forEach { opt ->
                FilterChip(
                    selected = config.ditherConfig.outputBitDepth == opt,
                    onClick = { onSelectBitDepth(opt) },
                    label = { Text(opt.labelAz) },
                )
            }
        }
    }
}

@Composable
internal fun UsbDacSection(
    config: AudiophileConfiguration,
    connectedUsbDacs: List<OutputDeviceInfo>,
    activeDevice: OutputDeviceInfo?,
    savedProfiles: List<OutputDeviceProfile>,
    lastMixerOutcome: MixerApplyOutcome?,
    isApi34: Boolean,
    onSelectBehavior: (MixerBehaviorMode) -> Unit,
    onApplyMixer: () -> Unit,
    onResetMixer: () -> Unit,
    onSaveProfile: () -> Unit,
    onDeleteProfile: (String) -> Unit,
) {
    AudiophileSectionCard(title = "3. USB DAC & AudioMixerAttributes") {
        if (connectedUsbDacs.isEmpty()) {
            Text(
                text = "Hazırda USB Audio / USB-C DAC qoşulmayıb. Sistem audio cihazını AudioDeviceCallback ilə izləyir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            connectedUsbDacs.forEach { dac ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(dac.deviceName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Manufacturer: ${dac.manufacturer} • Product: ${dac.productName}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Rates: ${dac.supportedSampleRates.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Unknown"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Mixer attrs (API 34+): ${dac.supportedMixerAttributes.size} • BIT_PERFECT: ${if (dac.bitPerfectMixerSupported) "Var" else "Yoxdur"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        Text(
            text = if (isApi34) {
                "Android 14+ (API ${Build.VERSION.SDK_INT}): AudioMixerAttributes dəstəklənir."
            } else {
                "Cihaz API ${Build.VERSION.SDK_INT} işlədir: AudioMixerAttributes yalnız Android 14+ (API 34+) üçün mövcuddur."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MixerBehaviorMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.preferredMixerBehavior == mode,
                    onClick = { onSelectBehavior(mode) },
                    label = { Text(mode.name) },
                    enabled = isApi34,
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onApplyMixer,
                enabled = isApi34 && activeDevice != null,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
            ) {
                Text("Mixer Tətbiq Et")
            }
            OutlinedButton(
                onClick = onResetMixer,
                enabled = isApi34 && activeDevice != null,
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
            ) {
                Text("Reset Mixer")
            }
        }

        lastMixerOutcome?.let { outcome ->
            Text(
                text = outcome.message,
                style = MaterialTheme.typography.labelSmall,
                color = if (outcome.frameworkAccepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }

        OutlinedButton(
            onClick = onSaveProfile,
            enabled = activeDevice != null,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) {
            Text("Aktiv cihaz (${activeDevice?.deviceName ?: "Yoxdur"}) üçün profili saxla")
        }

        if (savedProfiles.isNotEmpty()) {
            Text("Saxlanmış Cihaz Profilləri (DeviceKey izolyasiyalı)", style = MaterialTheme.typography.labelLarge)
            savedProfiles.forEach { prof ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(prof.deviceName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${prof.hiResMode.labelAz} • ${prof.preferredMixerBehavior.name} • ${prof.lastUsedFormatLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onDeleteProfile(prof.deviceKey) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Profili sil")
                    }
                }
            }
        }
    }
}

@Composable
internal fun BitPerfectSection(
    config: AudiophileConfiguration,
    evaluation: BitPerfectEvaluation,
    onToggleBitPerfect: (Boolean) -> Unit,
    onToggleDop: (Boolean) -> Unit,
) {
    AudiophileSectionCard(title = "4. Bit-Perfect Playback (Halal Doğrulama)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Bit-Perfect Mode", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "EQ/DSP/Resampler/Dither söndürülür (preset silinmir), səs 100% unity lock edilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.bitPerfectRequested,
                onCheckedChange = onToggleBitPerfect,
                modifier = Modifier.testTag("audiophile_bit_perfect_switch"),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                text = evaluation.status.labelAz,
                containerColor = if (evaluation.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.tertiaryContainer
                },
                contentColor = if (evaluation.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onTertiaryContainer
                },
            )
            StatusPill(
                text = "DAC Hardware Check: ${evaluation.secondaryVerificationStatus.labelAz}",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            text = evaluation.status.detailAz,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = evaluation.hardwareVolumeNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
        )

        Text("10 Məcburi Şərt Siyahısı:", style = MaterialTheme.typography.labelLarge)
        evaluation.checklistItems.forEach { (label, passed) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (passed) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = if (passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (passed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("DoP (DSD over PCM v1.1)", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Yalnız real DSD bitstream + >=176.4kHz 24/32-bit USB DAC olduqda keçərlidir (PCM-ə tətbiq edilmir).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.dopRequestedWhenSupported,
                onCheckedChange = onToggleDop,
            )
        }
    }
}

@Composable
internal fun ResamplerSection(
    config: AudiophileConfiguration,
    outputPlan: ResolvedOutputPlan,
    onSelectMode: (ResamplerMode) -> Unit,
    onSelectAlgorithm: (ResamplerAlgorithm) -> Unit,
) {
    AudiophileSectionCard(title = "5. Polyphase Windowed Sinc Resampler") {
        Text(
            text = if (config.bitPerfectRequested) {
                "Bit-Perfect aktivdir: Resampler avtomatik bypass olunub."
            } else {
                outputPlan.explanationAz
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )

        ResamplerMode.entries.forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !config.bitPerfectRequested) { onSelectMode(mode) }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = config.resamplerMode == mode,
                    enabled = !config.bitPerfectRequested,
                    onClick = { onSelectMode(mode) },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(mode.labelAz, style = MaterialTheme.typography.titleSmall)
                    Text(mode.descriptionAz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Text("Alqoritm", style = MaterialTheme.typography.labelLarge)
        ResamplerAlgorithm.entries.forEach { algo ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !config.bitPerfectRequested) { onSelectAlgorithm(algo) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = config.resamplerAlgorithm == algo,
                    enabled = !config.bitPerfectRequested,
                    onClick = { onSelectAlgorithm(algo) },
                )
                Text(algo.labelAz, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun DitherSection(
    config: AudiophileConfiguration,
    outputPlan: ResolvedOutputPlan,
    onToggleDither: (Boolean) -> Unit,
    onToggleTpdf: (Boolean) -> Unit,
    onToggleNoiseShaping: (Boolean) -> Unit,
) {
    AudiophileSectionCard(title = "6. Dither & Noise Shaping") {
        Text(
            text = "Dither yalnız bit dərinliyi aşağı salındıqda (məs. 32/Float → 16/24-bit) tətbiq edilir; Bit-Perfect rejimdə işləmir.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AudiophileSwitchRow(
            title = "Dither aktiv",
            subtitle = if (outputPlan.ditherWillRun) "Hazırkı axında tətbiq olunur" else "Hazırda bypass / gözləmədə",
            checked = config.ditherConfig.enabled,
            enabled = !config.bitPerfectRequested,
            onCheckedChange = onToggleDither,
        )
        AudiophileSwitchRow(
            title = "TPDF (Triangular PDF)",
            subtitle = "Kvantlaşdırma təhrifini xəttiləşdirir",
            checked = config.ditherConfig.tpdfEnabled,
            enabled = !config.bitPerfectRequested && config.ditherConfig.enabled,
            onCheckedChange = onToggleTpdf,
        )
        AudiophileSwitchRow(
            title = "1st-Order Noise Shaping",
            subtitle = "Kvantlaşdırma səsini yüksək tezliyə yönləndirir",
            checked = config.ditherConfig.noiseShapingEnabled,
            enabled = !config.bitPerfectRequested && config.ditherConfig.enabled,
            onCheckedChange = onToggleNoiseShaping,
        )
    }
}

@Composable
internal fun OutputDiagnosticsSection(
    inspection: AudioPathInspection,
    dsdAnalysis: DsdFileAnalysis?,
    onOpenPathInspector: () -> Unit,
    onInspectDsdFile: (Uri) -> Unit,
) {
    val dsdPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onInspectDsdFile(uri) }

    AudiophileSectionCard(title = "7. Output Diagnostics & DSD Analizator") {
        Button(
            onClick = onOpenPathInspector,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("audiophile_open_inspector_button"),
        ) {
            Text("Audio Path Inspector-u aç (6 mərhələli zəncir)")
        }

        OutlinedButton(
            onClick = { dsdPicker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text(".dsf / .dff Fayl Başlığını Analiz Et")
        }

        Text(
            text = "Aktiv Çıxış: ${inspection.output.selectedAudioDevice}\n" +
                "Requested Rate: ${inspection.output.requestedSampleRateHz ?: "Unknown"} Hz • " +
                "Bit Depth: ${inspection.output.requestedBitDepth}\n" +
                "Mixer Behavior: ${inspection.output.mixerBehavior}\n" +
                "Status: ${inspection.output.audioOutputStatus}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        dsdAnalysis?.let { dsd ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${dsd.formatType.label} • ${dsd.rateTier.label}", style = MaterialTheme.typography.titleSmall)
                    Text("Rate: ${dsd.dsdSampleRateHz} Hz • Channels: ${dsd.channelCount} • ${dsd.bitsPerSample}-bit DSD", style = MaterialTheme.typography.bodySmall)
                    Text("Native Playback: ${dsd.nativePlaybackStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Text("DSD-to-PCM: ${dsd.dsdToPcmStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Text("DoP: ${dsd.dopStatus}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun AudiophileSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun AudiophileSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
