package injecsia.pro

import injecsia.pro.core.model.AudioContainerType
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.BatchFieldEdit
import injecsia.pro.core.model.BatchFieldMode
import injecsia.pro.core.model.BatchFileResultStatus
import injecsia.pro.core.model.CoverArtSourceType
import injecsia.pro.core.model.FormatCapabilityStatus
import injecsia.pro.core.model.TagField
import injecsia.pro.data.audio.tag.AudioContainerInspector
import injecsia.pro.data.audio.tag.TagDiffAndPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioPhase3UnitTest {

    private fun sampleTrack(
        id: String = "1",
        uri: String = "content://media/external/audio/media/$id",
        displayName: String = "track_$id.flac",
    ): AudioTrack {
        return AudioTrack(
            id = id,
            contentUri = uri,
            title = "Track $id",
            artist = "Artist $id",
            album = "Album $id",
            albumArtist = "Artist $id",
            genre = "Electronic",
            durationMillis = 210_000L,
            fileSizeBytes = 25_000_000L,
            mimeType = "audio/flac",
            displayName = displayName,
            dateAddedSeconds = 1_700_000_000L,
            trackNumber = 1,
            folderName = "Music",
            folderKey = "folder_music",
            sourceType = AudioSourceType.MEDIA_STORE,
        )
    }

    private fun buildFlacHeaderBytes(
        sampleRateHz: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val bytes = ByteArray(4 + 4 + 34)
        "fLaC".encodeToByteArray().copyInto(bytes, 0)
        // Metadata block header: last=1 (0x80) | type=0 (STREAMINFO), length = 34
        bytes[4] = 0x80.toByte()
        bytes[7] = 34.toByte()
        // STREAMINFO starts at index 8; sampleRate(20b), channels-1(3b), bps-1(5b) sit at si+10..si+13
        val si = 8
        val chMinus1 = (channels - 1) and 0x07
        val bpsMinus1 = (bitsPerSample - 1) and 0x1F
        bytes[si + 10] = ((sampleRateHz ushr 12) and 0xFF).toByte()
        bytes[si + 11] = ((sampleRateHz ushr 4) and 0xFF).toByte()
        bytes[si + 12] = (((sampleRateHz and 0x0F) shl 4) or (chMinus1 shl 1) or ((bpsMinus1 ushr 4) and 0x01)).toByte()
        bytes[si + 13] = ((bpsMinus1 and 0x0F) shl 4).toByte()
        return bytes
    }

    private fun buildWaveHeaderBytes(
        sampleRateHz: Int,
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val bytes = ByteArray(44)
        "RIFF".encodeToByteArray().copyInto(bytes, 0)
        "WAVE".encodeToByteArray().copyInto(bytes, 8)
        "fmt ".encodeToByteArray().copyInto(bytes, 12)
        // fmt chunk size = 16 (LE) at offset 16..19
        bytes[16] = 16
        // audioFormat = 1 (PCM) at 20..21
        bytes[20] = 1
        // channels (LE u16) at 22..23
        bytes[22] = (channels and 0xFF).toByte()
        bytes[23] = ((channels ushr 8) and 0xFF).toByte()
        // sampleRate (LE u32) at 24..27
        bytes[24] = (sampleRateHz and 0xFF).toByte()
        bytes[25] = ((sampleRateHz ushr 8) and 0xFF).toByte()
        bytes[26] = ((sampleRateHz ushr 16) and 0xFF).toByte()
        bytes[27] = ((sampleRateHz ushr 24) and 0xFF).toByte()
        // bitsPerSample (LE u16) at 34..35 (fmtData=20, +14 = 34)
        bytes[34] = (bitsPerSample and 0xFF).toByte()
        bytes[35] = ((bitsPerSample ushr 8) and 0xFF).toByte()
        return bytes
    }

    private fun buildAiffHeaderBytes(
        channels: Int,
        bitsPerSample: Int,
    ): ByteArray {
        val bytes = ByteArray(38)
        "FORM".encodeToByteArray().copyInto(bytes, 0)
        "AIFF".encodeToByteArray().copyInto(bytes, 8)
        "COMM".encodeToByteArray().copyInto(bytes, 12)
        // chunk size = 18 (BE)
        bytes[19] = 18
        // channels (BE u16) at commData = 20
        bytes[20] = ((channels ushr 8) and 0xFF).toByte()
        bytes[21] = (channels and 0xFF).toByte()
        // sampleSize (BE u16) at commData + 6 = 26
        bytes[26] = ((bitsPerSample ushr 8) and 0xFF).toByte()
        bytes[27] = (bitsPerSample and 0xFF).toByte()
        return bytes
    }

    @Test
    fun `container inspector verifies real magic bytes bit depth sample rate and mismatched extensions`() {
        // Native 24-bit / 96kHz FLAC even if disguised with .mp3 extension
        val flacBytes = buildFlacHeaderBytes(sampleRateHz = 96_000, channels = 2, bitsPerSample = 24)
        val flacInfo = AudioContainerInspector.inspectBytes(flacBytes, "disguised.mp3", "audio/mpeg")
        assertEquals(AudioContainerType.FLAC, flacInfo.containerType)
        assertEquals(FormatCapabilityStatus.READ_WRITE, flacInfo.supportProfile.status)
        assertTrue(flacInfo.headerVerified)
        assertEquals(24, flacInfo.bitDepthBits)
        assertEquals(96_000, flacInfo.sampleRateFromHeader)
        assertEquals(2, flacInfo.channelsFromHeader)

        // ID3v2.4 MP3 header
        val mp3Bytes = ByteArray(32).apply {
            "ID3".encodeToByteArray().copyInto(this, 0)
            this[3] = 4 // ID3v2.4
        }
        val mp3Info = AudioContainerInspector.inspectBytes(mp3Bytes, "song.mp3", "audio/mpeg")
        assertEquals(AudioContainerType.MP3, mp3Info.containerType)
        assertEquals("ID3v2.4 / ID3v1", mp3Info.tagStandard)
        assertTrue(mp3Info.headerVerified)

        // Ogg Vorbis vs Ogg Opus
        val oggVorbisBytes = ByteArray(64).apply { "OggS".encodeToByteArray().copyInto(this, 0) }
        val oggOpusBytes = ByteArray(64).apply {
            "OggS".encodeToByteArray().copyInto(this, 0)
            "OpusHead".encodeToByteArray().copyInto(this, 28)
        }
        assertEquals(AudioContainerType.OGG_VORBIS, AudioContainerInspector.inspectBytes(oggVorbisBytes, "v.ogg", "").containerType)
        assertEquals(AudioContainerType.OPUS, AudioContainerInspector.inspectBytes(oggOpusBytes, "o.opus", "").containerType)

        // MP4 / M4A ftyp
        val mp4Bytes = ByteArray(24).apply { "ftypM4A ".encodeToByteArray().copyInto(this, 4) }
        assertEquals(AudioContainerType.MP4_M4A, AudioContainerInspector.inspectBytes(mp4Bytes, "track.m4a", "audio/mp4").containerType)

        // WAV 16-bit 44.1kHz stereo
        val wavBytes = buildWaveHeaderBytes(sampleRateHz = 44_100, channels = 2, bitsPerSample = 16)
        val wavInfo = AudioContainerInspector.inspectBytes(wavBytes, "master.wav", "audio/wav")
        assertEquals(AudioContainerType.WAV, wavInfo.containerType)
        assertEquals(FormatCapabilityStatus.PARTIAL, wavInfo.supportProfile.status)
        assertEquals(16, wavInfo.bitDepthBits)
        assertEquals(44_100, wavInfo.sampleRateFromHeader)
        assertEquals(2, wavInfo.channelsFromHeader)

        // AIFF 24-bit
        val aiffBytes = buildAiffHeaderBytes(channels = 2, bitsPerSample = 24)
        val aiffInfo = AudioContainerInspector.inspectBytes(aiffBytes, "studio.aiff", "audio/aiff")
        assertEquals(AudioContainerType.AIFF, aiffInfo.containerType)
        assertEquals(24, aiffInfo.bitDepthBits)

        // APE, WavPack, DSF (writeable partial 1-bit), DFF (read-only 1-bit), WMA ASF
        assertEquals(AudioContainerType.APE, AudioContainerInspector.inspectBytes("MAC 1234".encodeToByteArray(), "a.ape", "").containerType)
        assertEquals(AudioContainerType.WAVPACK, AudioContainerInspector.inspectBytes("wvpk1234".encodeToByteArray(), "a.wv", "").containerType)
        val dsfInfo = AudioContainerInspector.inspectBytes("DSD 1234".encodeToByteArray(), "a.dsf", "")
        assertEquals(AudioContainerType.DSF, dsfInfo.containerType)
        assertEquals(1, dsfInfo.bitDepthBits)
        assertTrue(dsfInfo.supportProfile.canWriteTags)

        val dffInfo = AudioContainerInspector.inspectBytes("FRM81234".encodeToByteArray(), "a.dff", "")
        assertEquals(AudioContainerType.DFF, dffInfo.containerType)
        assertEquals(FormatCapabilityStatus.READ_ONLY, dffInfo.supportProfile.status)
        assertFalse(dffInfo.supportProfile.canWriteTags)

        val asfBytes = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75,
            0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
            0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(),
            0x00, 0x62, 0xCE.toByte(), 0x6C,
        )
        assertEquals(AudioContainerType.WMA, AudioContainerInspector.inspectBytes(asfBytes, "a.wma", "").containerType)

        // Corrupt/unknown header
        val junk = ByteArray(16) { 0x12 }
        val unknown = AudioContainerInspector.inspectBytes(junk, "mystery.bin", "application/octet-stream")
        assertEquals(AudioContainerType.UNKNOWN, unknown.containerType)
        assertEquals(FormatCapabilityStatus.UNSUPPORTED, unknown.supportProfile.status)
        assertFalse(unknown.headerVerified)
        assertNull(unknown.bitDepthBits)
    }

    @Test
    fun `extractFields and mergeFieldsOntoRawPropertyMap support all 21 fields and preserve unknown frames`() {
        val rawMap = linkedMapOf(
            "TITLE" to listOf("Qarabağ Şikəstəsi"),
            "ARTIST" to listOf("Alim Qasımov"),
            "ALBUM" to listOf("Muğam"),
            "ALBUMARTIST" to listOf("Alim Qasımov"),
            "GENRE" to listOf("Muğam"),
            "COMPOSER" to listOf("Xalq"),
            "CONDUCTOR" to listOf("Niyazi"),
            "DATE" to listOf("2021-05-14"),
            "TRACKNUMBER" to listOf("3/12"),
            "DISCNUMBER" to listOf("1/2"),
            "COMMENT" to listOf("Live mastering"),
            "DESCRIPTION" to listOf("Baku concert"),
            "COPYRIGHT" to listOf("2021 INFECSIA"),
            "PUBLISHER" to listOf("Baku Records"),
            "LABEL" to listOf("Caspian Audio"),
            "GROUPING" to listOf("Classical East"),
            "BPM" to listOf("92"),
            "RATING" to listOf("95"),
            // Custom unknown frames that MUST survive any tag edit untouched
            "CUSTOM_REPLAYGAIN_TRACK_GAIN" to listOf("-4.21 dB"),
            "TSRC" to listOf("AZ-INF-21-00003"),
        )

        val extracted = TagDiffAndPlanner.extractFieldsFromPropertyMap(rawMap)
        assertEquals("Qarabağ Şikəstəsi", extracted[TagField.TITLE])
        assertEquals("2021", extracted[TagField.YEAR])
        assertEquals("2021-05-14", extracted[TagField.RELEASE_DATE])
        assertEquals("3", extracted[TagField.TRACK_NUMBER])
        assertEquals("12", extracted[TagField.TOTAL_TRACKS])
        assertEquals("1", extracted[TagField.DISC_NUMBER])
        assertEquals("2", extracted[TagField.TOTAL_DISCS])
        assertEquals("92", extracted[TagField.BPM])
        assertEquals("95", extracted[TagField.RATING])

        val edited = extracted.toMutableMap().apply {
            this[TagField.TITLE] = "Qarabağ Şikəstəsi (Remastered)"
            this[TagField.TRACK_NUMBER] = "4"
            this[TagField.COMMENT] = "" // Explicit clear
        }
        val flacSupport = AudioContainerInspector.profileFor(AudioContainerType.FLAC).supportedFields
        val merged = TagDiffAndPlanner.mergeFieldsOntoRawPropertyMap(
            existingRaw = rawMap,
            originalFields = extracted,
            editedFields = edited,
            supportedFields = flacSupport,
        )

        assertEquals(listOf("Qarabağ Şikəstəsi (Remastered)"), merged["TITLE"])
        assertEquals(listOf("4/12"), merged["TRACKNUMBER"])
        assertEquals(listOf("12"), merged["TOTALTRACKS"])
        assertFalse(merged.containsKey("COMMENT"))
        // Unmodified & unknown custom frames preserved byte-for-byte
        assertEquals(listOf("-4.21 dB"), merged["CUSTOM_REPLAYGAIN_TRACK_GAIN"])
        assertEquals(listOf("AZ-INF-21-00003"), merged["TSRC"])
        assertEquals(listOf("Baku Records"), merged["PUBLISHER"])
    }

    @Test
    fun `batch planner enforces tri-state modes safe blank handling and partial unsupported warnings`() {
        val flacProfile = AudioContainerInspector.profileFor(AudioContainerType.FLAC)
        val apeProfile = AudioContainerInspector.profileFor(AudioContainerType.APE) // RATING unsupported
        val dffProfile = AudioContainerInspector.profileFor(AudioContainerType.DFF) // READ_ONLY

        val original = mapOf(
            TagField.ARTIST to "Old Artist",
            TagField.ALBUM to "Old Album",
            TagField.COMMENT to "Remove me",
            TagField.RATING to "80",
        )

        val edits = listOf(
            BatchFieldEdit(TagField.ARTIST, BatchFieldMode.KEEP_UNCHANGED, "Ignored"),
            BatchFieldEdit(TagField.ALBUM, BatchFieldMode.SET_VALUE, "Unified Album"),
            // Blank SET_VALUE must NOT erase!
            BatchFieldEdit(TagField.GENRE, BatchFieldMode.SET_VALUE, "   "),
            BatchFieldEdit(TagField.COMMENT, BatchFieldMode.CLEAR_VALUE, ""),
            BatchFieldEdit(TagField.RATING, BatchFieldMode.SET_VALUE, "100"),
        )

        val flacPlan = TagDiffAndPlanner.buildBatchPlanForTrack(sampleTrack("1"), original, edits, flacProfile)
        assertEquals(BatchFileResultStatus.SUCCESS, flacPlan.statusPreview)
        assertEquals(3, flacPlan.diffs.size) // ALBUM, COMMENT, RATING
        assertTrue(flacPlan.unsupportedRequestedFields.isEmpty())

        val apePlan = TagDiffAndPlanner.buildBatchPlanForTrack(sampleTrack("2", displayName = "t.ape"), original, edits, apeProfile)
        assertEquals(BatchFileResultStatus.PARTIAL, apePlan.statusPreview)
        assertEquals(listOf(TagField.RATING), apePlan.unsupportedRequestedFields)
        assertEquals(2, apePlan.diffs.size)

        val dffPlan = TagDiffAndPlanner.buildBatchPlanForTrack(sampleTrack("3", displayName = "t.dff"), original, edits, dffProfile)
        assertEquals(BatchFileResultStatus.SKIPPED, dffPlan.statusPreview)
        assertTrue(dffPlan.diffs.isEmpty())
    }

    @Test
    fun `cover art folder priority rename safety conflict resolution and json roundtrip work deterministically`() {
        val sorted = TagDiffAndPlanner.sortFolderCoverCandidates(
            listOf(
                "notes.txt" to "uri://txt",
                "track01.flac" to "uri://flac",
                "zeta_art.png" to "uri://zeta",
                "album.JPG" to "uri://album",
                "front.jpg" to "uri://front",
                "cover.png" to "uri://cover",
                "folder.jpg" to "uri://folder",
            ),
        )
        assertEquals(
            listOf(
                CoverArtSourceType.FOLDER_JPG,
                CoverArtSourceType.COVER_JPG,
                CoverArtSourceType.FRONT_JPG,
                CoverArtSourceType.ALBUM_JPG,
                CoverArtSourceType.FOLDER_OTHER,
            ),
            sorted.map { it.sourceType },
        )

        // Rename sanitization & extension preservation
        assertEquals("New Mix.flac", TagDiffAndPlanner.buildSafeRenamedFileName("New Mix", "old.flac").getOrThrow())
        assertEquals("New Mix.flac", TagDiffAndPlanner.buildSafeRenamedFileName("New Mix.FLAC", "old.flac").getOrThrow())
        assertTrue(TagDiffAndPlanner.buildSafeRenamedFileName("bad/name", "old.flac").isFailure)
        assertTrue(TagDiffAndPlanner.buildSafeRenamedFileName("..", "old.flac").isFailure)
        assertTrue(TagDiffAndPlanner.buildSafeRenamedFileName("   ", "old.flac").isFailure)

        // Conflict auto-rename
        val existing = setOf("track.mp3", "track (1).mp3")
        assertEquals("track (2).mp3", TagDiffAndPlanner.resolveConflictAutoRename("track.mp3", existing))

        // Pure-Kotlin JSON snapshot & diff summary roundtrip with Unicode and quotes
        val snapshot = mapOf(
            TagField.TITLE to "Şəki \"Axşamları\"\nLive",
            TagField.ARTIST to "Alim\\Qasımov",
            TagField.YEAR to "2024",
        )
        val json = TagDiffAndPlanner.serializeFieldMap(snapshot)
        val restored = TagDiffAndPlanner.deserializeFieldMap(json)
        assertEquals(snapshot, restored)

        val diffs = TagDiffAndPlanner.computeFieldDiffs(
            mapOf(TagField.TITLE to "Old"),
            mapOf(TagField.TITLE to "New Title", TagField.COMMENT to ""),
            setOf(TagField.TITLE, TagField.COMMENT),
        )
        val summaryJson = TagDiffAndPlanner.serializeDiffSummary(diffs, coverNote = "Cover yeniləndi")
        val readable = TagDiffAndPlanner.summarizeAuditChanges(summaryJson)
        assertTrue(readable.contains("New Title"))
        assertTrue(readable.contains("Cover yeniləndi"))
    }
}
