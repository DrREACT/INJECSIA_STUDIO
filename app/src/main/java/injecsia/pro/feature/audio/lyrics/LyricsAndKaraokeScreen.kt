package injecsia.pro.feature.audio.lyrics

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.advanced.lyrics.LyricsParserAndSerializer
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.LyricsFontFamilyChoice
import injecsia.pro.core.model.LyricsFormatType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsAndKaraokeScreen(
    viewModel: LyricsViewModel,
    onBack: () -> Unit,
    initialKaraokeMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val doc by viewModel.lyricsDocument.collectAsStateWithLifecycle()
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val activeLineIdx by viewModel.activeLineIndex.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(if (initialKaraokeMode) 1 else 0) }
    var isFullscreen by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importLyricsFromUri(uri) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.exportLyricsToUri(uri, doc?.format ?: LyricsFormatType.LRC) }

    val listState = rememberLazyListState()
    LaunchedEffect(activeLineIdx, appearance.autoScroll, selectedTab) {
        if (appearance.autoScroll && activeLineIdx >= 0 && (selectedTab == 0 || selectedTab == 1)) {
            listState.animateScrollToItem((activeLineIdx - 1).coerceAtLeast(0))
        }
    }

    val track = playbackState.currentTrack
    val fontFamily = when (appearance.fontFamily) {
        LyricsFontFamilyChoice.SANS -> FontFamily.SansSerif
        LyricsFontFamilyChoice.SERIF -> FontFamily.Serif
        LyricsFontFamilyChoice.MONOSPACE -> FontFamily.Monospace
    }

    if (isFullscreen && doc != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(appearance.backgroundColorArgb))
                .padding(20.dp)
                .testTag("karaoke_fullscreen_view"),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(track?.title ?: "Karaoke", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text(track?.artist.orEmpty(), color = Color(appearance.activeColorArgb), style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = viewModel::togglePlayPause) {
                        Icon(
                            if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "Oxut / Fasilə",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = { isFullscreen = false }) {
                        Icon(Icons.Filled.FullscreenExit, contentDescription = "Tam ekrandan çıx", tint = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                val document = doc!!
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    itemsIndexed(document.lines) { idx, line ->
                        val isActive = idx == activeLineIdx
                        val annotated = if (isActive && document.hasWordTiming && line.words.isNotEmpty()) {
                            val activeWord = document.findActiveWordIndex(line, playbackState.positionMillis)
                            buildAnnotatedString {
                                line.words.forEachIndexed { wIdx, token ->
                                    withStyle(
                                        SpanStyle(
                                            color = if (wIdx <= activeWord) {
                                                Color(appearance.activeColorArgb)
                                            } else {
                                                Color(appearance.textColorArgb)
                                            },
                                            fontWeight = if (wIdx == activeWord) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        ),
                                    ) {
                                        append(token.text)
                                    }
                                }
                            }
                        } else {
                            buildAnnotatedString {
                                withStyle(
                                    SpanStyle(
                                        color = if (isActive) Color(appearance.activeColorArgb) else Color(appearance.textColorArgb).copy(alpha = 0.65f),
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                ) {
                                    append(line.text)
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontSize = (appearance.fontSizeSp + if (isActive) 4f else 0f).sp,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = line.isTimed) { viewModel.seekToLine(line.startMs) },
                        )
                    }
                }
            }
        }
        return
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("lyrics_karaoke_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                InjecsiaSectionHeader(
                    title = "Mahnı Sözləri & Karaoke",
                    subtitle = track?.title ?: "Aktiv mahnı yoxdur",
                    onBackClick = onBack,
                    backTestTag = "lyrics_back",
                )
            }

            notice?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.small,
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

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Sözlər") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Karaoke") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Redaktor") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Görünüş") })
            }

            if (track == null) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Mahnı sözlərini görmək və ya redaktə etmək üçün Audio kitabxanadan mahnı oxudun.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                when (selectedTab) {
                    0, 1 -> {
                        val isKaraokeTab = selectedTab == 1
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { importLauncher.launch(arrayOf("text/*", "application/*")) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_import_btn"),
                                ) {
                                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("LRC/SRT/TXT İdxal")
                                }
                                if (doc != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val ext = doc!!.format.extension
                                            exportLauncher.launch("${track.title.take(24)}.$ext")
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_export_btn"),
                                    ) {
                                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("İxrac")
                                    }
                                    FilledTonalButton(
                                        onClick = { isFullscreen = true },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Tam Ekran")
                                    }
                                }
                            }

                            doc?.let { d ->
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    StatusPill(text = d.format.labelAz)
                                    StatusPill(
                                        text = d.sourceLabel,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    )
                                    if (isKaraokeTab) {
                                        StatusPill(
                                            text = if (d.hasWordTiming) "Söz-söz Timing Aktiv" else "Yalnız sətir sinxronizasiyası",
                                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        )
                                    }
                                }

                                if (isKaraokeTab) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(Icons.Filled.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text(
                                                text = "Qeyd: Real-time Vocal Removal / AI Stem Separation bu mərhələdə mövcud deyil (BLOCKED). Söz-söz vurğu yalnız Enhanced LRC faylları olduqda işləyir.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }

                                if (d.isSynchronized) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text("Sinxron Offset: ${d.offsetMs} ms", style = MaterialTheme.typography.labelMedium)
                                        OutlinedButton(onClick = { viewModel.adjustOffset(-250L) }) { Text("-250ms") }
                                        OutlinedButton(onClick = { viewModel.adjustOffset(250L) }) { Text("+250ms") }
                                    }
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = Color(appearance.backgroundColorArgb),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                ) {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(d.lines) { idx, line ->
                                            val isActive = idx == activeLineIdx
                                            val annotated = if (isKaraokeTab && isActive && d.hasWordTiming && line.words.isNotEmpty()) {
                                                val activeWord = d.findActiveWordIndex(line, playbackState.positionMillis)
                                                buildAnnotatedString {
                                                    line.words.forEachIndexed { wIdx, token ->
                                                        withStyle(
                                                            SpanStyle(
                                                                color = if (wIdx <= activeWord) Color(appearance.activeColorArgb) else Color(appearance.textColorArgb),
                                                                fontWeight = if (wIdx == activeWord) FontWeight.Bold else FontWeight.Medium,
                                                            ),
                                                        ) {
                                                            append(token.text)
                                                        }
                                                    }
                                                }
                                            } else {
                                                buildAnnotatedString {
                                                    withStyle(
                                                        SpanStyle(
                                                            color = if (isActive) Color(appearance.activeColorArgb) else Color(appearance.textColorArgb).copy(alpha = 0.72f),
                                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                        ),
                                                    ) {
                                                        append(line.text)
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable(enabled = line.isTimed) { viewModel.seekToLine(line.startMs) },
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                if (line.isTimed && !isKaraokeTab) {
                                                    Text(
                                                        text = LyricsParserAndSerializer.formatLrcTimestamp(line.startMs),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(appearance.textColorArgb).copy(alpha = 0.5f),
                                                    )
                                                }
                                                Text(
                                                    text = annotated,
                                                    fontSize = appearance.fontSizeSp.sp,
                                                    fontFamily = fontFamily,
                                                    textAlign = if (isKaraokeTab) TextAlign.Center else TextAlign.Start,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            } ?: run {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text("Bu mahnı üçün söz tapılmadı", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Fayl daxilində söz yoxdur. Xarici .lrc/.srt/.vtt/.txt faylını idxal edə və ya Redaktor bölməsindən əllə yaza bilərsiniz.",
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center,
                                        )
                                        Button(onClick = { selectedTab = 2 }) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Əllə söz əlavə et")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        var editorText by remember(doc?.rawContent) { mutableStateOf(doc?.rawContent.orEmpty()) }
                        var chosenFormat by remember { mutableStateOf(doc?.format ?: LyricsFormatType.LRC) }
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Əllə Söz Redaktoru", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(LyricsFormatType.LRC, LyricsFormatType.ENHANCED_LRC, LyricsFormatType.SRT, LyricsFormatType.TXT).forEach { fmt ->
                                    FilterChip(
                                        selected = chosenFormat == fmt,
                                        onClick = { chosenFormat = fmt },
                                        label = { Text(fmt.labelAz) },
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val stamp = LyricsParserAndSerializer.formatLrcTimestamp(playbackState.positionMillis)
                                        editorText = if (editorText.isBlank()) stamp else "$editorText\n$stamp "
                                    },
                                ) {
                                    Text("Cari vaxtı əlavə et")
                                }
                                if (doc != null) {
                                    OutlinedButton(onClick = viewModel::deleteSavedLyrics) {
                                        Text("Saxlanılanı sil")
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = editorText,
                                onValueChange = { editorText = it },
                                label = { Text("Söz mətni ([00:12.00] Sətir və ya düz mətn)") },
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("lyrics_manual_editor_input"),
                            )
                            Button(
                                onClick = {
                                    viewModel.saveManualLyrics(editorText, chosenFormat)
                                    selectedTab = 0
                                },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("lyrics_save_btn"),
                            ) {
                                Text("Sözləri Saxla")
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Söz Görünüşü Ayarları", style = MaterialTheme.typography.titleMedium)
                            Text("Şrift ölçüsü: ${appearance.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = appearance.fontSizeSp,
                                onValueChange = { v -> viewModel.updateAppearance { it.copy(fontSizeSp = v) } },
                                valueRange = 13f..32f,
                            )
                            Text("Şrift növü", style = MaterialTheme.typography.bodySmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LyricsFontFamilyChoice.entries.forEach { choice ->
                                    FilterChip(
                                        selected = appearance.fontFamily == choice,
                                        onClick = { viewModel.updateAppearance { it.copy(fontFamily = choice) } },
                                        label = { Text(choice.labelAz) },
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Avtomatik sürüşdürmə (Auto-Scroll)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = appearance.autoScroll,
                                    onCheckedChange = { c -> viewModel.updateAppearance { it.copy(autoScroll = c) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
