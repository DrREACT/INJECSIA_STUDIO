package injecsia.pro.data.audio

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
import java.text.Collator
import java.util.Locale

data class FastScrollSection(
    val label: String,
    val firstIndex: Int,
)

object AudioSortFilterEngine {

    private val AZ_COLLATOR: Collator = Collator.getInstance(Locale.forLanguageTag("az-AZ")).apply {
        strength = Collator.PRIMARY
    }

    fun applyFilterAndSort(
        tracks: List<AudioTrack>,
        filter: AudioFilterCriteria,
        sort: AudioSortOption,
        favorites: Set<String>,
        statsMap: Map<String, TrackStatInfo>,
        ratingsMap: Map<String, Int>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<AudioTrack> {
        val filtered = filterTracks(
            tracks = tracks,
            filter = filter,
            favorites = favorites,
            statsMap = statsMap,
            nowMillis = nowMillis,
        )
        return sortTracks(
            tracks = filtered,
            sort = sort,
            statsMap = statsMap,
            ratingsMap = ratingsMap,
        )
    }

    fun filterTracks(
        tracks: List<AudioTrack>,
        filter: AudioFilterCriteria,
        favorites: Set<String>,
        statsMap: Map<String, TrackStatInfo>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<AudioTrack> {
        if (!filter.isActive) return tracks

        val nowSeconds = nowMillis / 1000L
        val recencyCutoffSec = when (filter.addedRecencyFilter) {
            AddedRecencyFilter.ALL -> null
            AddedRecencyFilter.LAST_7_DAYS -> nowSeconds - 7L * 86_400L
            AddedRecencyFilter.LAST_30_DAYS -> nowSeconds - 30L * 86_400L
            AddedRecencyFilter.LAST_90_DAYS -> nowSeconds - 90L * 86_400L
        }

        return tracks.filter { track ->
            if (filter.artist != null && !track.artist.equals(filter.artist, ignoreCase = true)) {
                return@filter false
            }
            if (filter.album != null && !track.album.equals(filter.album, ignoreCase = true)) {
                return@filter false
            }
            if (filter.genre != null && !track.genre.equals(filter.genre, ignoreCase = true)) {
                return@filter false
            }
            if (filter.minYear != null && (track.year <= 0 || track.year < filter.minYear)) {
                return@filter false
            }
            if (filter.maxYear != null && (track.year <= 0 || track.year > filter.maxYear)) {
                return@filter false
            }
            when (filter.durationFilter) {
                DurationFilter.ALL -> Unit
                DurationFilter.UNDER_2_MIN -> if (track.durationMillis !in 1L until 120_000L) return@filter false
                DurationFilter.TWO_TO_5_MIN -> if (track.durationMillis !in 120_000L..300_000L) return@filter false
                DurationFilter.OVER_5_MIN -> if (track.durationMillis <= 300_000L) return@filter false
            }
            if (filter.formats.isNotEmpty() &&
                filter.formats.none { it.equals(track.fileFormat, ignoreCase = true) }
            ) {
                return@filter false
            }
            when (filter.losslessFilter) {
                LosslessFilter.ALL -> Unit
                LosslessFilter.LOSSLESS_ONLY -> if (!track.isLossless) return@filter false
                LosslessFilter.LOSSY_ONLY -> if (track.isLossless) return@filter false
            }
            if (filter.favoritesOnly && track.contentUri !in favorites) {
                return@filter false
            }
            val playCount = statsMap[track.contentUri]?.playCount ?: 0
            when (filter.playCountFilter) {
                PlayCountFilter.ALL -> Unit
                PlayCountFilter.NEVER_PLAYED -> if (playCount > 0) return@filter false
                PlayCountFilter.PLAYED_AT_LEAST_ONCE -> if (playCount <= 0) return@filter false
                PlayCountFilter.FREQUENT_5_PLUS -> if (playCount < 5) return@filter false
            }
            if (recencyCutoffSec != null && track.dateAddedSeconds < recencyCutoffSec) {
                return@filter false
            }
            true
        }
    }

    fun sortTracks(
        tracks: List<AudioTrack>,
        sort: AudioSortOption,
        statsMap: Map<String, TrackStatInfo>,
        ratingsMap: Map<String, Int>,
    ): List<AudioTrack> {
        val comparator = Comparator<AudioTrack> { a, b ->
            val cmp = when (sort.field) {
                AudioSortField.TITLE -> compareText(a.title, b.title)
                AudioSortField.ARTIST -> compareText(a.artist, b.artist)
                AudioSortField.ALBUM -> compareText(a.album, b.album)
                AudioSortField.ALBUM_ARTIST -> compareText(a.albumArtist, b.albumArtist)
                AudioSortField.GENRE -> compareText(a.genre, b.genre)
                AudioSortField.YEAR -> a.year.compareTo(b.year)
                AudioSortField.DURATION -> a.durationMillis.compareTo(b.durationMillis)
                AudioSortField.FILE_SIZE -> a.fileSizeBytes.compareTo(b.fileSizeBytes)
                AudioSortField.DATE_ADDED -> a.dateAddedSeconds.compareTo(b.dateAddedSeconds)
                AudioSortField.LAST_PLAYED -> {
                    val la = statsMap[a.contentUri]?.lastPlayedAt ?: 0L
                    val lb = statsMap[b.contentUri]?.lastPlayedAt ?: 0L
                    la.compareTo(lb)
                }
                AudioSortField.PLAY_COUNT -> {
                    val pa = statsMap[a.contentUri]?.playCount ?: 0
                    val pb = statsMap[b.contentUri]?.playCount ?: 0
                    pa.compareTo(pb)
                }
                AudioSortField.RATING -> {
                    val ra = ratingsMap[a.contentUri] ?: 0
                    val rb = ratingsMap[b.contentUri] ?: 0
                    ra.compareTo(rb)
                }
            }
            val directed = if (sort.direction == SortDirection.ASCENDING) cmp else -cmp
            if (directed != 0) directed else compareText(a.title, b.title)
        }
        return tracks.sortedWith(comparator)
    }

    fun buildFastScrollSections(
        tracks: List<AudioTrack>,
        sortField: AudioSortField,
    ): List<FastScrollSection> {
        val supportsAlpha = sortField in setOf(
            AudioSortField.TITLE,
            AudioSortField.ARTIST,
            AudioSortField.ALBUM,
            AudioSortField.ALBUM_ARTIST,
            AudioSortField.GENRE,
        )
        if (!supportsAlpha || tracks.size < 8) return emptyList()

        val seen = LinkedHashMap<String, Int>()
        val locale = Locale.forLanguageTag("az-AZ")
        tracks.forEachIndexed { index, track ->
            val raw = when (sortField) {
                AudioSortField.ARTIST -> track.artist
                AudioSortField.ALBUM -> track.album
                AudioSortField.ALBUM_ARTIST -> track.albumArtist
                AudioSortField.GENRE -> track.genre
                else -> track.title
            }.trim()
            val firstChar = raw.firstOrNull()
            val label = if (firstChar != null && firstChar.isLetter()) {
                firstChar.toString().uppercase(locale)
            } else {
                "#"
            }
            seen.putIfAbsent(label, index)
        }
        return seen.entries.map { (label, idx) -> FastScrollSection(label, idx) }
    }

    private fun compareText(a: String, b: String): Int {
        return AZ_COLLATOR.compare(a, b)
    }
}
