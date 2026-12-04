package injecsia.pro.core.model

import java.util.Locale

enum class AudioSourceType {
    MEDIA_STORE,
    SAF,
}

data class AudioTrack(
    val id: String,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val durationMillis: Long,
    val fileSizeBytes: Long,
    val mimeType: String,
    val displayName: String,
    val dateAddedSeconds: Long,
    val trackNumber: Int,
    val folderName: String,
    val folderKey: String,
    val albumId: Long? = null,
    val sourceType: AudioSourceType = AudioSourceType.MEDIA_STORE,
    val sourceRootUri: String? = null,
    val composer: String = "",
    val year: Int = 0,
    val clipStartMs: Long? = null,
    val clipEndMs: Long? = null,
    val mediaCategory: MediaItemCategory = MediaItemCategory.MUSIC,
    val chapterIndex: Int? = null,
    val sourceEntityId: Long? = null,
) {
    val fileFormat: String
        get() {
            val ext = displayName.substringAfterLast('.', "").trim().uppercase(Locale.US)
            if (ext.isNotBlank() && ext.length <= 6) return ext
            return when {
                mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) -> "M4A"
                mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                mimeType.contains("ogg", ignoreCase = true) -> "OGG"
                mimeType.contains("wav", ignoreCase = true) || mimeType.contains("wave", ignoreCase = true) -> "WAV"
                else -> "AUDIO"
            }
        }

    val isLossless: Boolean
        get() = fileFormat in LOSSLESS_FORMATS ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true) ||
            mimeType.contains("wav", ignoreCase = true) ||
            mimeType.contains("pcm", ignoreCase = true)

    val dedupSignature: String
        get() = if (fileSizeBytes > 0L && durationMillis > 0L) {
            "${displayName.lowercase()}|$fileSizeBytes|$durationMillis"
        } else {
            contentUri
        }

    companion object {
        private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "PCM", "ALAC", "AIFF", "AIF", "APE", "WV", "DSF", "DFF")
    }
}
