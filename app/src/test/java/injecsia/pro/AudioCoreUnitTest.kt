package injecsia.pro

import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaybackQueue
import injecsia.pro.core.ui.formatDurationMmSs
import injecsia.pro.core.ui.formatPositionMmSs
import injecsia.pro.data.audio.AudioScanner
import injecsia.pro.data.audio.MediaStoreAudioDataSource
import injecsia.pro.data.audio.SafAudioDataSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioCoreUnitTest {

    private fun sampleTrack(
        id: String,
        uri: String,
        displayName: String,
        size: Long = 1024L,
        duration: Long = 180_000L,
        folderKey: String = "folder_1",
    ): AudioTrack {
        return AudioTrack(
            id = id,
            contentUri = uri,
            title = id,
            artist = "Artist",
            album = "Album",
            albumArtist = "Artist",
            genre = "Electronic",
            durationMillis = duration,
            fileSizeBytes = size,
            mimeType = "audio/mpeg",
            displayName = displayName,
            dateAddedSeconds = 1_700_000_000L,
            trackNumber = 1,
            folderName = "Music",
            folderKey = folderKey,
            sourceType = AudioSourceType.MEDIA_STORE,
        )
    }

    @Test
    fun `deduplicateTracks removes duplicate URIs and identical file signatures`() {
        val t1 = sampleTrack("1", "content://media/external/audio/media/1", "song.mp3", 5000L, 120_000L)
        val t1SameUri = sampleTrack("1b", "content://media/external/audio/media/1", "song.mp3", 5000L, 120_000L)
        val t1SafDuplicate = sampleTrack(
            id = "saf_1",
            uri = "content://com.android.externalstorage.documents/tree/primary/document/song.mp3",
            displayName = "song.mp3",
            size = 5000L,
            duration = 120_000L,
        )
        val t2Different = sampleTrack("2", "content://media/external/audio/media/2", "other.flac", 9000L, 210_000L)

        val result = AudioScanner.deduplicateTracks(listOf(t1, t1SameUri, t1SafDuplicate, t2Different))
        assertEquals(2, result.size)
        assertEquals(listOf("1", "2"), result.map { it.id })
    }

    @Test
    fun `saf audio candidate filter accepts supported audio and rejects video or images`() {
        assertTrue(SafAudioDataSource.isSupportedAudioCandidate("track.mp3", "audio/mpeg"))
        assertTrue(SafAudioDataSource.isSupportedAudioCandidate("lossless.flac", "audio/flac"))
        assertTrue(SafAudioDataSource.isSupportedAudioCandidate("voice.opus", "application/ogg"))
        assertTrue(SafAudioDataSource.isSupportedAudioCandidate("sample.m4a", ""))
        assertTrue(SafAudioDataSource.isSupportedAudioCandidate("wave.wav", ""))
        assertFalse(SafAudioDataSource.isSupportedAudioCandidate("clip.mp4", "video/mp4"))
        assertFalse(SafAudioDataSource.isSupportedAudioCandidate("cover.jpg", "image/jpeg"))
        assertFalse(SafAudioDataSource.isSupportedAudioCandidate("notes.txt", "text/plain"))
    }

    @Test
    fun `tag normalization and extension stripping handle unknown and blank tags`() {
        assertEquals("Track 01", MediaStoreAudioDataSource.stripExtension("Track 01.flac"))
        assertEquals("NoExt", MediaStoreAudioDataSource.stripExtension("NoExt"))
        assertEquals(
            MediaStoreAudioDataSource.UNKNOWN_ARTIST,
            MediaStoreAudioDataSource.normalizeTag("<unknown>", MediaStoreAudioDataSource.UNKNOWN_ARTIST),
        )
        assertEquals(
            MediaStoreAudioDataSource.UNKNOWN_ALBUM,
            MediaStoreAudioDataSource.normalizeTag("   ", MediaStoreAudioDataSource.UNKNOWN_ALBUM),
        )
        assertEquals(
            "Daft Punk",
            MediaStoreAudioDataSource.normalizeTag(" Daft Punk ", MediaStoreAudioDataSource.UNKNOWN_ARTIST),
        )
    }

    @Test
    fun `playback queue exposes previous current and upcoming tracks accurately`() {
        val tracks = listOf(
            sampleTrack("1", "uri://1", "a.mp3"),
            sampleTrack("2", "uri://2", "b.mp3"),
            sampleTrack("3", "uri://3", "c.mp3"),
        )
        val queue = PlaybackQueue(items = tracks, currentIndex = 1)
        assertEquals("2", queue.currentTrack?.id)
        assertEquals(listOf("1"), queue.previousTracks.map { it.id })
        assertEquals(listOf("3"), queue.upcomingTracks.map { it.id })

        val emptyQueue = PlaybackQueue()
        assertNull(emptyQueue.currentTrack)
        assertTrue(emptyQueue.previousTracks.isEmpty())
        assertTrue(emptyQueue.upcomingTracks.isEmpty())
    }

    @Test
    fun `time formatters format duration and position correctly`() {
        assertEquals("--:--", formatDurationMmSs(0L))
        assertEquals("--:--", formatDurationMmSs(-500L))
        assertEquals("01:05", formatDurationMmSs(65_000L))
        assertEquals("61:01", formatDurationMmSs(3_661_000L))

        assertEquals("00:00", formatPositionMmSs(0L))
        assertEquals("00:00", formatPositionMmSs(-100L))
        assertEquals("02:30", formatPositionMmSs(150_000L))
    }
}
