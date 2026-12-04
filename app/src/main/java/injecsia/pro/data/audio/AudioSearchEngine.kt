package injecsia.pro.data.audio

import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.SearchConfig
import injecsia.pro.core.model.SearchField
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

data class SearchCategorizedResults(
    val tracks: List<AudioTrack> = emptyList(),
    val artists: List<String> = emptyList(),
    val albums: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
)

object AudioSearchEngine {

    private val AZ_LOCALE = Locale.forLanguageTag("az-AZ")
    private val WORD_SPLIT_REGEX = Regex("[\\s\\p{Punct}]+")

    fun search(
        tracks: List<AudioTrack>,
        config: SearchConfig,
    ): SearchCategorizedResults {
        val rawQuery = config.query.trim()
        if (rawQuery.isEmpty() || config.selectedFields.isEmpty()) {
            return SearchCategorizedResults(tracks = tracks)
        }

        val normalizedQuery = normalizeText(rawQuery)
        val tokens = normalizedQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) {
            return SearchCategorizedResults(tracks = tracks)
        }

        val matched = tracks.filter { track ->
            matchesTrack(
                track = track,
                tokens = tokens,
                selectedFields = config.selectedFields,
                fuzzyEnabled = config.fuzzyEnabled,
            )
        }

        val matchedArtists = matched.map { it.artist }.distinctBy { normalizeText(it) }
        val matchedAlbums = matched.map { it.album }.distinctBy { normalizeText(it) }
        val matchedGenres = matched.map { it.genre }.distinctBy { normalizeText(it) }

        return SearchCategorizedResults(
            tracks = matched,
            artists = matchedArtists,
            albums = matchedAlbums,
            genres = matchedGenres,
        )
    }

    internal fun matchesTrack(
        track: AudioTrack,
        tokens: List<String>,
        selectedFields: Set<SearchField>,
        fuzzyEnabled: Boolean,
    ): Boolean {
        val searchableValues = collectFieldValues(track, selectedFields)
        if (searchableValues.isEmpty()) return false

        val normalizedFields = searchableValues.map(::normalizeText)
        val combined = normalizedFields.joinToString(" ")

        // Fast exact multi-word substring check
        if (tokens.all { token -> combined.contains(token) }) {
            return true
        }

        // Folded diacritic fallback (e.g. "seki" matches "Şəki", "elcin" matches "Elçin")
        val foldedCombined = foldDiacritics(combined)
        val foldedTokens = tokens.map(::foldDiacritics)
        if (foldedTokens.all { token -> foldedCombined.contains(token) }) {
            return true
        }

        if (!fuzzyEnabled) return false

        // Word-level fuzzy check (only for tokens >= 4 chars so short queries stay precise)
        val words = foldedCombined.split(WORD_SPLIT_REGEX).filter { it.length >= 3 }
        if (words.isEmpty()) return false

        return foldedTokens.all { token ->
            if (foldedCombined.contains(token)) return@all true
            if (token.length < 4) return@all false
            val maxDist = if (token.length >= 7) 2 else 1
            words.any { word ->
                abs(word.length - token.length) <= maxDist &&
                    levenshteinBounded(token, word, maxDist) <= maxDist
            }
        }
    }

    private fun collectFieldValues(
        track: AudioTrack,
        selectedFields: Set<SearchField>,
    ): List<String> {
        return buildList(selectedFields.size) {
            if (SearchField.TITLE in selectedFields) add(track.title)
            if (SearchField.ARTIST in selectedFields) add(track.artist)
            if (SearchField.ALBUM_ARTIST in selectedFields) add(track.albumArtist)
            if (SearchField.ALBUM in selectedFields) add(track.album)
            if (SearchField.GENRE in selectedFields) add(track.genre)
            if (SearchField.COMPOSER in selectedFields && track.composer.isNotBlank()) add(track.composer)
            if (SearchField.YEAR in selectedFields && track.year > 0) add(track.year.toString())
            if (SearchField.FILE_NAME in selectedFields) add(track.displayName)
        }
    }

    internal fun normalizeText(input: String): String {
        return input.lowercase(AZ_LOCALE)
            .replace('ı', 'ı')
            .trim()
    }

    internal fun foldDiacritics(input: String): String {
        val replaced = buildString(input.length) {
            for (ch in input) {
                when (ch) {
                    'ə', 'Ə' -> append('e')
                    'ı' -> append('i')
                    'İ' -> append('i')
                    'ş', 'Ş' -> append('s')
                    'ç', 'Ç' -> append('c')
                    'ğ', 'Ğ' -> append('g')
                    'ö', 'Ö' -> append('o')
                    'ü', 'Ü' -> append('u')
                    else -> append(ch)
                }
            }
        }
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return buildString(decomposed.length) {
            for (ch in decomposed) {
                if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                    append(ch)
                }
            }
        }.lowercase(Locale.US)
    }

    internal fun levenshteinBounded(a: String, b: String, maxAllowed: Int): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > maxAllowed) return maxAllowed + 1
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxAllowed) return maxAllowed + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
