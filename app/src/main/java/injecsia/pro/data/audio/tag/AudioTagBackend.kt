package injecsia.pro.data.audio.tag

import android.content.IntentSender
import injecsia.pro.core.model.AudioTagDocument
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.TagArtworkEntry

sealed interface TagWriteOutcome {
    data class Success(
        val updatedDocument: AudioTagDocument,
        val backupFilePath: String? = null,
    ) : TagWriteOutcome

    data class RequiresPlatformConsent(
        val intentSender: IntentSender,
        val reason: String,
    ) : TagWriteOutcome

    data class Failure(
        val reason: String,
    ) : TagWriteOutcome
}

interface AudioTagBackend {
    suspend fun readDocument(track: AudioTrack, includePictures: Boolean = true): Result<AudioTagDocument>

    suspend fun writeTagsAndArtwork(
        track: AudioTrack,
        newRawPropertyMap: Map<String, List<String>>,
        newPictures: List<TagArtworkEntry>?,
        writePropertyMap: Boolean,
        writePictures: Boolean,
        keepFileBackup: Boolean,
    ): TagWriteOutcome
}
