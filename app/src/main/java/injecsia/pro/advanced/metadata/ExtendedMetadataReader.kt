package injecsia.pro.advanced.metadata

import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.ExtendedAudioMetadata
import injecsia.pro.core.model.TagField

/**
 * Read-only extended metadata inspector extracted from TagLib property maps.
 * Strictly isolated from Tag Editor write paths unless user explicitly saves tags there.
 */
object ExtendedMetadataReader {

    fun extractFromDocument(doc: AudioTagDocument): ExtendedAudioMetadata {
        val raw = doc.rawPropertyMap
        fun firstOf(vararg keys: String): String {
            for (k in keys) {
                val found = raw.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }
                    ?.value?.firstOrNull { it.isNotBlank() }
                if (!found.isNullOrBlank()) return found.trim()
            }
            return ""
        }

        return ExtendedAudioMetadata(
            albumArtist = doc.fields[TagField.ALBUM_ARTIST].orEmpty().ifBlank { firstOf("ALBUMARTIST", "ALBUM ARTIST") },
            composer = doc.fields[TagField.COMPOSER].orEmpty().ifBlank { firstOf("COMPOSER") },
            conductor = doc.fields[TagField.CONDUCTOR].orEmpty().ifBlank { firstOf("CONDUCTOR") },
            genre = doc.fields[TagField.GENRE].orEmpty().ifBlank { firstOf("GENRE") },
            year = doc.fields[TagField.YEAR].orEmpty().ifBlank { firstOf("DATE", "YEAR") },
            trackNumber = doc.fields[TagField.TRACK_NUMBER].orEmpty().ifBlank { firstOf("TRACKNUMBER", "TRACK") },
            discNumber = doc.fields[TagField.DISC_NUMBER].orEmpty().ifBlank { firstOf("DISCNUMBER", "DISC") },
            lyrics = firstOf("LYRICS", "UNSYNCEDLYRICS", "SYNCEDLYRICS", "UNSYNCED LYRICS"),
            comment = doc.fields[TagField.COMMENT].orEmpty().ifBlank { firstOf("COMMENT", "DESCRIPTION") },
            copyright = doc.fields[TagField.COPYRIGHT].orEmpty().ifBlank { firstOf("COPYRIGHT") },
            publisher = doc.fields[TagField.PUBLISHER].orEmpty().ifBlank { firstOf("PUBLISHER", "ORGANIZATION", "LABEL") },
            isrc = firstOf("ISRC", "TSRC"),
            bpm = doc.fields[TagField.BPM].orEmpty().ifBlank { firstOf("BPM", "TBPM") },
            replayGainTrackGain = firstOf("REPLAYGAIN_TRACK_GAIN", "REPLAYGAIN TRACK GAIN"),
            replayGainAlbumGain = firstOf("REPLAYGAIN_ALBUM_GAIN", "REPLAYGAIN ALBUM GAIN"),
            replayGainTrackPeak = firstOf("REPLAYGAIN_TRACK_PEAK", "REPLAYGAIN TRACK PEAK"),
            hasEmbeddedArtwork = doc.pictures.isNotEmpty(),
        )
    }
}
