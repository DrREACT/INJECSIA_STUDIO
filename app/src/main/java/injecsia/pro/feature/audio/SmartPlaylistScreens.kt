package injecsia.pro.feature.audio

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import injecsia.pro.R
import injecsia.pro.core.designsystem.components.InjecsiaSectionHeader
import injecsia.pro.core.designsystem.components.StatusPill
import injecsia.pro.core.model.SmartConditionField
import injecsia.pro.core.model.SmartConditionOperator
import injecsia.pro.core.model.SmartPlaylistCombinator
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.SmartPlaylistLimit
import injecsia.pro.core.model.SmartPlaylistRule
import injecsia.pro.core.model.SmartSortOrder
import injecsia.pro.data.audio.SmartPlaylistEvaluator

@Composable
fun SmartPlaylistDetailScreen(
    smartPlaylistId: Long,
    viewModel: PlaylistViewModel,
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val definition by viewModel.observeSmartPlaylist(smartPlaylistId).collectAsStateWithLifecycle(initialValue = null)
    val tracks by viewModel.observeSmartPlaylistTracks(smartPlaylistId).collectAsStateWithLifecycle(initialValue = emptyList())
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val ratingsByUri by viewModel.ratingsByUri.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var showEditor by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize().testTag("audio_smart_playlist_detail_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    InjecsiaSectionHeader(
                        title = definition?.name ?: stringResource(R.string.audio_smart_playlists_section),
                        subtitle = "${tracks.size} mahnı • ${definition?.combinator?.name ?: "AND"} • ${definition?.rules?.size ?: 0} qayda",
                        onBackClick = onBack,
                        backTestTag = "smart_playlist_back",
                    )
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.playTracksNow(tracks, 0) },
                            enabled = tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_action_play_all))
                        }
                        OutlinedButton(
                            onClick = { viewModel.addTracksToQueue(tracks) },
                            enabled = tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.audio_open_queue))
                        }
                        OutlinedButton(
                            onClick = { showEditor = true },
                            enabled = definition != null,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.audio_playlist_edit_cd))
                        }
                    }
                }

                definition?.let { def ->
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(text = "Operator: ${def.combinator.name}")
                            StatusPill(
                                text = "Limit: ${def.limit.maxItems?.toString() ?: "Limitsiz"}",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }

                itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                    AudioTrackListItem(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.contentUri == track.contentUri,
                        isFavorite = track.contentUri in favoriteUris,
                        rating = ratingsByUri[track.contentUri] ?: 0,
                        onPlayClick = { viewModel.playTracksNow(tracks, index) },
                        onPlayNextClick = { viewModel.playTrackNext(track) },
                        onAddToQueueClick = { viewModel.addTracksToQueue(listOf(track)) },
                        onToggleFavorite = { viewModel.toggleFavorite(track.contentUri) },
                    )
                }
            }

            if (playbackState.hasActiveTrack) {
                MiniPlayerBar(
                    playbackState = playbackState,
                    onOpenNowPlaying = onOpenNowPlaying,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onNext = viewModel::seekToNext,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showEditor && definition != null) {
        SmartPlaylistEditorDialog(
            initial = definition!!,
            onSave = { updated ->
                viewModel.saveSmartPlaylist(updated)
                showEditor = false
            },
            onDismiss = { showEditor = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartPlaylistEditorDialog(
    initial: SmartPlaylistDefinition,
    onSave: (SmartPlaylistDefinition) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var description by remember { mutableStateOf(initial.description) }
    var combinator by remember { mutableStateOf(initial.combinator) }
    var rules by remember {
        mutableStateOf(
            initial.rules.ifEmpty {
                listOf(SmartPlaylistRule(SmartConditionField.FILE_FORMAT, SmartConditionOperator.EQUALS, "FLAC"))
            },
        )
    }
    var limit by remember { mutableStateOf(initial.limit) }
    var sortOrder by remember { mutableStateOf(initial.sortOrder) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.audio_smart_playlist_editor_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (initial.id == 0L) {
                    Text(stringResource(R.string.audio_smart_presets_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SmartPlaylistEvaluator.presetTemplates().forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    name = preset.name
                                    description = preset.description
                                    combinator = preset.combinator
                                    rules = preset.rules
                                    limit = preset.limit
                                    sortOrder = preset.sortOrder
                                },
                                label = { Text(preset.name) },
                            )
                        }
                    }
                    HorizontalDivider()
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.audio_playlist_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.audio_playlist_desc_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(stringResource(R.string.audio_smart_combinator_label), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartPlaylistCombinator.entries.forEach { comb ->
                        FilterChip(
                            selected = combinator == comb,
                            onClick = { combinator = comb },
                            label = { Text(comb.name) },
                        )
                    }
                }

                Text(stringResource(R.string.audio_smart_rules_label), style = MaterialTheme.typography.labelLarge)
                rules.forEachIndexed { idx, rule ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Qayda #${idx + 1}", style = MaterialTheme.typography.labelMedium)
                                if (rules.size > 1) {
                                    IconButton(
                                        onClick = { rules = rules.filterIndexed { i, _ -> i != idx } },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                SmartConditionField.entries.forEach { field ->
                                    FilterChip(
                                        selected = rule.field == field,
                                        onClick = {
                                            val defaultOp = defaultOperatorFor(field)
                                            rules = rules.toMutableList().also {
                                                it[idx] = rule.copy(field = field, operator = defaultOp)
                                            }
                                        },
                                        label = { Text(smartFieldLabel(field)) },
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                operatorsFor(rule.field).forEach { op ->
                                    FilterChip(
                                        selected = rule.operator == op,
                                        onClick = {
                                            rules = rules.toMutableList().also { it[idx] = rule.copy(operator = op) }
                                        },
                                        label = { Text(operatorLabel(op)) },
                                    )
                                }
                            }
                            if (rule.field != SmartConditionField.LOSSLESS && rule.field != SmartConditionField.FAVORITE) {
                                OutlinedTextField(
                                    value = rule.value,
                                    onValueChange = { newVal ->
                                        rules = rules.toMutableList().also { it[idx] = rule.copy(value = newVal) }
                                    },
                                    label = { Text(stringResource(R.string.audio_smart_value_label)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        rules = rules + SmartPlaylistRule(SmartConditionField.GENRE, SmartConditionOperator.CONTAINS, "")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(stringResource(R.string.audio_smart_add_rule))
                }

                Text(stringResource(R.string.audio_smart_limit_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartPlaylistLimit.entries.forEach { lim ->
                        FilterChip(
                            selected = limit == lim,
                            onClick = { limit = lim },
                            label = { Text(lim.maxItems?.toString() ?: "Limitsiz") },
                        )
                    }
                }

                Text(stringResource(R.string.audio_sort_by_label), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmartSortOrder.entries.forEach { s ->
                        FilterChip(
                            selected = sortOrder == s,
                            onClick = { sortOrder = s },
                            label = { Text(smartSortLabel(s)) },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.audio_queue_cancel_select)) }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            description = description,
                            combinator = combinator,
                            rules = rules,
                            limit = limit,
                            sortOrder = sortOrder,
                        ),
                    )
                },
                enabled = name.isNotBlank(),
            ) {
                Text(stringResource(R.string.audio_playlist_save_button))
            }
        },
    )
}

private fun defaultOperatorFor(field: SmartConditionField): SmartConditionOperator {
    return when (field) {
        SmartConditionField.ARTIST, SmartConditionField.ALBUM, SmartConditionField.GENRE -> SmartConditionOperator.CONTAINS
        SmartConditionField.FILE_FORMAT -> SmartConditionOperator.EQUALS
        SmartConditionField.LOSSLESS, SmartConditionField.FAVORITE -> SmartConditionOperator.IS_TRUE
        SmartConditionField.LAST_PLAYED_DAYS_AGO -> SmartConditionOperator.NEVER_OR_OLDER_THAN_DAYS
        else -> SmartConditionOperator.GREATER_OR_EQUAL
    }
}

private fun operatorsFor(field: SmartConditionField): List<SmartConditionOperator> {
    return when (field) {
        SmartConditionField.ARTIST,
        SmartConditionField.ALBUM,
        SmartConditionField.GENRE,
        SmartConditionField.FILE_FORMAT,
        -> listOf(SmartConditionOperator.CONTAINS, SmartConditionOperator.EQUALS, SmartConditionOperator.NOT_EQUALS)
        SmartConditionField.LOSSLESS,
        SmartConditionField.FAVORITE,
        -> listOf(SmartConditionOperator.IS_TRUE, SmartConditionOperator.IS_FALSE)
        SmartConditionField.LAST_PLAYED_DAYS_AGO -> listOf(
            SmartConditionOperator.NEVER_OR_OLDER_THAN_DAYS,
            SmartConditionOperator.WITHIN_LAST_DAYS,
        )
        else -> listOf(
            SmartConditionOperator.EQUALS,
            SmartConditionOperator.GREATER_THAN,
            SmartConditionOperator.GREATER_OR_EQUAL,
            SmartConditionOperator.LESS_THAN,
            SmartConditionOperator.LESS_OR_EQUAL,
        )
    }
}

private fun smartFieldLabel(field: SmartConditionField): String = when (field) {
    SmartConditionField.ARTIST -> "İfaçı"
    SmartConditionField.ALBUM -> "Albom"
    SmartConditionField.GENRE -> "Janr"
    SmartConditionField.YEAR -> "İl"
    SmartConditionField.RATING -> "Reytinq"
    SmartConditionField.PLAY_COUNT -> "Oxuma sayı"
    SmartConditionField.LAST_PLAYED_DAYS_AGO -> "Son oxuma (gün)"
    SmartConditionField.DURATION_SECONDS -> "Müddət (san)"
    SmartConditionField.FILE_FORMAT -> "Format"
    SmartConditionField.LOSSLESS -> "Lossless"
    SmartConditionField.FAVORITE -> "Favorit"
}

private fun operatorLabel(op: SmartConditionOperator): String = when (op) {
    SmartConditionOperator.CONTAINS -> "ehtiva edir"
    SmartConditionOperator.EQUALS -> "="
    SmartConditionOperator.NOT_EQUALS -> "!="
    SmartConditionOperator.GREATER_THAN -> ">"
    SmartConditionOperator.GREATER_OR_EQUAL -> ">="
    SmartConditionOperator.LESS_THAN -> "<"
    SmartConditionOperator.LESS_OR_EQUAL -> "<="
    SmartConditionOperator.IS_TRUE -> "Bəli"
    SmartConditionOperator.IS_FALSE -> "Xeyr"
    SmartConditionOperator.NEVER_OR_OLDER_THAN_DAYS -> "gündən köhnə/heç"
    SmartConditionOperator.WITHIN_LAST_DAYS -> "son gündə"
}

private fun smartSortLabel(sort: SmartSortOrder): String = when (sort) {
    SmartSortOrder.TITLE_ASC -> "Ad (A-Z)"
    SmartSortOrder.MOST_PLAYED_DESC -> "Ən çox oxunan"
    SmartSortOrder.RECENTLY_ADDED_DESC -> "Son əlavə edilən"
    SmartSortOrder.RATING_DESC -> "Reytinq"
    SmartSortOrder.LAST_PLAYED_DESC -> "Son oxudulan"
}
