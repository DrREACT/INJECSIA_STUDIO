package injecsia.pro

import injecsia.pro.core.model.AddedRecencyFilter
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioSortField
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.DurationFilter
import injecsia.pro.core.model.LosslessFilter
import injecsia.pro.core.model.PlayCountFilter
import injecsia.pro.core.model.PlaybackEndStatus
import injecsia.pro.core.model.PlaylistTrackEntry
import injecsia.pro.core.model.SearchConfig
import injecsia.pro.core.model.SearchField
import injecsia.pro.core.model.SmartConditionField
import injecsia.pro.core.model.SmartConditionOperator
import injecsia.pro.core.model.SmartPlaylistCombinator
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.SmartPlaylistLimit
import injecsia.pro.core.model.SmartPlaylistRule
import injecsia.pro.core.model.SmartSortOrder
import injecsia.pro.core.model.SortDirection
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.data.audio.AudioSearchEngine
import injecsia.pro.data.audio.AudioSortFilterEngine
import injecsia.pro.data.audio.M3uPlaylistCodec
import injecsia.pro.data.audio.PlaybackStatsTracker
import injecsia.pro.data.audio.SmartPlaylistEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPhase2UnitTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        albumArtist: String = artist,
        genre: String = "Electronic",
        composer: String = "",
        year: Int = 2022,
        durationMs: Long = 200_000L,
        sizeBytes: Long = 5_000_000L,
        mimeType: String = "audio/mpeg",
        displayName: String = "$title.mp3",
        dateAddedSec: Long = 1_700_000_000L,
    ): AudioTrack {
        return AudioTrack(
            id = id,
            contentUri = "content://media/external/audio/media/$id",
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            genre = genre,
            composer = composer,
            year = year,
            durationMillis = durationMs,
            fileSizeBytes = sizeBytes,
            mimeType = mimeType,
            displayName = displayName,
            dateAddedSeconds = dateAddedSec,
            trackNumber = 1,
            folderName = "Music",
            folderKey = "folder_music",
            sourceType = AudioSourceType.MEDIA_STORE,
        )
    }

    @Test
    fun `search supports Azerbaijani unicode diacritics multi-word composer year filename and fuzzy`() {
        val tracks = listOf(
            track(
                id = "1",
                title = "Şəki Axşamları",
                artist = "Elçin Məmmədov",
                album = "Qarabağ Səsləri",
                genre = "Muğam",
                composer = "Üzeyir Hacıbəyli",
                year = 2019,
                displayName = "seki_axsam_master.flac",
                mimeType = "audio/flac",
            ),
            track(
                id = "2",
                title = "Bakı Gecəsi",
                artist = "Aygün",
                album = "Xəzər",
                genre = "Pop",
                composer = "Tofiq Quliyev",
                year = 2024,
                displayName = "baki_gecesi.mp3",
            ),
        )

        // Diacritic folding + multi-word partial search
        val azFolded = AudioSearchEngine.search(tracks, SearchConfig(query = "seki elcin"))
        assertEquals(listOf("1"), azFolded.tracks.map { it.id })

        // Case-insensitive Azerbaijani uppercase İ / Ə
        val azUpper = AudioSearchEngine.search(tracks, SearchConfig(query = "İFA" /* no match */))
        assertTrue(azUpper.tracks.isEmpty())
        val azTitle = AudioSearchEngine.search(tracks, SearchConfig(query = "ŞƏKİ"))
        assertEquals(listOf("1"), azTitle.tracks.map { it.id })

        // Composer & Year field-restricted search
        val composerSearch = AudioSearchEngine.search(
            tracks,
            SearchConfig(query = "Tofiq 2024", selectedFields = setOf(SearchField.COMPOSER, SearchField.YEAR)),
        )
        assertEquals(listOf("2"), composerSearch.tracks.map { it.id })

        // Filename search only
        val fileSearch = AudioSearchEngine.search(
            tracks,
            SearchConfig(query = "master.flac", selectedFields = setOf(SearchField.FILE_NAME)),
        )
        assertEquals(listOf("1"), fileSearch.tracks.map { it.id })

        // Fuzzy typo tolerance ("qarabaq" -> "Qarabağ", "axsamları" -> "axşamlari" / "axşamları")
        val fuzzySearch = AudioSearchEngine.search(
            tracks,
            SearchConfig(query = "qarabaq", fuzzyEnabled = true),
        )
        assertEquals(listOf("1"), fuzzySearch.tracks.map { it.id })
        assertEquals(listOf("Elçin Məmmədov"), fuzzySearch.artists)
        assertEquals(listOf("Qarabağ Səsləri"), fuzzySearch.albums)
        assertEquals(listOf("Muğam"), fuzzySearch.genres)
    }

    @Test
    fun `sort and multi-criteria filtering handles all 12 sort fields and simultaneous filters`() {
        val nowMs = 1_700_000_000_000L
        val nowSec = nowMs / 1000L
        val t1 = track(
            id = "1",
            title = "Alpha",
            artist = "Zed",
            album = "Beta",
            albumArtist = "AA2",
            genre = "Rock",
            year = 2018,
            durationMs = 240_000L, // 4 min
            sizeBytes = 30_000_000L,
            mimeType = "audio/flac",
            displayName = "alpha.flac",
            dateAddedSec = nowSec - 2L * 86_400L,
        )
        val t2 = track(
            id = "2",
            title = "Omega",
            artist = "Amy",
            album = "Gamma",
            albumArtist = "AA1",
            genre = "Jazz",
            year = 2023,
            durationMs = 90_000L, // 1.5 min
            sizeBytes = 3_000_000L,
            mimeType = "audio/mpeg",
            displayName = "omega.mp3",
            dateAddedSec = nowSec - 40L * 86_400L,
        )
        val t3 = track(
            id = "3",
            title = "Delta",
            artist = "Zed",
            album = "Beta",
            albumArtist = "AA2",
            genre = "Rock",
            year = 2020,
            durationMs = 360_000L, // 6 min
            sizeBytes = 45_000_000L,
            mimeType = "audio/flac",
            displayName = "delta.flac",
            dateAddedSec = nowSec - 5L * 86_400L,
        )

        val tracks = listOf(t1, t2, t3)
        val favorites = setOf(t1.contentUri, t3.contentUri)
        val stats = mapOf(
            t1.contentUri to TrackStatInfo(t1.contentUri, playCount = 7, lastPlayedAt = nowMs - 10_000L),
            t2.contentUri to TrackStatInfo(t2.contentUri, playCount = 1, lastPlayedAt = nowMs - 500L),
        )
        val ratings = mapOf(t1.contentUri to 5, t2.contentUri to 2, t3.contentUri to 4)

        // Verify sorting across all 12 fields
        for (field in AudioSortField.entries) {
            val asc = AudioSortFilterEngine.sortTracks(tracks, AudioSortOption(field, SortDirection.ASCENDING), stats, ratings)
            val desc = AudioSortFilterEngine.sortTracks(tracks, AudioSortOption(field, SortDirection.DESCENDING), stats, ratings)
            assertEquals(3, asc.size)
            assertEquals(3, desc.size)
        }

        assertEquals(
            listOf("3", "1", "2"),
            AudioSortFilterEngine.sortTracks(tracks, AudioSortOption(AudioSortField.FILE_SIZE, SortDirection.DESCENDING), stats, ratings).map { it.id },
        )
        assertEquals(
            listOf("1", "3", "2"),
            AudioSortFilterEngine.sortTracks(tracks, AudioSortOption(AudioSortField.RATING, SortDirection.DESCENDING), stats, ratings).map { it.id },
        )

        // Multi-criteria simultaneous filter: Artist=Zed + Genre=Rock + Year 2017..2021 + FLAC + Lossless + Fav + 5+ plays + 7 days + 2-5 min
        val complexFilter = AudioFilterCriteria(
            artist = "Zed",
            album = "Beta",
            genre = "Rock",
            minYear = 2017,
            maxYear = 2021,
            durationFilter = DurationFilter.TWO_TO_5_MIN,
            formats = setOf("FLAC"),
            losslessFilter = LosslessFilter.LOSSLESS_ONLY,
            favoritesOnly = true,
            playCountFilter = PlayCountFilter.FREQUENT_5_PLUS,
            addedRecencyFilter = AddedRecencyFilter.LAST_7_DAYS,
        )
        val filtered = AudioSortFilterEngine.applyFilterAndSort(
            tracks = tracks,
            filter = complexFilter,
            sort = AudioSortOption(AudioSortField.TITLE, SortDirection.ASCENDING),
            favorites = favorites,
            statsMap = stats,
            ratingsMap = ratings,
            nowMillis = nowMs,
        )
        assertEquals(listOf("1"), filtered.map { it.id })

        // Fast scroll sections (>= 8 tracks)
        val manyTracks = ('A'..'J').mapIndexed { i, ch -> track(id = "$i", title = "$ch Song") }
        val sections = AudioSortFilterEngine.buildFastScrollSections(manyTracks, AudioSortField.TITLE)
        assertEquals(10, sections.size)
        assertEquals("A", sections.first().label)
        assertEquals(0, sections.first().firstIndex)
    }

    @Test
    fun `playback stats evaluation avoids inflation on rapid skips and counts real listens`() {
        val rapidSkip = PlaybackStatsTracker.evaluateSession(
            trackDurationMillis = 180_000L,
            listenedDurationMillis = 1_200L,
            endedNaturally = false,
            endStatus = PlaybackEndStatus.SKIPPED,
        )
        assertFalse(rapidSkip.incrementPlayCount)
        assertFalse(rapidSkip.recordHistoryRow)

        val partialSkip = PlaybackStatsTracker.evaluateSession(
            trackDurationMillis = 180_000L,
            listenedDurationMillis = 5_000L,
            endedNaturally = false,
            endStatus = PlaybackEndStatus.SKIPPED,
        )
        assertFalse(partialSkip.incrementPlayCount)
        assertTrue(partialSkip.recordHistoryRow)

        val realListen = PlaybackStatsTracker.evaluateSession(
            trackDurationMillis = 180_000L,
            listenedDurationMillis = 20_000L,
            endedNaturally = false,
            endStatus = PlaybackEndStatus.STOPPED,
        )
        assertTrue(realListen.incrementPlayCount)
        assertTrue(realListen.recordHistoryRow)

        val completed = PlaybackStatsTracker.evaluateSession(
            trackDurationMillis = 12_000L,
            listenedDurationMillis = 6_000L,
            endedNaturally = true,
            endStatus = PlaybackEndStatus.COMPLETED,
        )
        assertTrue(completed.incrementPlayCount)
        assertTrue(completed.recordHistoryRow)
    }

    @Test
    fun `m3u8 export parse sanitizes unsafe lines and relinks moved tracks cleanly`() {
        val t1 = track(id = "10", title = "Night Ride", artist = "Kiasmos", displayName = "night_ride.flac", durationMs = 245_000L)
        val entries = listOf(
            PlaylistTrackEntry(
                entryId = 1L,
                playlistId = 1L,
                trackUri = t1.contentUri,
                position = 0,
                titleSnapshot = t1.title,
                artistSnapshot = t1.artist,
                albumSnapshot = t1.album,
                durationMillisSnapshot = t1.durationMillis,
                displayNameSnapshot = t1.displayName,
                isAvailable = true,
                track = t1,
            ),
        )

        val m3u = M3uPlaylistCodec.exportM3uContent("Azərbaycan Mix", entries)
        assertTrue(m3u.startsWith("#EXTM3U"))
        assertTrue(m3u.contains("#PLAYLIST:Azərbaycan Mix"))
        assertTrue(m3u.contains("#EXTINF:245,Kiasmos - Night Ride"))

        // Parse back plus malicious lines & a missing file & a moved URI matching by filename
        val injectedLines = m3u.lines() + listOf(
            "#EXTINF:180,Kiasmos - Night Ride",
            "file:///old_sd/Music/night_ride.flac",
            "javascript:alert(1)",
            "../../etc/passwd",
            "#EXTINF:120,Unknown - Lost Song",
            "content://missing/999",
        )
        val parsed = M3uPlaylistCodec.parseM3uLines(injectedLines)
        assertEquals("Azərbaycan Mix", parsed.playlistNameHint)
        assertEquals(3, parsed.entries.size) // javascript: and ../ rejected

        val (builtEntities, report) = M3uPlaylistCodec.matchAndBuildEntities(
            playlistId = 1L,
            parsedEntries = parsed.entries,
            libraryTracks = listOf(t1),
            nowMillis = 1_700_000_000_000L,
        )
        assertEquals(3, builtEntities.size)
        assertEquals(2, report.matchedCount) // 1 direct + 1 relinked by night_ride.flac
        assertEquals(1, report.relinkedCount)
        assertEquals(1, report.unavailableCount)
    }

    @Test
    fun `smart playlist evaluator covers AND OR NOT all 11 fields limits and serialization`() {
        val nowMs = 1_700_000_000_000L
        val flacFav = track("1", "Muğam Suite", artist = "Alim", album = "Live", genre = "Muğam", year = 2020, durationMs = 250_000L, mimeType = "audio/flac", displayName = "mugam.flac")
        val mp3Old = track("2", "Pop Track", artist = "PopStar", album = "Hits", genre = "Pop", year = 2010, durationMs = 120_000L, mimeType = "audio/mpeg")
        val tracks = listOf(flacFav, mp3Old)
        val favorites = setOf(flacFav.contentUri)
        val stats = mapOf(
            flacFav.contentUri to TrackStatInfo(flacFav.contentUri, playCount = 10, lastPlayedAt = nowMs - 2L * 86_400_000L),
            mp3Old.contentUri to TrackStatInfo(mp3Old.contentUri, playCount = 0, lastPlayedAt = null),
        )
        val ratings = mapOf(flacFav.contentUri to 5, mp3Old.contentUri to 2)

        val allElevenRules = listOf(
            SmartPlaylistRule(SmartConditionField.ARTIST, SmartConditionOperator.CONTAINS, "alim"),
            SmartPlaylistRule(SmartConditionField.ALBUM, SmartConditionOperator.EQUALS, "Live"),
            SmartPlaylistRule(SmartConditionField.GENRE, SmartConditionOperator.CONTAINS, "mugam"),
            SmartPlaylistRule(SmartConditionField.YEAR, SmartConditionOperator.GREATER_OR_EQUAL, "2020"),
            SmartPlaylistRule(SmartConditionField.RATING, SmartConditionOperator.GREATER_OR_EQUAL, "5"),
            SmartPlaylistRule(SmartConditionField.PLAY_COUNT, SmartConditionOperator.GREATER_THAN, "5"),
            SmartPlaylistRule(SmartConditionField.LAST_PLAYED_DAYS_AGO, SmartConditionOperator.WITHIN_LAST_DAYS, "7"),
            SmartPlaylistRule(SmartConditionField.DURATION_SECONDS, SmartConditionOperator.GREATER_THAN, "200"),
            SmartPlaylistRule(SmartConditionField.FILE_FORMAT, SmartConditionOperator.EQUALS, "FLAC"),
            SmartPlaylistRule(SmartConditionField.LOSSLESS, SmartConditionOperator.IS_TRUE, ""),
            SmartPlaylistRule(SmartConditionField.FAVORITE, SmartConditionOperator.IS_TRUE, ""),
        )

        val andDef = SmartPlaylistDefinition(
            id = 1L,
            name = "Strict AND",
            description = "Strict test",
            combinator = SmartPlaylistCombinator.AND,
            rules = allElevenRules,
            limit = SmartPlaylistLimit.LIMIT_20,
            sortOrder = SmartSortOrder.RATING_DESC,
        )
        assertEquals(listOf("1"), SmartPlaylistEvaluator.evaluate(andDef, tracks, favorites, stats, ratings, nowMs).map { it.id })

        val notDef = andDef.copy(combinator = SmartPlaylistCombinator.NOT)
        assertEquals(listOf("2"), SmartPlaylistEvaluator.evaluate(notDef, tracks, favorites, stats, ratings, nowMs).map { it.id })

        val orDef = SmartPlaylistDefinition(
            id = 2L,
            name = "OR",
            description = "OR test",
            combinator = SmartPlaylistCombinator.OR,
            rules = listOf(
                SmartPlaylistRule(SmartConditionField.FAVORITE, SmartConditionOperator.IS_TRUE, ""),
                SmartPlaylistRule(SmartConditionField.YEAR, SmartConditionOperator.LESS_THAN, "2012"),
            ),
            limit = SmartPlaylistLimit.LIMIT_20,
            sortOrder = SmartSortOrder.TITLE_ASC,
        )
        assertEquals(listOf("1", "2"), SmartPlaylistEvaluator.evaluate(orDef, tracks, favorites, stats, ratings, nowMs).map { it.id })

        // Rule serialization round-trip preserves escaping
        val roundTripped = SmartPlaylistEvaluator.deserializeRules(SmartPlaylistEvaluator.serializeRules(allElevenRules))
        assertEquals(allElevenRules, roundTripped)
    }
}
