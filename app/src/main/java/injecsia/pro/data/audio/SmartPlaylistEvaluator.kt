package injecsia.pro.data.audio

import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.SmartConditionField
import injecsia.pro.core.model.SmartConditionOperator
import injecsia.pro.core.model.SmartPlaylistCombinator
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.SmartPlaylistLimit
import injecsia.pro.core.model.SmartPlaylistRule
import injecsia.pro.core.model.SmartSortOrder
import injecsia.pro.core.model.TrackStatInfo
import java.util.Locale

object SmartPlaylistEvaluator {

    fun evaluate(
        definition: SmartPlaylistDefinition,
        tracks: List<AudioTrack>,
        favorites: Set<String>,
        statsMap: Map<String, TrackStatInfo>,
        ratingsMap: Map<String, Int>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<AudioTrack> {
        val filtered = if (definition.rules.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                matchesDefinition(
                    track = track,
                    combinator = definition.combinator,
                    rules = definition.rules,
                    favorites = favorites,
                    statsMap = statsMap,
                    ratingsMap = ratingsMap,
                    nowMillis = nowMillis,
                )
            }
        }

        val sorted = when (definition.sortOrder) {
            SmartSortOrder.TITLE_ASC ->
                filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            SmartSortOrder.MOST_PLAYED_DESC ->
                filtered.sortedWith(
                    compareByDescending<AudioTrack> { statsMap[it.contentUri]?.playCount ?: 0 }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
            SmartSortOrder.RECENTLY_ADDED_DESC ->
                filtered.sortedWith(
                    compareByDescending<AudioTrack> { it.dateAddedSeconds }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
            SmartSortOrder.RATING_DESC ->
                filtered.sortedWith(
                    compareByDescending<AudioTrack> { ratingsMap[it.contentUri] ?: 0 }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
            SmartSortOrder.LAST_PLAYED_DESC ->
                filtered.sortedWith(
                    compareByDescending<AudioTrack> { statsMap[it.contentUri]?.lastPlayedAt ?: 0L }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
        }

        val maxItems = definition.limit.maxItems
        return if (maxItems != null && sorted.size > maxItems) {
            sorted.take(maxItems)
        } else {
            sorted
        }
    }

    internal fun matchesDefinition(
        track: AudioTrack,
        combinator: SmartPlaylistCombinator,
        rules: List<SmartPlaylistRule>,
        favorites: Set<String>,
        statsMap: Map<String, TrackStatInfo>,
        ratingsMap: Map<String, Int>,
        nowMillis: Long,
    ): Boolean {
        return when (combinator) {
            SmartPlaylistCombinator.AND ->
                rules.all { rule -> matchesRule(track, rule, favorites, statsMap, ratingsMap, nowMillis) }
            SmartPlaylistCombinator.OR ->
                rules.any { rule -> matchesRule(track, rule, favorites, statsMap, ratingsMap, nowMillis) }
            SmartPlaylistCombinator.NOT ->
                rules.none { rule -> matchesRule(track, rule, favorites, statsMap, ratingsMap, nowMillis) }
        }
    }

    internal fun matchesRule(
        track: AudioTrack,
        rule: SmartPlaylistRule,
        favorites: Set<String>,
        statsMap: Map<String, TrackStatInfo>,
        ratingsMap: Map<String, Int>,
        nowMillis: Long,
    ): Boolean {
        val stat = statsMap[track.contentUri]
        val rating = ratingsMap[track.contentUri] ?: 0
        val isFav = track.contentUri in favorites

        return when (rule.field) {
            SmartConditionField.ARTIST -> matchText(track.artist, rule.operator, rule.value)
            SmartConditionField.ALBUM -> matchText(track.album, rule.operator, rule.value)
            SmartConditionField.GENRE -> matchText(track.genre, rule.operator, rule.value)
            SmartConditionField.FILE_FORMAT -> matchText(track.fileFormat, rule.operator, rule.value)
            SmartConditionField.YEAR -> matchNumber(track.year.toLong(), rule.operator, rule.value.toLongOrNull())
            SmartConditionField.RATING -> matchNumber(rating.toLong(), rule.operator, rule.value.toLongOrNull())
            SmartConditionField.PLAY_COUNT ->
                matchNumber((stat?.playCount ?: 0).toLong(), rule.operator, rule.value.toLongOrNull())
            SmartConditionField.DURATION_SECONDS ->
                matchNumber(track.durationMillis / 1000L, rule.operator, rule.value.toLongOrNull())
            SmartConditionField.LOSSLESS -> matchBoolean(track.isLossless, rule.operator)
            SmartConditionField.FAVORITE -> matchBoolean(isFav, rule.operator)
            SmartConditionField.LAST_PLAYED_DAYS_AGO -> {
                val days = rule.value.toLongOrNull() ?: 30L
                val cutoffMillis = nowMillis - days * 86_400_000L
                val lastPlayed = stat?.lastPlayedAt
                when (rule.operator) {
                    SmartConditionOperator.NEVER_OR_OLDER_THAN_DAYS,
                    SmartConditionOperator.GREATER_OR_EQUAL,
                    SmartConditionOperator.GREATER_THAN,
                    -> lastPlayed == null || lastPlayed < cutoffMillis
                    SmartConditionOperator.WITHIN_LAST_DAYS,
                    SmartConditionOperator.LESS_OR_EQUAL,
                    SmartConditionOperator.LESS_THAN,
                    -> lastPlayed != null && lastPlayed >= cutoffMillis
                    else -> lastPlayed == null || lastPlayed < cutoffMillis
                }
            }
        }
    }

    private fun matchText(fieldValue: String, operator: SmartConditionOperator, target: String): Boolean {
        val cleanTarget = target.trim()
        if (cleanTarget.isEmpty()) return true
        val normField = AudioSearchEngine.foldDiacritics(fieldValue)
        val normTarget = AudioSearchEngine.foldDiacritics(cleanTarget)
        return when (operator) {
            SmartConditionOperator.EQUALS -> normField == normTarget
            SmartConditionOperator.NOT_EQUALS -> normField != normTarget
            else -> normField.contains(normTarget)
        }
    }

    private fun matchNumber(actual: Long, operator: SmartConditionOperator, target: Long?): Boolean {
        if (target == null) return true
        return when (operator) {
            SmartConditionOperator.EQUALS -> actual == target
            SmartConditionOperator.NOT_EQUALS -> actual != target
            SmartConditionOperator.GREATER_THAN -> actual > target
            SmartConditionOperator.GREATER_OR_EQUAL -> actual >= target
            SmartConditionOperator.LESS_THAN -> actual < target
            SmartConditionOperator.LESS_OR_EQUAL -> actual <= target
            else -> actual == target
        }
    }

    private fun matchBoolean(actual: Boolean, operator: SmartConditionOperator): Boolean {
        return when (operator) {
            SmartConditionOperator.IS_FALSE,
            SmartConditionOperator.NOT_EQUALS,
            -> !actual
            else -> actual
        }
    }

    // Pure Kotlin serialization (escaped line-delimited records so JVM tests can also round-trip cleanly)
    fun serializeRules(rules: List<SmartPlaylistRule>): String {
        return rules.joinToString("\n") { rule ->
            val safeVal = rule.value
                .replace("\\", "\\\\")
                .replace("\t", "\\t")
                .replace("\n", "\\n")
            "${rule.field.name}\t${rule.operator.name}\t$safeVal"
        }
    }

    fun deserializeRules(raw: String): List<SmartPlaylistRule> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                if (parts.size < 2) return@mapNotNull null
                val field = runCatching { SmartConditionField.valueOf(parts[0]) }.getOrNull()
                    ?: return@mapNotNull null
                val operator = runCatching { SmartConditionOperator.valueOf(parts[1]) }.getOrNull()
                    ?: return@mapNotNull null
                val rawVal = parts.getOrElse(2) { "" }
                    .replace("\\n", "\n")
                    .replace("\\t", "\t")
                    .replace("\\\\", "\\")
                SmartPlaylistRule(field = field, operator = operator, value = rawVal)
            }
            .toList()
    }

    fun presetTemplates(): List<SmartPlaylistDefinition> {
        return listOf(
            SmartPlaylistDefinition(
                id = 0L,
                name = "Yalnız FLAC musiqilər",
                description = "Lossless FLAC formatında bütün mahnılar",
                combinator = SmartPlaylistCombinator.AND,
                rules = listOf(
                    SmartPlaylistRule(SmartConditionField.FILE_FORMAT, SmartConditionOperator.EQUALS, "FLAC"),
                ),
                limit = SmartPlaylistLimit.UNLIMITED,
                sortOrder = SmartSortOrder.TITLE_ASC,
            ),
            SmartPlaylistDefinition(
                id = 0L,
                name = "4–5 ulduzlu seçmələr",
                description = "Reytinqi 4 və ya 5 ulduz olan mahnılar",
                combinator = SmartPlaylistCombinator.AND,
                rules = listOf(
                    SmartPlaylistRule(SmartConditionField.RATING, SmartConditionOperator.GREATER_OR_EQUAL, "4"),
                ),
                limit = SmartPlaylistLimit.UNLIMITED,
                sortOrder = SmartSortOrder.RATING_DESC,
            ),
            SmartPlaylistDefinition(
                id = 0L,
                name = "Ən çox dinlənilən 50",
                description = "Ən yüksək oxudulma sayına malik 50 mahnı",
                combinator = SmartPlaylistCombinator.AND,
                rules = listOf(
                    SmartPlaylistRule(SmartConditionField.PLAY_COUNT, SmartConditionOperator.GREATER_OR_EQUAL, "1"),
                ),
                limit = SmartPlaylistLimit.LIMIT_50,
                sortOrder = SmartSortOrder.MOST_PLAYED_DESC,
            ),
            SmartPlaylistDefinition(
                id = 0L,
                name = "Son 30 gündə dinlənilməyənlər",
                description = "30 gündən çoxdur dinlənilməyən və ya heç oxudulmayanlar",
                combinator = SmartPlaylistCombinator.AND,
                rules = listOf(
                    SmartPlaylistRule(
                        SmartConditionField.LAST_PLAYED_DAYS_AGO,
                        SmartConditionOperator.NEVER_OR_OLDER_THAN_DAYS,
                        "30",
                    ),
                ),
                limit = SmartPlaylistLimit.LIMIT_100,
                sortOrder = SmartSortOrder.TITLE_ASC,
            ),
            SmartPlaylistDefinition(
                id = 0L,
                name = "Qısa treklər (< 3 dəq)",
                description = "Müddəti 180 saniyədən qısa mahnılar",
                combinator = SmartPlaylistCombinator.AND,
                rules = listOf(
                    SmartPlaylistRule(SmartConditionField.DURATION_SECONDS, SmartConditionOperator.LESS_THAN, "180"),
                ),
                limit = SmartPlaylistLimit.UNLIMITED,
                sortOrder = SmartSortOrder.TITLE_ASC,
            ),
        )
    }

    fun formatDurationConditionHint(locale: Locale = Locale.getDefault()): String {
        return locale.language
    }
}
