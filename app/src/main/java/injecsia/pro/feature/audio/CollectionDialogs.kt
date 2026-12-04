package injecsia.pro.feature.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import injecsia.pro.R
import injecsia.pro.core.model.AddedRecencyFilter
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioSortField
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.DurationFilter
import injecsia.pro.core.model.LosslessFilter
import injecsia.pro.core.model.PlayCountFilter
import injecsia.pro.core.model.SortDirection
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.core.model.UserPlaylist
import injecsia.pro.core.ui.formatDurationMmSs
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SortAndFilterDialog(
    currentSort: AudioSortOption,
    currentFilter: AudioFilterCriteria,
    availableFormats: List<String>,
    onApply: (AudioSortOption, AudioFilterCriteria) -> Unit,
    onDismiss: () -> Unit,
) {
    var sortField by remember { mutableStateOf(currentSort.field) }
    var sortDirection by remember { mutableStateOf(currentSort.direction) }
    var filter by remember { mutableStateOf(currentFilter) }
    var minYearText by remember { mutableStateOf(currentFilter.minYear?.toString().orEmpty()) }
    var maxYearText by remember { mutableStateOf(currentFilter.maxYear?.toString().orEmpty()) }
    var artistText by remember { mutableStateOf(currentFilter.artist.orEmpty()) }
    var albumText by remember { mutableStateOf(currentFilter.album.orEmpty()) }
    var genreText by remember { mutableStateOf(currentFilter.genre.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_sort_filter_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.audio_sort_direction_label),
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sortDirection == SortDirection.ASCENDING,
                        onClick = { sortDirection = SortDirection.ASCENDING },
                        label = { Text(stringResource(R.string.audio_sort_asc)) },
                    )
                    FilterChip(
                        selected = sortDirection == SortDirection.DESCENDING,
                        onClick = { sortDirection = SortDirection.DESCENDING },
                        label = { Text(stringResource(R.string.audio_sort_desc)) },
                    )
                }

                Text(
                    text = stringResource(R.string.audio_sort_by_label),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AudioSortField.entries.forEach { field ->
                        FilterChip(
                            selected = sortField == field,
                            onClick = { sortField = field },
                            label = { Text(sortFieldLabel(field)) },
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = stringResource(R.string.audio_filters_label),
                    style = MaterialTheme.typography.titleSmall,
                )

                OutlinedTextField(
                    value = artistText,
                    onValueChange = { artistText = it },
                    label = { Text(stringResource(R.string.audio_filter_artist)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = albumText,
                    onValueChange = { albumText = it },
                    label = { Text(stringResource(R.string.audio_filter_album)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = genreText,
                    onValueChange = { genreText = it },
                    label = { Text(stringResource(R.string.audio_filter_genre)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minYearText,
                        onValueChange = { minYearText = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.audio_filter_min_year)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxYearText,
                        onValueChange = { maxYearText = it.filter(Char::isDigit).take(4) },
                        label = { Text(stringResource(R.string.audio_filter_max_year)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = stringResource(R.string.audio_filter_quality_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LosslessFilter.entries.forEach { lf ->
                        val label = when (lf) {
                            LosslessFilter.ALL -> stringResource(R.string.audio_filter_all)
                            LosslessFilter.LOSSLESS_ONLY -> "Lossless"
                            LosslessFilter.LOSSY_ONLY -> "Lossy"
                        }
                        FilterChip(
                            selected = filter.losslessFilter == lf,
                            onClick = { filter = filter.copy(losslessFilter = lf) },
                            label = { Text(label) },
                        )
                    }
                    FilterChip(
                        selected = filter.favoritesOnly,
                        onClick = { filter = filter.copy(favoritesOnly = !filter.favoritesOnly) },
                        label = { Text(stringResource(R.string.audio_cat_favorites_short)) },
                    )
                }

                if (availableFormats.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.audio_filter_format_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableFormats.forEach { fmt ->
                            val selected = fmt in filter.formats
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) filter.formats - fmt else filter.formats + fmt
                                    filter = filter.copy(formats = next)
                                },
                                label = { Text(fmt) },
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.audio_filter_duration_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DurationFilter.entries.forEach { df ->
                        val label = when (df) {
                            DurationFilter.ALL -> stringResource(R.string.audio_filter_all)
                            DurationFilter.UNDER_2_MIN -> "< 2 dəq"
                            DurationFilter.TWO_TO_5_MIN -> "2–5 dəq"
                            DurationFilter.OVER_5_MIN -> "> 5 dəq"
                        }
                        FilterChip(
                            selected = filter.durationFilter == df,
                            onClick = { filter = filter.copy(durationFilter = df) },
                            label = { Text(label) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.audio_filter_playcount_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayCountFilter.entries.forEach { pf ->
                        val label = when (pf) {
                            PlayCountFilter.ALL -> stringResource(R.string.audio_filter_all)
                            PlayCountFilter.NEVER_PLAYED -> "0 dəfə"
                            PlayCountFilter.PLAYED_AT_LEAST_ONCE -> "1+ dəfə"
                            PlayCountFilter.FREQUENT_5_PLUS -> "5+ dəfə"
                        }
                        FilterChip(
                            selected = filter.playCountFilter == pf,
                            onClick = { filter = filter.copy(playCountFilter = pf) },
                            label = { Text(label) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.audio_filter_added_label),
                    style = MaterialTheme.typography.labelLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AddedRecencyFilter.entries.forEach { rf ->
                        val label = when (rf) {
                            AddedRecencyFilter.ALL -> stringResource(R.string.audio_filter_all)
                            AddedRecencyFilter.LAST_7_DAYS -> "7 gün"
                            AddedRecencyFilter.LAST_30_DAYS -> "30 gün"
                            AddedRecencyFilter.LAST_90_DAYS -> "90 gün"
                        }
                        FilterChip(
                            selected = filter.addedRecencyFilter == rf,
                            onClick = { filter = filter.copy(addedRecencyFilter = rf) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onApply(
                        AudioSortOption(AudioSortField.TITLE, SortDirection.ASCENDING),
                        AudioFilterCriteria(),
                    )
                },
            ) {
                Text(stringResource(R.string.audio_filter_reset))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalizedFilter = filter.copy(
                        artist = artistText.trim().takeIf { it.isNotEmpty() },
                        album = albumText.trim().takeIf { it.isNotEmpty() },
                        genre = genreText.trim().takeIf { it.isNotEmpty() },
                        minYear = minYearText.toIntOrNull(),
                        maxYear = maxYearText.toIntOrNull(),
                    )
                    onApply(AudioSortOption(sortField, sortDirection), finalizedFilter)
                },
            ) {
                Text(stringResource(R.string.audio_apply))
            }
        },
    )
}

@Composable
fun TrackInfoDialog(
    track: AudioTrack,
    isFavorite: Boolean,
    rating: Int,
    stats: TrackStatInfo?,
    onToggleFavorite: () -> Unit,
    onSetRating: (Int) -> Unit,
    onDismiss: () -> Unit,
    onEditTags: (() -> Unit)? = null,
    onOpenTechnicalInfo: (() -> Unit)? = null,
) {
    val sizeMb = String.format("%.2f MB", track.fileSizeBytes / (1024.0 * 1024.0))
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val lastPlayedText = stats?.lastPlayedAt?.let { dateFormat.format(Date(it)) } ?: "—"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AudioArtworkBox(track = track, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.audio_rating_label),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.audio_action_favorite_cd),
                            tint = if (isFavorite) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }

                RatingStarsBar(
                    rating = rating,
                    onSetRating = onSetRating,
                )

                HorizontalDivider()

                InfoLine("Albom", track.album)
                InfoLine("Albom ifaçısı", track.albumArtist)
                InfoLine("Janr", track.genre)
                if (track.composer.isNotBlank()) InfoLine("Bəstəkar", track.composer)
                if (track.year > 0) InfoLine("İl", track.year.toString())
                InfoLine("Müddət", formatDurationMmSs(track.durationMillis))
                InfoLine("Format", "${track.fileFormat} (${if (track.isLossless) "Lossless" else "Lossy"})")
                InfoLine("Ölçü", sizeMb)
                InfoLine("Fayl adı", track.displayName)
                InfoLine("Qovluq", track.folderName)

                HorizontalDivider()

                InfoLine("Oxudulma sayı", (stats?.playCount ?: 0).toString())
                InfoLine("Ümumi dinləmə", formatDurationMmSs(stats?.totalListeningTimeMillis ?: 0L))
                InfoLine("Son oxudulma", lastPlayedText)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onOpenTechnicalInfo != null) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenTechnicalInfo()
                    }) {
                        Text(stringResource(R.string.audio_open_technical_info))
                    }
                }
                if (onEditTags != null) {
                    TextButton(onClick = {
                        onDismiss()
                        onEditTags()
                    }) {
                        Text(stringResource(R.string.audio_action_edit_tags))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.audio_error_dismiss))
            }
        },
    )
}

@Composable
fun RatingStarsBar(
    rating: Int,
    onSetRating: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (star in 1..5) {
            val active = star <= rating
            IconButton(
                onClick = { onSetRating(if (rating == star) 0 else star) },
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    imageVector = if (active) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = "$star ulduz",
                    tint = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    tracks: List<AudioTrack>,
    playlists: List<UserPlaylist>,
    onPickPlaylist: (UserPlaylist) -> Unit,
    onCreatePlaylist: (name: String, description: String, allowDuplicates: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCreateForm by remember { mutableStateOf(playlists.isEmpty()) }
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }
    var allowDup by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (showCreateForm) {
                    stringResource(R.string.audio_playlist_create_title)
                } else {
                    stringResource(R.string.audio_playlist_pick_title, tracks.size)
                },
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showCreateForm) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(stringResource(R.string.audio_playlist_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text(stringResource(R.string.audio_playlist_desc_label)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { allowDup = !allowDup },
                    ) {
                        Checkbox(checked = allowDup, onCheckedChange = { allowDup = it })
                        Text(
                            text = stringResource(R.string.audio_playlist_allow_duplicates),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (playlists.isNotEmpty()) {
                        TextButton(onClick = { showCreateForm = false }) {
                            Text(stringResource(R.string.audio_playlist_choose_existing))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { showCreateForm = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.audio_playlist_new_button))
                    }
                    playlists.forEach { playlist ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPickPlaylist(playlist) },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${playlist.trackCount}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.audio_queue_cancel_select))
            }
        },
        confirmButton = {
            if (showCreateForm) {
                Button(
                    onClick = {
                        onCreatePlaylist(newName, newDesc, allowDup)
                    },
                    enabled = newName.isNotBlank(),
                ) {
                    Text(stringResource(R.string.audio_playlist_save_button))
                }
            }
        },
    )
}

@Composable
fun sortFieldLabel(field: AudioSortField): String {
    return when (field) {
        AudioSortField.TITLE -> "Ad"
        AudioSortField.ARTIST -> "İfaçı"
        AudioSortField.ALBUM -> "Albom"
        AudioSortField.ALBUM_ARTIST -> "Albom ifaçısı"
        AudioSortField.GENRE -> "Janr"
        AudioSortField.YEAR -> "İl"
        AudioSortField.DURATION -> "Müddət"
        AudioSortField.FILE_SIZE -> "Ölçü"
        AudioSortField.DATE_ADDED -> "Əlavə tarixi"
        AudioSortField.LAST_PLAYED -> "Son oxudulma"
        AudioSortField.PLAY_COUNT -> "Oxudulma sayı"
        AudioSortField.RATING -> "Reytinq"
    }
}
