package injecsia.pro.feature.audio.audiophile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InfoKeyValueCard
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.BitPerfectStatusCode

@Composable
fun AudioPathInspectorScreen(
    viewModel: AudiophileViewModel,
    onBack: () -> Unit,
    onOpenAudiophileSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inspection by viewModel.pathInspection.collectAsStateWithLifecycle()

    val dsdPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.inspectPickedDsdUri(uri) }

    LaunchedEffect(Unit) {
        viewModel.refreshDevices()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audio_path_inspector_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Audio Path Inspector",
                    subtitle = "Real-time siqnal yolu: SOURCE → DECODER → DSP → RESAMPLER → ANDROID → DAC",
                    onBackClick = onBack,
                    backTestTag = "path_inspector_back",
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = viewModel::refreshDevices,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Yolu Yenilə")
                    }
                    Button(
                        onClick = onOpenAudiophileSettings,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Çıxış Ayarları")
                    }
                }
            }

            // Visual 6-Node Signal Chain
            item {
                AudiophileSectionCard(title = "Siqnal Zənciri (Signal Chain)") {
                    inspection.pathNodes.forEachIndexed { idx, node ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (node.isActiveOrModified) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (node.isActiveOrModified) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(node.stageTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(node.summary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (idx < inspection.pathNodes.lastIndex) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDownward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Bit-Perfect Honest Verification Card
            item {
                val bp = inspection.bitPerfectEvaluation
                AudiophileSectionCard(title = "Bit-Perfect Status") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = bp.status.labelAz,
                            containerColor = if (bp.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            contentColor = if (bp.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                        )
                        StatusPill(
                            text = "Hardware Verify: ${bp.secondaryVerificationStatus.labelAz}",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(bp.status.detailAz, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (bp.blockingReasons.isNotEmpty()) {
                        Text(
                            text = "Bloklama səbəbləri: ${bp.blockingReasons.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            // 1) Source Card
            item {
                Text("Mənbə (Source)", style = MaterialTheme.typography.titleMedium)
                InfoKeyValueCard(
                    rows = listOf(
                        "Fayl" to inspection.source.fileName,
                        "Source Codec / Container" to "${inspection.source.sourceCodec} / ${inspection.source.sourceContainer}",
                        "Source Bitrate" to (inspection.source.sourceBitrateKbps?.let { "$it kbps" } ?: "Unknown"),
                        "Source Sample Rate" to (inspection.source.sourceSampleRateHz?.let { "$it Hz" } ?: "Unknown"),
                        "Source Bit Depth" to (inspection.source.sourceBitDepth?.let { "$it-bit" } ?: "Unknown"),
                        "Channels" to (inspection.source.sourceChannels?.let { "$it kanal" } ?: "Unknown"),
                    ),
                )
            }

            // 2) Decoder Card
            item {
                Text("Dekoder (Decoder)", style = MaterialTheme.typography.titleMedium)
                InfoKeyValueCard(
                    rows = listOf(
                        "Decoder Name" to inspection.decoder.decoderName,
                        "Decoded PCM Format" to inspection.decoder.decodedPcmFormat,
                        "Decoded Sample Rate / Bits" to "${inspection.decoder.decodedSampleRateHz ?: "Unknown"} Hz • ${inspection.decoder.decodedBitDepth ?: "Unknown"}-bit",
                        "Decoder Status" to inspection.decoder.decoderStatus,
                    ),
                )
            }

            // 3) DSP Chain Card
            item {
                Text("DSP Zənciri (Processing)", style = MaterialTheme.typography.titleMedium)
                InfoKeyValueCard(
                    rows = listOf(
                        "DSP Status" to if (inspection.dsp.dspActive) "Aktiv (siqnal emal edilir)" else "Bypass / Deaktiv",
                        "Graphic EQ" to inspection.dsp.graphicEqSummary,
                        "Parametric EQ" to inspection.dsp.parametricEqSummary,
                        "Preamp / Gain" to inspection.dsp.preampSummary,
                        "Resampler" to inspection.dsp.resamplerSummary,
                        "Dynamics (Comp/Limiter)" to inspection.dsp.dynamicsSummary,
                        "Dither" to inspection.dsp.ditherSummary,
                    ),
                )
            }

            // 4) Output Route Card
            item {
                Text("Çıxış Yolu (Output & Framework)", style = MaterialTheme.typography.titleMedium)
                InfoKeyValueCard(
                    rows = listOf(
                        "Selected Audio Device" to inspection.output.selectedAudioDevice,
                        "Output Device Type" to inspection.output.outputDeviceType,
                        "Requested Rate / Bit Depth" to "${inspection.output.requestedSampleRateHz ?: "Unknown"} Hz • ${inspection.output.requestedBitDepth}",
                        "Channel Configuration" to inspection.output.requestedChannelConfig,
                        "Preferred Mixer Attributes" to inspection.output.preferredMixerAttributes,
                        "Mixer Behavior" to inspection.output.mixerBehavior,
                        "Audio Output Status" to inspection.output.audioOutputStatus,
                    ),
                )
            }

            // 5) DAC Info Card
            item {
                Text("DAC Məlumatları", style = MaterialTheme.typography.titleMedium)
                InfoKeyValueCard(
                    rows = listOf(
                        "DAC Device Name" to inspection.dac.dacDeviceName,
                        "Manufacturer / Product" to "${inspection.dac.manufacturer} / ${inspection.dac.productName}",
                        "Supported Output Formats" to inspection.dac.supportedOutputFormats,
                        "Supported Sample Rates" to inspection.dac.supportedSampleRates,
                        "Bit-Perfect Availability" to inspection.dac.bitPerfectAvailability,
                        "Current Mixer Config" to inspection.dac.currentMixerConfiguration,
                    ),
                )
            }

            // 6) DSD / DSF / DFF Diagnostics Card
            item {
                AudiophileSectionCard(title = "DSD / DSF / DFF & DoP Diaqnostikası") {
                    OutlinedButton(
                        onClick = { dsdPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(".dsf və ya .dff fayl seçib başlığını yoxla")
                    }

                    val dsd = inspection.dsdAnalysis
                    if (dsd == null) {
                        Text(
                            text = "Hazırda DSD fayl seçilməyib. Pure JVM mühitində native DSD/DSD-to-PCM dekoderi yoxdur (NDK/C++/FFmpeg qadağandır); seçilən faylların real DSD başlığı yoxlanılır və playback statusu dürüst şəkildə BLOCKED göstərilir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        InfoKeyValueCard(
                            rows = listOf(
                                "DSD Format / Tier" to "${dsd.formatType.label} • ${dsd.rateTier.label}",
                                "DSD Rate / Channels" to "${dsd.dsdSampleRateHz} Hz • ${dsd.channelCount} ch",
                                "Native DSD Playback" to dsd.nativePlaybackStatus,
                                "DSD-to-PCM" to dsd.dsdToPcmStatus,
                                "DoP Status" to dsd.dopStatus,
                                "Qeyd" to dsd.validationNote,
                            ),
                        )
                    }
                }
            }
        }
    }
}
