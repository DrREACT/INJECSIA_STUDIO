package injecsia.pro.feature.audio.tag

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.feature.audio.AudioArtworkBox

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioFileInfoScreen(
    trackUri: String,
    viewModel: TagEditorViewModel,
    onBack: () -> Unit,
    onOpenTagEditor: (String) -> Unit,
    onOpenFileManager: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(trackUri) {
        viewModel.loadTrackByUri(trackUri)
    }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_file_info_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InjecsiaSectionHeader(
                    title = "Texniki Fayl Məlumatı",
                    subtitle = state.track?.displayName ?: "",
                    onBackClick = onBack,
                    backTestTag = "file_info_back",
                )
            }

            if (state.isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val track = state.track
                val info = state.technicalInfo
                if (track != null && info != null) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AudioArtworkBox(track = track, size = 64.dp)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(track.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${track.artist} • ${track.album}", style = MaterialTheme.typography.bodySmall)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(text = info.supportProfile.status.badgeText)
                                        StatusPill(
                                            text = if (info.supportProfile.canWriteArtwork) "ARTWORK WRITE" else "ARTWORK READ",
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        )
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
                                onClick = { onOpenTagEditor(track.contentUri) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("info_open_tag_editor"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Tag Redaktoru")
                            }
                            OutlinedButton(
                                onClick = { onOpenFileManager(track.contentUri) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("info_open_file_manager"),
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Fayl Meneceri")
                            }
                        }
                    }

                    item {
                        val rows = listOf(
                            "Fayl adı" to info.fileName,
                            "Uzantı (Extension)" to info.extension,
                            "MIME Type" to info.mimeType,
                            "Konteyner" to info.container,
                            "Kodek" to info.codec,
                            "Bitrate" to info.bitrate,
                            "Sample Rate" to info.sampleRate,
                            "Bit Depth" to info.bitDepth,
                            "Kanal sayı" to info.channels,
                            "Müddət" to info.duration,
                            "Fayl ölçüsü" to info.fileSize,
                            "Son dəyişiklik" to info.lastModified,
                            "Mənbə / Qovluq" to info.fileLocation,
                            "Content URI" to info.contentUri,
                            "Tag versiyası" to info.tagVersion,
                            "Metadata statusu" to info.metadataStatus,
                            "Üz qabığı statusu" to info.artworkStatus,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEachIndexed { idx, (label, value) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(0.42f),
                                        )
                                        Text(
                                            text = value,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(0.58f),
                                        )
                                    }
                                    if (idx < rows.lastIndex) HorizontalDivider()
                                }
                            }
                        }
                    }

                    state.extendedMetadata?.let { ext ->
                        item {
                            val extRows = listOf(
                                "Albom ifaçısı" to ext.albumArtist.ifBlank { "—" },
                                "Bəstəkar" to ext.composer.ifBlank { "—" },
                                "Dirijor (Conductor)" to ext.conductor.ifBlank { "—" },
                                "Janr" to ext.genre.ifBlank { "—" },
                                "İl" to ext.year.ifBlank { "—" },
                                "Trek / Disk nömrəsi" to "${ext.trackNumber.ifBlank { "—" }} / ${ext.discNumber.ifBlank { "—" }}",
                                "ISRC" to ext.isrc.ifBlank { "—" },
                                "BPM" to ext.bpm.ifBlank { "—" },
                                "Nəşriyyat (Publisher)" to ext.publisher.ifBlank { "—" },
                                "Müəllif hüququ" to ext.copyright.ifBlank { "—" },
                                "ReplayGain (Track)" to ext.replayGainTrackGain.ifBlank { "—" },
                                "ReplayGain (Album)" to ext.replayGainAlbumGain.ifBlank { "—" },
                                "ReplayGain (Peak)" to ext.replayGainTrackPeak.ifBlank { "—" },
                                "Daxili Lyrics" to if (ext.lyrics.isBlank()) "Yoxdur" else "${ext.lyrics.length} simvol",
                                "Şərh (Comment)" to ext.comment.ifBlank { "—" },
                            )
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().testTag("extended_metadata_card"),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Genişləndirilmiş Metadata (Oxuma Rejimi)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    extRows.forEachIndexed { idx, (label, value) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(0.42f),
                                            )
                                            Text(
                                                text = value,
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(0.58f),
                                            )
                                        }
                                        if (idx < extRows.lastIndex) HorizontalDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
