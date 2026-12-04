package injecsia.pro.feature.audio.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.model.VisualizerMode
import injecsia.pro.core.model.VisualizerThemePreset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisualizerScreen(
    viewModel: VisualizerViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val frame by viewModel.frame.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.registerObserver()
        onDispose { viewModel.unregisterObserver() }
    }

    var isFullscreen by remember { mutableStateOf(settings.fullscreenMode) }
    var showOverlayControls by remember { mutableStateOf(true) }

    if (isFullscreen) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .clickable { showOverlayControls = !showOverlayControls }
                .testTag("visualizer_fullscreen_box"),
        ) {
            VisualizerCanvas(
                frame = frame,
                settings = settings,
                modifier = Modifier.fillMaxSize(),
            )
            if (showOverlayControls) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(
                        onClick = { isFullscreen = false },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            Icons.Filled.FullscreenExit,
                            contentDescription = "Tam ekrandan çıx",
                            tint = Color.White,
                        )
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .widthIn(max = 520.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playbackState.currentTrack?.title ?: "Aktiv trek yoxdur",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                            )
                            Text(
                                text = settings.activeMode.displayNameAz,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        IconButton(onClick = viewModel::previousTrack) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Əvvəlki", tint = Color.White)
                        }
                        FilledIconButton(onClick = viewModel::togglePlayPause) {
                            Icon(
                                if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Oxut / Fasilə",
                            )
                        }
                        IconButton(onClick = viewModel::nextTrack) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Növbəti", tint = Color.White)
                        }
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("visualizer_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Professional Audio Visualizer",
                    subtitle = "22 real-time FFT, Waveform & VU rejimi",
                    onBackClick = onBack,
                    backTestTag = "visualizer_back",
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Real-time Visualizer mühərriki", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (settings.enabled) {
                                    "Aktiv • Yalnız ekran açıq olduqda FFT hesablanır"
                                } else {
                                    "Bağlı • Sıfır CPU / Sıfır yaddaş sərfiyyatı"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = viewModel::setEnabled,
                            modifier = Modifier.testTag("visualizer_enable_switch"),
                        )
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(MaterialTheme.shapes.large),
                ) {
                    VisualizerCanvas(
                        frame = frame,
                        settings = settings,
                        modifier = Modifier.fillMaxSize(),
                    )
                    IconButton(
                        onClick = { isFullscreen = true },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            Icons.Filled.Fullscreen,
                            contentDescription = "Tam ekran",
                            tint = Color.White,
                        )
                    }
                }
            }

            item {
                Text("Vizualizator Rejimləri (22)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisualizerMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.activeMode == mode,
                            onClick = { viewModel.setMode(mode) },
                            label = { Text(mode.displayNameAz) },
                            modifier = Modifier.testTag("vis_mode_${mode.name.lowercase()}"),
                        )
                    }
                }
            }

            item {
                Text("Rəng Temaları", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisualizerThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.themePreset == preset,
                            onClick = { viewModel.applyThemePreset(preset) },
                            label = { Text(preset.labelAz) },
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Dərin Fərdiləşdirmə", style = MaterialTheme.typography.titleSmall)

                        Text("Zolaq / Çubuq sayı: ${settings.barCount}", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.barCount.toFloat(),
                            onValueChange = { v -> viewModel.updateSettings { it.copy(barCount = v.toInt()) } },
                            valueRange = 16f..96f,
                        )

                        Text("Həssaslıq (Sensitivity): ${"%.2f".format(settings.sensitivity)}x", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.sensitivity,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(sensitivity = v) } },
                            valueRange = 0.4f..2.6f,
                        )

                        Text("Hamarlama (Smoothing): ${"%.2f".format(settings.smoothingFactor)}", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.smoothingFactor,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(smoothingFactor = v) } },
                            valueRange = 0.1f..0.90f,
                        )

                        Text("Pik düşmə sürəti (Falloff): ${"%.3f".format(settings.peakFalloffSpeed)}", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.peakFalloffSpeed,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(peakFalloffSpeed = v) } },
                            valueRange = 0.01f..0.12f,
                        )

                        Text("Kadr tezliyi (FPS): ${settings.targetFps} FPS", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.targetFps.toFloat(),
                            onValueChange = { v -> viewModel.updateSettings { it.copy(targetFps = v.toInt()) } },
                            valueRange = 20f..60f,
                        )

                        Text("Şəffaflıq (Alpha): ${(settings.alpha * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.alpha,
                            onValueChange = { v -> viewModel.updateSettings { it.copy(alpha = v) } },
                            valueRange = 0.25f..1.0f,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Grid & Tezlik/dB etiketləri", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = settings.showGridAndLabels,
                                onCheckedChange = { c -> viewModel.updateSettings { it.copy(showGridAndLabels = c) } },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Qradient rəng keçidi", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = settings.gradientEnabled,
                                onCheckedChange = { c -> viewModel.updateSettings { it.copy(gradientEnabled = c) } },
                            )
                        }
                    }
                }
            }
        }
    }
}
