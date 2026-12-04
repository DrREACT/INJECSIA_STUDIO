package injecsia.pro.feature.audio.audiobook

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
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
import injecsia.pro.core.model.AudiobookSpeedPresets
import injecsia.pro.core.ui.formatDurationMmSs
import injecsia.pro.core.ui.formatPositionMmSs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudiobooksScreen(
    viewModel: AudiobookViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val books by viewModel.audiobooks.collectAsStateWithLifecycle()
    val selectedBookId by viewModel.selectedBookId.collectAsStateWithLifecycle()
    val chapters by viewModel.selectedChapters.collectAsStateWithLifecycle()
    val bookmarks by viewModel.selectedBookmarks.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()

    val selectedBook = books.firstOrNull { it.id == selectedBookId } ?: books.firstOrNull()
    var showBookmarkDialog by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importAudiobookFile(uri) }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) viewModel.importAudiobookFolder(uri) }

    Box(
        modifier = modifier.fillMaxSize().testTag("audiobooks_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Audiokitablar",
                    subtitle = "Fəsillər, əlfəcinlər, sürət (0.5x–3.0x) və qaldığı yerdən davam",
                    onBackClick = onBack,
                    backTestTag = "audiobooks_back",
                )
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

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { fileLauncher.launch(arrayOf("audio/*")) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audiobook_import_file_btn"),
                    ) {
                        Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Fayl İdxal")
                    }
                    OutlinedButton(
                        onClick = { folderLauncher.launch(null) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audiobook_import_folder_btn"),
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Qovluq İdxal")
                    }
                }
            }

            if (books.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Audiokitab kitabxanası boşdur", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "M4B/MP3 audiokitab faylı və ya çox-fəsilli qovluq əlavə edin. Dinləmə mövqeyi musiqi tarixçəsindən ayrı saxlanılır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(books, key = { it.id }) { book ->
                    val isSelected = book.id == selectedBook?.id
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.selectBook(book.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(book.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${book.author} • ${book.category} • ${book.playbackSpeed}x",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (book.totalDurationMs > 0L) {
                                    val progress = (book.lastPositionMs.toFloat() / book.totalDurationMs.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                    Text(
                                        "Qalan vaxt: ${formatDurationMmSs(book.effectiveRemainingAtSpeedMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.deleteAudiobook(book.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Sil")
                            }
                        }
                    }
                }

                selectedBook?.let { book ->
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(book.title, style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StatusPill(text = "Fəsil ${book.currentChapterIndex + 1}/${chapters.size.coerceAtLeast(1)}")
                                    StatusPill(
                                        text = "Mövqe: ${formatPositionMmSs(book.lastPositionMs)}",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            viewModel.playAudiobook(book, chapters)
                                            onOpenNowPlaying()
                                        },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("audiobook_resume_btn"),
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Davam Et")
                                    }
                                    OutlinedButton(
                                        onClick = { showBookmarkDialog = true },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("audiobook_add_bookmark_btn"),
                                    ) {
                                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Əlfəcin")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenSleepTimer,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(Icons.Filled.Bedtime, contentDescription = "Yuxu Taymeri", modifier = Modifier.size(16.dp))
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("Sürət (Pitch qorunur):", style = MaterialTheme.typography.labelLarge)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    AudiobookSpeedPresets.speeds.forEach { spd ->
                                        FilterChip(
                                            selected = kotlin.math.abs(book.playbackSpeed - spd) < 0.02f,
                                            onClick = { viewModel.setSpeed(book, spd) },
                                            label = { Text("${spd}x") },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (chapters.isNotEmpty()) {
                        item {
                            Text("Fəsillər (${chapters.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        items(chapters, key = { it.id }) { chapter ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.playAudiobook(book, chapters, chapter.chapterIndex, chapter.startMs)
                                        onOpenNowPlaying()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(chapter.title, style = MaterialTheme.typography.titleSmall)
                                        if (chapter.durationMs > 0L) {
                                            Text(formatDurationMmSs(chapter.durationMs), style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Fəsli oxut")
                                }
                            }
                        }
                    }

                    if (bookmarks.isNotEmpty()) {
                        item {
                            Text("Əlfəcinlər (${bookmarks.size})", style = MaterialTheme.typography.titleMedium)
                        }
                        items(bookmarks, key = { it.id }) { bm ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.jumpToBookmark(book, chapters, bm)
                                        onOpenNowPlaying()
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${bm.chapterTitle} • ${formatPositionMmSs(bm.positionMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (bm.note.isNotBlank()) {
                                            Text(bm.note, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    IconButton(onClick = { viewModel.deleteBookmark(bm.id) }) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Əlfəcin sil")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBookmarkDialog && selectedBook != null) {
        AddBookmarkDialog(
            onConfirm = { name, note ->
                viewModel.addBookmarkAtCurrentOrBookPosition(selectedBook, chapters, name, note)
                showBookmarkDialog = false
            },
            onDismiss = { showBookmarkDialog = false },
        )
    }
}

@Composable
private fun AddBookmarkDialog(
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yeni Audiokitab Əlfəcini") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Əlfəcin adı") }, singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Qeyd (istəyə bağlı)") })
            }
        },
        confirmButton = { Button(onClick = { onConfirm(name, note) }) { Text("Saxla") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ləğv et") } },
    )
}
