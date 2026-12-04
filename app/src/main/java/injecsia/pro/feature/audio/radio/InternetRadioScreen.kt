package injecsia.pro.feature.audio.radio

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.RadioStation
import injecsia.pro.core.model.RadioStreamFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InternetRadioScreen(
    viewModel: RadioViewModel,
    onBack: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stations by viewModel.filteredStations.collectAsStateWithLifecycle()
    val allStations by viewModel.allStations.collectAsStateWithLifecycle()
    val recentStations by viewModel.recentStations.collectAsStateWithLifecycle()
    val liveStatus by viewModel.liveStatus.collectAsStateWithLifecycle()
    val autoReconnect by viewModel.autoReconnect.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    var editingStation by remember { mutableStateOf<RadioStation?>(null) }
    var showStationDialog by remember { mutableStateOf(false) }

    val categories = remember(allStations) {
        listOf("Hamısı") + allStations.map { it.category }.distinct().sorted()
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("internet_radio_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "İnternet Radio",
                    subtitle = "Canlı MP3/AAC/OGG/FLAC axınları • Icecast/ID3 metadata",
                    onBackClick = onBack,
                    backTestTag = "radio_back",
                )
            }

            if (!liveStatus.isNetworkOnline) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Text(
                                "Şəbəkə bağlantısı yoxdur. Canlı radio offline dəstəklənmir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }

            notice?.let { msg ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearNotice) { Text("Bağla") }
                        }
                    }
                }
            }

            liveStatus.activeStation?.let { active ->
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("radio_live_banner"),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("CANLI: ${active.name}", style = MaterialTheme.typography.titleMedium)
                                    val metaLine = if (liveStatus.hasStreamMetadata) {
                                        listOfNotNull(liveStatus.streamArtist, liveStatus.streamTitle).joinToString(" — ")
                                    } else {
                                        "Metadata axından təqdim edilməyib"
                                    }
                                    Text(metaLine, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = viewModel::stopRadio) {
                                    Icon(Icons.Filled.Stop, contentDescription = "Dayandır")
                                }
                            }
                            if (liveStatus.isBuffering || liveStatus.isReconnecting) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            liveStatus.errorMessage?.let { err ->
                                Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            editingStation = null
                            showStationDialog = true
                        },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("radio_add_station_btn"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Stansiya Əlavə Et")
                    }
                    OutlinedButton(
                        onClick = onOpenSleepTimer,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Bedtime, contentDescription = "Yuxu Taymeri", modifier = Modifier.size(16.dp))
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Qısa kəsilmədə avtomatik yenidən qoşul", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = autoReconnect, onCheckedChange = viewModel::setAutoReconnect)
                        }
                        Text(
                            "Dəstəklənən canlı formatlar: HTTP/HTTPS Icecast/Shoutcast (MP3, AAC/ADTS, Ogg Vorbis/Opus, FLAC). HLS/DASH modulları əlavə olunmayıb.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    label = { Text("Stansiya, ölkə və ya janr axtar...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = viewModel::toggleFavoritesOnly,
                        label = { Text("Favoritlər") },
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = { Text(cat) },
                        )
                    }
                }
            }

            if (recentStations.isNotEmpty()) {
                item {
                    Text("Son Dinlənilənlər", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.size(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        recentStations.take(5).forEach { st ->
                            OutlinedButton(onClick = { viewModel.playStation(st) }) {
                                Text(st.name)
                            }
                        }
                    }
                }
            }

            if (stations.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "Stansiya siyahısı boşdur. \"Stansiya Əlavə Et\" düyməsi ilə canlı HTTP/HTTPS radio URL-i daxil edin.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(stations, key = { it.id }) { st ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(st.name, style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(text = st.category)
                                    st.bitrateKbps?.let { StatusPill(text = "$it kbps", containerColor = MaterialTheme.colorScheme.secondaryContainer) }
                                }
                                Text(
                                    st.streamUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            IconButton(onClick = { viewModel.playStation(st) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Dinlə")
                            }
                            IconButton(onClick = { viewModel.toggleFavorite(st) }) {
                                Icon(
                                    if (st.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    contentDescription = "Favorit",
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingStation = st
                                    showStationDialog = true
                                },
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Redaktə")
                            }
                            IconButton(onClick = { viewModel.deleteStation(st) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Sil")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStationDialog) {
        RadioStationDialog(
            initial = editingStation,
            onSave = { name, url, cat, country, bitrate, fmt ->
                viewModel.saveStation(
                    id = editingStation?.id ?: 0L,
                    name = name,
                    streamUrl = url,
                    category = cat,
                    country = country,
                    bitrateKbps = bitrate,
                    codecHint = fmt,
                )
                showStationDialog = false
            },
            onDismiss = { showStationDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadioStationDialog(
    initial: RadioStation?,
    onSave: (String, String, String, String, Int?, RadioStreamFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.streamUrl.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "Musiqi") }
    var country by remember { mutableStateOf(initial?.country.orEmpty()) }
    var bitrateText by remember { mutableStateOf(initial?.bitrateKbps?.toString().orEmpty()) }
    var format by remember { mutableStateOf(initial?.codecHint ?: RadioStreamFormat.AUTO) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Yeni Radio Stansiyası" else "Stansiyanı Redaktə Et") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Stansiya adı") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Stream URL (http:// / https://)") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kateqoriya / Janr") }, singleLine = true)
                OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Ölkə") }, singleLine = true)
                OutlinedTextField(
                    value = bitrateText,
                    onValueChange = { bitrateText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Bitrate (kbps, istəyə bağlı)") },
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RadioStreamFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt.name) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, url, category, country, bitrateText.toIntOrNull(), format) },
                enabled = url.isNotBlank(),
            ) {
                Text("Saxla")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ləğv et") } },
    )
}
