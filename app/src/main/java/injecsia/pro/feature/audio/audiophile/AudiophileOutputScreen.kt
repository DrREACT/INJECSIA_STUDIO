package injecsia.pro.feature.audio.audiophile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.AudiophileSettingsSection
import injecsia.pro.core.model.BitPerfectStatusCode

@Composable
fun AudiophileOutputScreen(
    viewModel: AudiophileViewModel,
    onBack: () -> Unit,
    onOpenPathInspector: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by viewModel.configuration.collectAsStateWithLifecycle()
    val outputDevices by viewModel.outputDevices.collectAsStateWithLifecycle()
    val activeDevice by viewModel.activeDevice.collectAsStateWithLifecycle()
    val connectedUsbDacs by viewModel.connectedUsbDacs.collectAsStateWithLifecycle()
    val savedProfiles by viewModel.savedDeviceProfiles.collectAsStateWithLifecycle()
    val outputPlan by viewModel.outputPlan.collectAsStateWithLifecycle()
    val bitPerfectEval by viewModel.bitPerfectEvaluation.collectAsStateWithLifecycle()
    val lastMixerOutcome by viewModel.lastMixerOutcome.collectAsStateWithLifecycle()
    val inspection by viewModel.pathInspection.collectAsStateWithLifecycle()
    val dsdAnalysis by viewModel.dsdAnalysis.collectAsStateWithLifecycle()
    val notice by viewModel.noticeMessage.collectAsStateWithLifecycle()
    val selectedSection by viewModel.selectedSection.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshDevices()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("audiophile_output_screen"),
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
                    title = "Audiophile Engine & Output",
                    subtitle = "Hi-Res PCM • USB DAC • Bit-Perfect • Sinc Resampler • Path Inspector",
                    onBackClick = onBack,
                    backTestTag = "audiophile_output_back",
                )
            }

            notice?.let { msg ->
                item {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::dismissNotice) {
                                Text("Bağla")
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeDevice?.deviceName ?: "Aktiv çıxış qurğusu tapılmadı",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${outputPlan.requestedSampleRateHz} Hz • ${outputPlan.requestedBitDepthNumber}-bit • " +
                                        if (config.automaticOutputEnabled) "Automatic Route" else "Manual Route",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = bitPerfectEval.status.labelAz,
                                containerColor = if (bitPerfectEval.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (bitPerfectEval.status == BitPerfectStatusCode.FRAMEWORK_ACCEPTED) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenPathInspector,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("audiophile_header_inspector_button"),
                        ) {
                            Text("Audio Path Inspector-a Bax (6 Mərhələ)")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudiophileSettingsSection.entries.forEach { sec ->
                        FilterChip(
                            selected = selectedSection == sec,
                            onClick = { viewModel.selectSection(sec) },
                            label = { Text("${sec.order}. ${sec.titleAz}") },
                            modifier = Modifier.testTag("audiophile_tab_${sec.name.lowercase()}"),
                        )
                    }
                }
            }

            item {
                when (selectedSection) {
                    AudiophileSettingsSection.AUTOMATIC_OUTPUT -> AutomaticOutputSection(
                        config = config,
                        outputDevices = outputDevices,
                        activeDevice = activeDevice,
                        onToggleAuto = viewModel::setAutomaticOutputEnabled,
                        onSelectDevice = viewModel::selectOutputDeviceManually,
                        onRefresh = viewModel::refreshDevices,
                    )

                    AudiophileSettingsSection.HI_RES_PCM -> HiResPcmSection(
                        config = config,
                        activeDevice = activeDevice,
                        supportedRates = viewModel.availableSampleRatesForActiveDevice(),
                        supportedBitDepths = viewModel.availableBitDepthsForActiveDevice(),
                        outputPlan = outputPlan,
                        onSelectHiResMode = viewModel::setHiResMode,
                        onSelectSampleRate = viewModel::setManualOutputSampleRate,
                        onSelectBitDepth = viewModel::setOutputBitDepth,
                    )

                    AudiophileSettingsSection.USB_DAC -> UsbDacSection(
                        config = config,
                        connectedUsbDacs = connectedUsbDacs,
                        activeDevice = activeDevice,
                        savedProfiles = savedProfiles,
                        lastMixerOutcome = lastMixerOutcome,
                        isApi34 = viewModel.isApi34Available,
                        onSelectBehavior = viewModel::setPreferredMixerBehavior,
                        onApplyMixer = viewModel::applyMixerAttributesNow,
                        onResetMixer = viewModel::resetPreferredMixerAttributes,
                        onSaveProfile = viewModel::saveCurrentDeviceProfile,
                        onDeleteProfile = viewModel::deleteDeviceProfile,
                    )

                    AudiophileSettingsSection.BIT_PERFECT -> BitPerfectSection(
                        config = config,
                        evaluation = bitPerfectEval,
                        onToggleBitPerfect = viewModel::setBitPerfectEnabled,
                        onToggleDop = viewModel::setDopRequestedWhenSupported,
                    )

                    AudiophileSettingsSection.RESAMPLER -> ResamplerSection(
                        config = config,
                        outputPlan = outputPlan,
                        onSelectMode = viewModel::setResamplerMode,
                        onSelectAlgorithm = viewModel::setResamplerAlgorithm,
                    )

                    AudiophileSettingsSection.DITHER -> DitherSection(
                        config = config,
                        outputPlan = outputPlan,
                        onToggleDither = viewModel::setDitherEnabled,
                        onToggleTpdf = viewModel::setTpdfEnabled,
                        onToggleNoiseShaping = viewModel::setNoiseShapingEnabled,
                    )

                    AudiophileSettingsSection.OUTPUT_DIAGNOSTICS -> OutputDiagnosticsSection(
                        inspection = inspection,
                        dsdAnalysis = dsdAnalysis,
                        onOpenPathInspector = onOpenPathInspector,
                        onInspectDsdFile = viewModel::inspectPickedDsdUri,
                    )
                }
            }
        }
    }
}
