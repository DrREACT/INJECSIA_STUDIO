package injecsia.pro.feature.audio.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import injecsia.pro.core.model.SleepTimerMode
import injecsia.pro.core.model.SleepTimerState
import injecsia.pro.core.ui.formatPositionMmSs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerBottomSheet(
    timerState: SleepTimerState,
    onStartMinutes: (Int) -> Unit,
    onStartEndOfTrack: () -> Unit,
    onStartEndOfChapter: () -> Unit,
    onAddMinutes: (Int) -> Unit,
    onToggleFadeOut: (Boolean) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    var customMinutesText by remember { mutableStateOf("25") }
    val presets = listOf(5, 10, 15, 20, 30, 45, 60, 90)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Yuxu Taymeri (Sleep Timer)", style = MaterialTheme.typography.titleLarge)
            }

            if (timerState.isActive) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val activeLabel = when (timerState.mode) {
                            SleepTimerMode.DURATION_MINUTES ->
                                "Qalan vaxt: ${formatPositionMmSs(timerState.remainingMillis)}"
                            SleepTimerMode.END_OF_TRACK -> "Cari mahnı bitəndə dayanacaq"
                            SleepTimerMode.END_OF_CHAPTER -> "Cari fəsil bitəndə dayanacaq"
                        }
                        Text(
                            text = activeLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("sleep_timer_active_label"),
                        )
                        if (timerState.isFadingOut) {
                            Text(
                                text = "Səs tədricən azaldılır (Fade-Out)…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (timerState.mode == SleepTimerMode.DURATION_MINUTES) {
                                FilledTonalButton(
                                    onClick = { onAddMinutes(5) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Text("+5 dəq")
                                }
                            }
                            OutlinedButton(
                                onClick = onCancelTimer,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("sleep_timer_cancel_btn"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Ləğv et")
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Yumşaq sönmə (Fade-Out)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Bitməyə ${timerState.fadeDurationSeconds} san qalmış səsi tədricən azaldır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = timerState.fadeOutEnabled,
                    onCheckedChange = onToggleFadeOut,
                )
            }

            if (timerState.bitPerfectFadeWarning) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "Bit-Perfect kilidi aktivdir: Unity Volume (100%) qorunduğu üçün proqram Fade-Out tətbiq edilmir, taymer bitdikdə oxutma birbaşa dayandırılacaq.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            HorizontalDivider()

            Text("Hazır müddətlər", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { mins ->
                    FilterChip(
                        selected = timerState.isActive &&
                            timerState.mode == SleepTimerMode.DURATION_MINUTES &&
                            timerState.configuredMinutes == mins,
                        onClick = { onStartMinutes(mins) },
                        label = { Text("$mins dəq") },
                        modifier = Modifier.testTag("sleep_preset_$mins"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { customMinutesText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Xüsusi müddət (dəq)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val mins = customMinutesText.toIntOrNull()?.coerceIn(1, 360) ?: return@Button
                        onStartMinutes(mins)
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Başlat")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onStartEndOfTrack,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("sleep_end_of_track"),
                ) {
                    Text("Mahnı bitəndə")
                }
                OutlinedButton(
                    onClick = onStartEndOfChapter,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("sleep_end_of_chapter"),
                ) {
                    Text("Fəsil bitəndə")
                }
            }
        }
    }
}
