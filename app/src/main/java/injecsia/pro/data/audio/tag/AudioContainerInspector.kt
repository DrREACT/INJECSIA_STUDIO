package injecsia.pro.data.audio.tag

import injecsia.pro.core.model.AudioContainerType
import injecsia.pro.core.model.ContainerInspection
import injecsia.pro.core.model.FormatCapabilityStatus
import injecsia.pro.core.model.FormatSupportProfile
import injecsia.pro.core.model.TagField
import java.util.Locale

object AudioContainerInspector {

    private val CORE_FIELDS = setOf(
        TagField.TITLE,
        TagField.ARTIST,
        TagField.ALBUM,
        TagField.ALBUM_ARTIST,
        TagField.GENRE,
        TagField.COMPOSER,
        TagField.CONDUCTOR,
        TagField.YEAR,
        TagField.RELEASE_DATE,
        TagField.TRACK_NUMBER,
        TagField.TOTAL_TRACKS,
        TagField.DISC_NUMBER,
        TagField.TOTAL_DISCS,
        TagField.COMMENT,
        TagField.DESCRIPTION,
        TagField.COPYRIGHT,
        TagField.PUBLISHER,
        TagField.RECORD_LABEL,
        TagField.GROUPING,
        TagField.BPM,
        TagField.RATING,
    )

    private val WAV_PARTIAL_FIELDS = setOf(
        TagField.TITLE,
        TagField.ARTIST,
        TagField.ALBUM,
        TagField.GENRE,
        TagField.YEAR,
        TagField.RELEASE_DATE,
        TagField.TRACK_NUMBER,
        TagField.COMMENT,
        TagField.COPYRIGHT,
    )

    fun profileFor(containerType: AudioContainerType): FormatSupportProfile {
        return when (containerType) {
            AudioContainerType.MP3 -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_WRITE,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "ID3v2.3 / ID3v2.4 (UTF-8) + ID3v1",
                supportedFields = CORE_FIELDS,
                notes = "Tam ID3v2 metadata və APIC üz qabığı dəstəyi.",
            )

            AudioContainerType.FLAC -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_WRITE,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "Vorbis Comments + METADATA_BLOCK_PICTURE",
                supportedFields = CORE_FIELDS,
                notes = "Tam Vorbis Comments və FLAC Picture bloku dəstəyi.",
            )

            AudioContainerType.OGG_VORBIS -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_WRITE,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "Vorbis Comments (Ogg) + METADATA_BLOCK_PICTURE",
                supportedFields = CORE_FIELDS,
                notes = "Vorbis Comments və şəkil bloku dəstəyi.",
            )

            AudioContainerType.OPUS -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_WRITE,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "OpusTags (Vorbis Comments) + PICTURE",
                supportedFields = CORE_FIELDS,
                notes = "Opus Vorbis Comments və üz qabığı dəstəyi.",
            )

            AudioContainerType.MP4_M4A -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_WRITE,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "MP4 / iTunes Atom (ilst / covr)",
                supportedFields = CORE_FIELDS,
                notes = "MP4/M4A atom əsaslı metadata və üz qabığı dəstəyi.",
            )

            AudioContainerType.WAV -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "RIFF INFO + ID3v2 in WAV",
                supportedFields = CORE_FIELDS,
                notes = "WAV daxilində ID3v2 və RIFF INFO blokları qorunur; bəzi köhnə pleyerlər yalnız əsas RIFF sahələrini (${WAV_PARTIAL_FIELDS.size}) oxuyur.",
            )

            AudioContainerType.AIFF -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "AIFF ID3v2 Chunk",
                supportedFields = CORE_FIELDS,
                notes = "AIFF konteynerində ID3v2 chunk oxuma/yazma dəstəklənir.",
            )

            AudioContainerType.APE -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "APEv2",
                supportedFields = CORE_FIELDS - setOf(TagField.RATING),
                notes = "APEv2 tag formatı; bəzi xüsusi sahələr provider məhdudiyyətindən asılı ola bilər.",
            )

            AudioContainerType.WAVPACK -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "APEv2 (WavPack)",
                supportedFields = CORE_FIELDS - setOf(TagField.RATING),
                notes = "WavPack APEv2 tag oxuma və yazma.",
            )

            AudioContainerType.WMA -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "ASF / WMA Extended Content",
                supportedFields = CORE_FIELDS - setOf(TagField.GROUPING),
                notes = "ASF/WMA metadata dəstəklənir.",
            )

            AudioContainerType.DSF -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.PARTIAL,
                canReadTags = true,
                canWriteTags = true,
                canReadArtwork = true,
                canWriteArtwork = true,
                tagStandard = "DSF ID3v2 Chunk",
                supportedFields = CORE_FIELDS,
                notes = "DSF daxili ID3v2 metadata dəstəklənir.",
            )

            AudioContainerType.DFF -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.READ_ONLY,
                canReadTags = true,
                canWriteTags = false,
                canReadArtwork = false,
                canWriteArtwork = false,
                tagStandard = "DSDIFF Chunk",
                supportedFields = emptySet(),
                notes = "DSDIFF (DFF) konteynerində birbaşa tag yazma dəstəklənmir.",
            )

            AudioContainerType.UNKNOWN -> FormatSupportProfile(
                containerType = containerType,
                status = FormatCapabilityStatus.UNSUPPORTED,
                canReadTags = false,
                canWriteTags = false,
                canReadArtwork = false,
                canWriteArtwork = false,
                tagStandard = "Unknown",
                supportedFields = emptySet(),
                notes = "Fayl konteyneri təhlükəsiz şəkildə müəyyən edilmədi.",
            )
        }
    }

    fun inspectBytes(
        headerBytes: ByteArray,
        displayName: String,
        mimeType: String,
    ): ContainerInspection {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val trimmedOffset = skipLeadingId3v2IfPresent(headerBytes)
        val hasId3Header = headerBytes.size >= 10 &&
            headerBytes[0] == 'I'.code.toByte() &&
            headerBytes[1] == 'D'.code.toByte() &&
            headerBytes[2] == '3'.code.toByte()
        val id3Version = if (hasId3Header) {
            "ID3v2.${headerBytes[3].toInt() and 0xFF}"
        } else {
            null
        }

        // Check actual magic signatures at offset 0 or right after prepended ID3v2 tag
        val container = detectContainer(headerBytes, trimmedOffset, ext, mimeType, hasId3Header)
        val profile = profileFor(container)
        val bitDepth = extractBitDepth(headerBytes, trimmedOffset, container)
        val headerSampleRate = extractSampleRate(headerBytes, trimmedOffset, container)
        val headerChannels = extractChannels(headerBytes, trimmedOffset, container)

        val codecLabel = when (container) {
            AudioContainerType.MP3 -> "MPEG-1/2 Layer III (MP3)"
            AudioContainerType.FLAC -> "FLAC Lossless"
            AudioContainerType.OGG_VORBIS -> "Vorbis"
            AudioContainerType.OPUS -> "Opus"
            AudioContainerType.MP4_M4A -> if (ext == "alac") "ALAC / AAC (MP4)" else "AAC / ALAC (ISO BMFF)"
            AudioContainerType.WAV -> "Linear PCM (RIFF WAVE)"
            AudioContainerType.AIFF -> "Linear PCM (AIFF)"
            AudioContainerType.APE -> "Monkey's Audio"
            AudioContainerType.WAVPACK -> "WavPack"
            AudioContainerType.WMA -> "WMA (ASF)"
            AudioContainerType.DSF -> "DSD (DSF)"
            AudioContainerType.DFF -> "DSD (DSDIFF)"
            AudioContainerType.UNKNOWN -> mimeType.ifBlank { "Unknown" }
        }

        val effectiveTagStd = if (container == AudioContainerType.MP3 && id3Version != null) {
            "$id3Version / ID3v1"
        } else {
            profile.tagStandard
        }

        val verified = matchesKnownSignature(headerBytes, trimmedOffset)
        return ContainerInspection(
            containerType = container,
            containerLabel = container.displayLabel,
            codecLabel = codecLabel,
            tagStandard = effectiveTagStd,
            supportProfile = profile,
            headerVerified = verified,
            bitDepthBits = bitDepth,
            sampleRateFromHeader = headerSampleRate,
            channelsFromHeader = headerChannels,
        )
    }

    private fun skipLeadingId3v2IfPresent(bytes: ByteArray): Int {
        if (bytes.size < 10) return 0
        if (bytes[0] != 'I'.code.toByte() || bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()) {
            return 0
        }
        val size = ((bytes[6].toInt() and 0x7F) shl 21) or
            ((bytes[7].toInt() and 0x7F) shl 14) or
            ((bytes[8].toInt() and 0x7F) shl 7) or
            (bytes[9].toInt() and 0x7F)
        val flags = bytes[5].toInt() and 0xFF
        val footer = if ((flags and 0x10) != 0) 10 else 0
        val total = 10 + size + footer
        return if (total in 10 until bytes.size) total else 0
    }

    private fun matchesKnownSignature(bytes: ByteArray, postId3Offset: Int): Boolean {
        if (bytes.size < 4) return false
        if (startsWithAscii(bytes, 0, "ID3") ||
            startsWithAscii(bytes, 0, "fLaC") ||
            startsWithAscii(bytes, postId3Offset, "fLaC") ||
            startsWithAscii(bytes, 0, "OggS") ||
            startsWithAscii(bytes, 0, "RIFF") ||
            startsWithAscii(bytes, 0, "FORM") ||
            startsWithAscii(bytes, 0, "MAC ") ||
            startsWithAscii(bytes, 0, "wvpk") ||
            startsWithAscii(bytes, 0, "DSD ") ||
            startsWithAscii(bytes, 0, "FRM8") ||
            startsWithAscii(bytes, 4, "ftyp")
        ) {
            return true
        }
        if (isAsfHeader(bytes)) return true
        // Raw MP3 frame sync (11 bits = 1)
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return b0 == 0xFF && (b1 and 0xE0) == 0xE0
    }

    private fun detectContainer(
        bytes: ByteArray,
        postId3Offset: Int,
        ext: String,
        mimeType: String,
        hasId3Header: Boolean,
    ): AudioContainerType {
        if (startsWithAscii(bytes, 0, "fLaC") || startsWithAscii(bytes, postId3Offset, "fLaC")) {
            return AudioContainerType.FLAC
        }
        if (startsWithAscii(bytes, 0, "OggS")) {
            return if (containsAscii(bytes, "OpusHead", limit = 256)) {
                AudioContainerType.OPUS
            } else {
                AudioContainerType.OGG_VORBIS
            }
        }
        if (bytes.size >= 12 && startsWithAscii(bytes, 4, "ftyp")) {
            return AudioContainerType.MP4_M4A
        }
        if (bytes.size >= 12 && startsWithAscii(bytes, 0, "RIFF") && startsWithAscii(bytes, 8, "WAVE")) {
            return AudioContainerType.WAV
        }
        if (bytes.size >= 12 && startsWithAscii(bytes, 0, "FORM") &&
            (startsWithAscii(bytes, 8, "AIFF") || startsWithAscii(bytes, 8, "AIFC"))
        ) {
            return AudioContainerType.AIFF
        }
        if (startsWithAscii(bytes, 0, "MAC ")) return AudioContainerType.APE
        if (startsWithAscii(bytes, 0, "wvpk")) return AudioContainerType.WAVPACK
        if (startsWithAscii(bytes, 0, "DSD ")) return AudioContainerType.DSF
        if (startsWithAscii(bytes, 0, "FRM8")) return AudioContainerType.DFF
        if (isAsfHeader(bytes)) return AudioContainerType.WMA

        if (hasId3Header) {
            if (ext == "dsf") return AudioContainerType.DSF
            if (ext == "aiff" || ext == "aif") return AudioContainerType.AIFF
            if (ext == "wav") return AudioContainerType.WAV
            return AudioContainerType.MP3
        }
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                return if (ext == "aac" && (b1 and 0x06) == 0x00) {
                    AudioContainerType.MP4_M4A
                } else {
                    AudioContainerType.MP3
                }
            }
        }

        return when (ext) {
            "mp3" -> AudioContainerType.MP3
            "flac" -> AudioContainerType.FLAC
            "ogg", "oga" -> AudioContainerType.OGG_VORBIS
            "opus" -> AudioContainerType.OPUS
            "m4a", "mp4", "m4b", "aac", "alac" -> AudioContainerType.MP4_M4A
            "wav", "pcm" -> AudioContainerType.WAV
            "aiff", "aif" -> AudioContainerType.AIFF
            "ape" -> AudioContainerType.APE
            "wv" -> AudioContainerType.WAVPACK
            "wma" -> AudioContainerType.WMA
            "dsf" -> AudioContainerType.DSF
            "dff" -> AudioContainerType.DFF
            else -> when {
                mimeType.contains("flac", ignoreCase = true) -> AudioContainerType.FLAC
                mimeType.contains("mpeg", ignoreCase = true) -> AudioContainerType.MP3
                mimeType.contains("opus", ignoreCase = true) -> AudioContainerType.OPUS
                mimeType.contains("ogg", ignoreCase = true) -> AudioContainerType.OGG_VORBIS
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> AudioContainerType.MP4_M4A
                mimeType.contains("wav", ignoreCase = true) || mimeType.contains("wave", ignoreCase = true) -> AudioContainerType.WAV
                else -> AudioContainerType.UNKNOWN
            }
        }
    }

    private fun extractBitDepth(
        bytes: ByteArray,
        postId3Offset: Int,
        container: AudioContainerType,
    ): Int? {
        return when (container) {
            AudioContainerType.FLAC -> {
                val flacOff = when {
                    startsWithAscii(bytes, 0, "fLaC") -> 0
                    startsWithAscii(bytes, postId3Offset, "fLaC") -> postId3Offset
                    else -> return null
                }
                // STREAMINFO starts at flacOff + 8 (after 4-byte fLaC + 4-byte metadata block header)
                val si = flacOff + 8
                if (bytes.size < si + 14) return null
                val b12 = bytes[si + 12].toInt() and 0xFF
                val b13 = bytes[si + 13].toInt() and 0xFF
                val bpsMinus1 = ((b12 and 0x01) shl 4) or ((b13 ushr 4) and 0x0F)
                val bits = bpsMinus1 + 1
                bits.takeIf { it in 4..64 }
            }

            AudioContainerType.WAV -> {
                val fmtOffset = findRiffChunkDataOffset(bytes, "fmt ") ?: return null
                if (bytes.size < fmtOffset + 16) return null
                val bits = readLittleEndianUShort(bytes, fmtOffset + 14)
                bits.takeIf { it in 4..64 }
            }

            AudioContainerType.AIFF -> {
                val commOffset = findIffChunkDataOffset(bytes, "COMM") ?: return null
                if (bytes.size < commOffset + 8) return null
                val bits = readBigEndianUShort(bytes, commOffset + 6)
                bits.takeIf { it in 4..64 }
            }

            AudioContainerType.DSF -> 1 // DSD is 1-bit PDM stream
            AudioContainerType.DFF -> 1
            else -> null
        }
    }

    private fun extractSampleRate(
        bytes: ByteArray,
        postId3Offset: Int,
        container: AudioContainerType,
    ): Int? {
        return when (container) {
            AudioContainerType.FLAC -> {
                val flacOff = when {
                    startsWithAscii(bytes, 0, "fLaC") -> 0
                    startsWithAscii(bytes, postId3Offset, "fLaC") -> postId3Offset
                    else -> return null
                }
                val si = flacOff + 8
                if (bytes.size < si + 13) return null
                val b10 = bytes[si + 10].toInt() and 0xFF
                val b11 = bytes[si + 11].toInt() and 0xFF
                val b12 = bytes[si + 12].toInt() and 0xFF
                val sr = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                sr.takeIf { it in 8000..768000 }
            }

            AudioContainerType.WAV -> {
                val fmtOffset = findRiffChunkDataOffset(bytes, "fmt ") ?: return null
                if (bytes.size < fmtOffset + 8) return null
                readLittleEndianInt(bytes, fmtOffset + 4).takeIf { it in 8000..768000 }
            }

            else -> null
        }
    }

    private fun extractChannels(
        bytes: ByteArray,
        postId3Offset: Int,
        container: AudioContainerType,
    ): Int? {
        return when (container) {
            AudioContainerType.FLAC -> {
                val flacOff = when {
                    startsWithAscii(bytes, 0, "fLaC") -> 0
                    startsWithAscii(bytes, postId3Offset, "fLaC") -> postId3Offset
                    else -> return null
                }
                val si = flacOff + 8
                if (bytes.size < si + 13) return null
                val b12 = bytes[si + 12].toInt() and 0xFF
                (((b12 ushr 1) and 0x07) + 1).takeIf { it in 1..8 }
            }

            AudioContainerType.WAV -> {
                val fmtOffset = findRiffChunkDataOffset(bytes, "fmt ") ?: return null
                if (bytes.size < fmtOffset + 4) return null
                readLittleEndianUShort(bytes, fmtOffset + 2).takeIf { it in 1..16 }
            }

            AudioContainerType.AIFF -> {
                val commOffset = findIffChunkDataOffset(bytes, "COMM") ?: return null
                if (bytes.size < commOffset + 2) return null
                readBigEndianUShort(bytes, commOffset).takeIf { it in 1..16 }
            }

            else -> null
        }
    }

    private fun findRiffChunkDataOffset(bytes: ByteArray, chunkId: String): Int? {
        if (bytes.size < 12) return null
        var offset = 12
        while (offset + 8 <= bytes.size) {
            if (startsWithAscii(bytes, offset, chunkId)) {
                return offset + 8
            }
            val chunkSize = readLittleEndianInt(bytes, offset + 4)
            if (chunkSize < 0) return null
            val padded = chunkSize + (chunkSize and 1)
            val next = offset + 8 + padded
            if (next <= offset) return null
            offset = next
        }
        return null
    }

    private fun findIffChunkDataOffset(bytes: ByteArray, chunkId: String): Int? {
        if (bytes.size < 12) return null
        var offset = 12
        while (offset + 8 <= bytes.size) {
            if (startsWithAscii(bytes, offset, chunkId)) {
                return offset + 8
            }
            val chunkSize = readBigEndianInt(bytes, offset + 4)
            if (chunkSize < 0) return null
            val padded = chunkSize + (chunkSize and 1)
            val next = offset + 8 + padded
            if (next <= offset) return null
            offset = next
        }
        return null
    }

    private fun readLittleEndianUShort(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readBigEndianUShort(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
    }

    private fun readLittleEndianInt(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun startsWithAscii(bytes: ByteArray, offset: Int, token: String): Boolean {
        if (offset < 0 || offset + token.length > bytes.size) return false
        for (i in token.indices) {
            if (bytes[offset + i] != token[i].code.toByte()) return false
        }
        return true
    }

    private fun containsAscii(bytes: ByteArray, token: String, limit: Int): Boolean {
        val maxEnd = minOf(bytes.size, limit) - token.length
        if (maxEnd < 0) return false
        for (i in 0..maxEnd) {
            if (startsWithAscii(bytes, i, token)) return true
        }
        return false
    }

    private fun isAsfHeader(bytes: ByteArray): Boolean {
        // ASF Header Object GUID: 30 26 B2 75 8E 66 CF 11 A6 D9 00 AA 00 62 CE 6C
        val guid = byteArrayOf(
            0x30, 0x26, 0xB2.toByte(), 0x75,
            0x8E.toByte(), 0x66, 0xCF.toByte(), 0x11,
            0xA6.toByte(), 0xD9.toByte(), 0x00, 0xAA.toByte(),
            0x00, 0x62, 0xCE.toByte(), 0x6C,
        )
        if (bytes.size < guid.size) return false
        for (i in guid.indices) {
            if (bytes[i] != guid[i]) return false
        }
        return true
    }
}
