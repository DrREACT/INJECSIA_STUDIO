package injecsia.pro

import injecsia.pro.advanced.cue.CueParserAndSerializer
import injecsia.pro.advanced.lyrics.LyricsParserAndSerializer
import injecsia.pro.advanced.metadata.ExtendedMetadataReader
import injecsia.pro.advanced.podcast.RssFeedParser
import injecsia.pro.advanced.timer.SleepTimerManager
import injecsia.pro.advanced.visualizer.AudioVisualizerAnalyzer
import injecsia.pro.core.model.AudioContainerType
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.ContainerInspection
import injecsia.pro.core.model.FormatCapabilityStatus
import injecsia.pro.core.model.FormatSupportProfile
import injecsia.pro.core.model.LyricsFormatType
import injecsia.pro.core.model.SleepTimerMode
import injecsia.pro.core.model.TagField
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

class AudioPhase6UnitTest {

    @Test
    fun `lyrics parser handles enhanced LRC, multi-timestamp LRC, SRT, VTT, TXT and offset matching`() {
        val enhanced = """
            [ti:Test Song]
            [ar:INFECSIA]
            [offset:250]
            [00:05.00]<00:05.00>Salam <00:05.50>Dünya
            [00:10.00][00:20.00]Nəqərat sətri
        """.trimIndent()

        val doc = LyricsParserAndSerializer.parse("content://track/1", enhanced)
        assertEquals(LyricsFormatType.ENHANCED_LRC, doc.format)
        assertTrue(doc.isSynchronized)
        assertTrue(doc.hasWordTiming)
        assertEquals(3, doc.lines.size)
        assertEquals("Test Song", doc.title)
        assertEquals(250L, doc.offsetMs)
        assertEquals(2, doc.lines[0].words.size)
        // Positive offset (+250ms) shifts matching later: 5100ms - 250ms = 4850ms (< 5000ms), 5260ms - 250ms = 5010ms
        assertEquals(-1, doc.findActiveLineIndex(5_100L))
        assertEquals(0, doc.findActiveLineIndex(5_260L))
        assertEquals(2, doc.findActiveLineIndex(20_300L))

        val roundtrip = LyricsParserAndSerializer.serialize(doc, LyricsFormatType.ENHANCED_LRC)
        assertTrue(roundtrip.contains("<00:05.00>"))

        val srt = """
            1
            00:00:01,500 --> 00:00:04,000
            İlk sətir
            
            2
            00:00:05,000 --> 00:00:08,500
            İkinci sətir
        """.trimIndent()
        val srtDoc = LyricsParserAndSerializer.parse("content://track/2", srt)
        assertEquals(LyricsFormatType.SRT, srtDoc.format)
        assertEquals(1_500L, srtDoc.lines[0].startMs)
        assertEquals(4_000L, srtDoc.lines[0].endMs)

        val vtt = """
            WEBVTT

            00:02.000 --> 00:04.500
            VTT sətir
        """.trimIndent()
        val vttDoc = LyricsParserAndSerializer.parse("content://track/3", vtt)
        assertEquals(LyricsFormatType.VTT, vttDoc.format)
        assertEquals(2_000L, vttDoc.lines[0].startMs)

        val txtDoc = LyricsParserAndSerializer.parse("content://track/4", "Sadə mətn\nİkinci sətir")
        assertEquals(LyricsFormatType.TXT, txtDoc.format)
        assertFalse(txtDoc.isSynchronized)
    }

    @Test
    fun `cue sheet parser computes 75fps frames, track boundaries, and serializes cleanly`() {
        val cueRaw = """
            REM GENRE "Electronic"
            REM DATE 2025
            PERFORMER "INFECSIA"
            TITLE "Live Session"
            FILE "session.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Intro"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Main Theme"
                INDEX 00 02:30:00
                INDEX 01 02:31:37
        """.trimIndent()

        val doc = CueParserAndSerializer.parse(
            sourceUri = "content://cue/1",
            displayName = "session.cue",
            rawText = cueRaw,
            audioDurationMs = 300_000L,
        )
        assertEquals("Live Session", doc.title)
        assertEquals("Electronic", doc.genre)
        assertEquals(2, doc.tracks.size)
        // Track 1 should end at Track 2 INDEX 00 (150_000ms)
        assertEquals(0L, doc.tracks[0].index01Ms)
        assertEquals(150_000L, doc.tracks[0].endMs)
        // Track 2 INDEX 01 is 2m31s + 37/75s (~151_493ms), ending at audioDurationMs
        assertTrue(doc.tracks[1].index01Ms in 151_490L..151_496L)
        assertEquals(300_000L, doc.tracks[1].endMs)

        val serialized = CueParserAndSerializer.serialize(doc)
        assertTrue(serialized.contains("TRACK 01 AUDIO"))
        assertTrue(serialized.contains("INDEX 01 02:31:37"))
    }

    @Test
    fun `rss parser extracts channel metadata, episodes, durations, and rejects invalid xml`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Tech Audio AZ</title>
                <itunes:author>INFECSIA</itunes:author>
                <description>Audio engineering podkastı</description>
                <item>
                  <guid>ep-1</guid>
                  <title>DSP &amp; Hi-Res</title>
                  <itunes:duration>01:02:05</itunes:duration>
                  <enclosure url="https://example.com/ep1.mp3" type="audio/mpeg" />
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val parsed = RssFeedParser.parse("https://example.com/feed.xml", xml).getOrThrow()
        assertEquals("Tech Audio AZ", parsed.feed.title)
        assertEquals("INFECSIA", parsed.feed.author)
        assertEquals(1, parsed.episodes.size)
        assertEquals("DSP & Hi-Res", parsed.episodes[0].title)
        assertEquals((3600L + 120L + 5L) * 1000L, parsed.episodes[0].durationMillis)

        val invalid = RssFeedParser.parse("https://example.com/bad", "<html>not a feed</html>")
        assertTrue(invalid.isFailure)
    }

    @Test
    fun `visualizer analyzer stays idle without observers and computes accurate radix2 FFT peak`() {
        val analyzer = AudioVisualizerAnalyzer(preferencesStore = null)
        // Disabled + 0 observers -> no audio tap overhead
        assertFalse(analyzer.shouldCaptureAudio())
        analyzer.setEnabled(true)
        assertFalse(analyzer.shouldCaptureAudio())
        analyzer.registerUiObserver()
        assertTrue(analyzer.shouldCaptureAudio())
        analyzer.unregisterUiObserver()
        assertFalse(analyzer.shouldCaptureAudio())

        // Verify Cooley-Tukey Radix-2 FFT peak bin on pure sine signal at bin k = 16
        val n = AudioVisualizerAnalyzer.FFT_SIZE
        val real = FloatArray(n)
        val imag = FloatArray(n)
        val targetBin = 16
        for (i in 0 until n) {
            real[i] = sin(2.0 * PI * targetBin * i / n).toFloat()
        }
        AudioVisualizerAnalyzer.radix2Fft(real, imag)

        var peakBin = 0
        var peakMag = -1f
        for (k in 0 until n / 2) {
            val mag = hypot(real[k], imag[k])
            if (mag > peakMag) {
                peakMag = mag
                peakBin = k
            }
        }
        assertEquals(targetBin, peakBin)
        assertTrue(peakMag > n / 3f)
    }

    @Test
    fun `sleep timer respects bit-perfect lock warning and end-of-track expiration`() {
        var expired = false
        var bitPerfect = true
        val manager = SleepTimerManager(
            isBitPerfectLockedProvider = { bitPerfect },
            onExpireStopPlayback = { expired = true },
            dispatcher = Dispatchers.Unconfined,
        )

        manager.startMinutesTimer(minutes = 15, fadeOutEnabled = true)
        assertTrue(manager.state.value.isActive)
        assertEquals(SleepTimerMode.DURATION_MINUTES, manager.state.value.mode)
        assertTrue(manager.state.value.bitPerfectFadeWarning)

        bitPerfect = false
        manager.startEndOfTrackTimer(fadeOutEnabled = true)
        assertFalse(manager.state.value.bitPerfectFadeWarning)
        assertEquals(SleepTimerMode.END_OF_TRACK, manager.state.value.mode)

        manager.onMediaItemNaturalEndedOrTransitioned(isChapterOrTrackEnd = true)
        assertTrue(expired)
        assertFalse(manager.state.value.isActive)
    }

    @Test
    fun `extended metadata reader extracts read-only fields cleanly`() {
        val profile = FormatSupportProfile(
            containerType = AudioContainerType.FLAC,
            status = FormatCapabilityStatus.READ_WRITE,
            canReadTags = true,
            canWriteTags = true,
            canReadArtwork = true,
            canWriteArtwork = true,
            tagStandard = "Vorbis",
            supportedFields = TagField.entries.toSet(),
            notes = "Tam dəstək",
        )
        val doc = AudioTagDocument(
            contentUri = "content://audio/99",
            displayName = "track.flac",
            fields = mapOf(
                TagField.TITLE to "Track",
                TagField.BPM to "128",
                TagField.CONDUCTOR to "Maestro",
            ),
            rawPropertyMap = mapOf(
                "ISRC" to listOf("AZ-INF-25-00001"),
                "REPLAYGAIN_TRACK_GAIN" to listOf("-6.45 dB"),
                "LYRICS" to listOf("[00:01.00]Salam"),
            ),
            pictures = emptyList(),
            inspection = ContainerInspection(
                containerType = AudioContainerType.FLAC,
                containerLabel = "FLAC",
                codecLabel = "FLAC",
                tagStandard = "Vorbis Comments",
                supportProfile = profile,
                headerVerified = true,
                bitDepthBits = 24,
                sampleRateFromHeader = 96000,
                channelsFromHeader = 2,
            ),
            bitrateKbps = 980,
            sampleRateHz = 96000,
            channels = 2,
            bitDepthBits = 24,
            durationMillis = 180_000L,
            fileSizeBytes = 25_000_000L,
            lastModifiedMillis = 0L,
            mimeType = "audio/flac",
            locationLabel = "Music/track.flac",
        )
        val ext = ExtendedMetadataReader.extractFromDocument(doc)
        assertEquals("128", ext.bpm)
        assertEquals("Maestro", ext.conductor)
        assertEquals("AZ-INF-25-00001", ext.isrc)
        assertEquals("-6.45 dB", ext.replayGainTrackGain)
        assertNotNull(ext.lyrics)
        assertTrue(ext.lyrics.contains("Salam"))
    }
}
