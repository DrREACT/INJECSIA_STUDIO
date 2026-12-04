package injecsia.pro.feature.audio.dsp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import injecsia.pro.core.model.BitPerfectCompatibilityStatus
import injecsia.pro.core.model.DspSettingsTab

/**
 * Main Professional Equalizer & DSP Studio screen, accessible directly from
 * Settings -> Audio, Now Playing, and Audio Library without breaking 4-tab/7-item navigation.
 */
@Composable
fun DspStudioScreen(
    viewModel: DspSettingsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val config by viewModel.configuration.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val compositeCurveDb by viewModel.compositeCurveDb.collectAsStateWithLifecycle()
    val selectedPeqBandId by viewModel.selectedPeqBandId.collectAsStateWithLifecycle()
    val notice by viewModel.noticeMessage.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshRoute()
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("dsp_studio_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 780.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Professional Equalizer & DSP",
                    subtitle = "Media3 Real-Time PCM Audio Processing Engine",
                    onBackClick = onBack,
                    backTestTag = "dsp_studio_back",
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
                            TextButton(onClick = viewModel::clearNotice) { Text("Bağla") }
                        }
                    }
                }
            }

            // Master DSP Enable + Instant A/B Bypass Comparison + PCM Path Telemetry
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("DSP Engine (Master)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (!config.dspEnabled) "DSP söndürülüb (Offload bərpa edilə bilər)"
                                    else if (config.bypassActive) "A/B Müqayisə: BYPASS aktiv (Orijinal siqnal)"
                                    else "Aktiv Preset: ${config.activePresetName} • ${config.activeProfileRoute.labelAz}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = config.dspEnabled,
                                onCheckedChange = viewModel::toggleDspEnabled,
                                modifier = Modifier.testTag("dsp_master_switch"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleBypass(!config.bypassActive) },
                                enabled = config.dspEnabled,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("dsp_ab_bypass_button"),
                            ) {
                                Icon(Icons.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (config.bypassActive) "A/B: Bypass (A)" else "A/B: DSP Aktiv (B)")
                            }

                            StatusPill(
                                text = if (telemetry.isPcmPathActive) {
                                    "${telemetry.activeSampleRateHz / 1000f}kHz • ${telemetry.activeChannelCount}ch"
                                } else {
                                    "PCM gözlənilir"
                                },
                            )
                        }

                        Text(
                            text = "Format: ${telemetry.activePcmEncodingLabel} • " +
                                "Offload: ${if (telemetry.isOffloadDisabledForDsp) "DSP üçün deaktiv" else "Sistem icazəli"} • " +
                                "Emal vaxtı: ${telemetry.lastProcessMicros} µs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = telemetry.bitPerfectStatus.labelAz,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (telemetry.bitPerfectStatus == BitPerfectCompatibilityStatus.DSP_ACTIVE_MODIFIED) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }

            // 9 Logical Audio Settings Sections (Section 12)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DspSettingsTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            label = { Text("${tab.order}. ${tab.titleAz}") },
                            modifier = Modifier.testTag("dsp_tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }

            item {
                when (selectedTab) {
                    DspSettingsTab.EQUALIZER -> GraphicEqSection(
                        config = config,
                        telemetry = telemetry,
                        presets = presets,
                        curveFrequenciesHz = viewModel.curveFrequenciesHz,
                        compositeCurveDb = compositeCurveDb,
                        onToggleGraphicEq = viewModel::toggleGraphicEqEnabled,
                        onSelectBandCount = viewModel::setGraphicBandCount,
                        onChangeBandGain = viewModel::updateGraphicBandGain,
                        onToggleBandEnabled = viewModel::toggleGraphicBandEnabled,
                        onResetFlat = viewModel::resetGraphicEqToFlat,
                        onApplyPreset = viewModel::applyPreset,
                        onSavePreset = viewModel::saveCurrentAsPreset,
                    )

                    DspSettingsTab.PARAMETRIC_EQ -> ParametricEqSection(
                        config = config,
                        telemetry = telemetry,
                        selectedBandId = selectedPeqBandId,
                        curveFrequenciesHz = viewModel.curveFrequenciesHz,
                        compositeCurveDb = compositeCurveDb,
                        onTogglePeq = viewModel::toggleParametricEqEnabled,
                        onAddBand = viewModel::addParametricBand,
                        onRemoveBand = viewModel::removeParametricBand,
                        onSelectBand = viewModel::selectPeqBand,
                        onUpdateBand = viewModel::updateParametricBand,
                    )

                    DspSettingsTab.PREAMP_GAIN -> PreampAndGainSection(
                        config = config,
                        telemetry = telemetry,
                        onUpdatePreamp = viewModel::updatePreamp,
                    )

                    DspSettingsTab.BASS_TREBLE -> TonalControlSection(
                        config = config,
                        onUpdateTonal = viewModel::updateTonal,
                    )

                    DspSettingsTab.CHANNEL_CONTROL -> ChannelControlSection(
                        config = config,
                        onUpdateChannel = viewModel::updateChannel,
                    )

                    DspSettingsTab.DYNAMICS -> DynamicsSection(
                        config = config,
                        telemetry = telemetry,
                        onUpdateCompressor = viewModel::updateCompressor,
                        onUpdateLimiter = viewModel::updateLimiter,
                        onUpdateSoftClipper = viewModel::updateSoftClipper,
                    )

                    DspSettingsTab.FILTERS -> DedicatedFiltersSection(
                        config = config,
                        telemetry = telemetry,
                        onUpdateFilters = viewModel::updateFilters,
                    )

                    DspSettingsTab.DSP_PROFILES -> DspProfilesSection(
                        config = config,
                        telemetry = telemetry,
                        profiles = profiles,
                        presets = presets,
                        onToggleAutoSwitch = viewModel::setAutoProfileSwitching,
                        onSelectManualProfile = viewModel::selectManualProfile,
                        onLinkPreset = viewModel::updateProfilePresetLink,
                    )

                    DspSettingsTab.PRESETS -> PresetsSection(
                        config = config,
                        presets = presets,
                        onApplyPreset = viewModel::applyPreset,
                        onCreatePreset = viewModel::saveCurrentAsPreset,
                        onRenamePreset = viewModel::renamePreset,
                        onDuplicatePreset = viewModel::duplicatePreset,
                        onDeletePreset = viewModel::deleteCustomPreset,
                        onResetBuiltIn = viewModel::resetBuiltInPreset,
                        onExportPreset = viewModel::exportCurrentPreset,
                        onImportPreset = viewModel::importPreset,
                    )
                }
            }
        }
    }
}
