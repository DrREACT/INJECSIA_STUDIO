package injecsia.pro.core.model

enum class AudioContainerType(val displayLabel: String) {
    MP3("MP3 (MPEG Audio)"),
    FLAC("FLAC"),
    OGG_VORBIS("Ogg Vorbis"),
    OPUS("Ogg Opus"),
    MP4_M4A("MP4 / M4A / AAC"),
    WAV("WAV / RIFF PCM"),
    AIFF("AIFF"),
    APE("Monkey's Audio (APE)"),
    WAVPACK("WavPack"),
    WMA("Windows Media Audio (WMA/ASF)"),
    DSF("DSF (DSD Stream File)"),
    DFF("DSDIFF (DFF)"),
    UNKNOWN("Unknown"),
}

enum class FormatCapabilityStatus(val badgeText: String) {
    READ_WRITE("READ + WRITE"),
    PARTIAL("PARTIAL"),
    READ_ONLY("READ ONLY"),
    UNSUPPORTED("UNSUPPORTED"),
}

data class FormatSupportProfile(
    val containerType: AudioContainerType,
    val status: FormatCapabilityStatus,
    val canReadTags: Boolean,
    val canWriteTags: Boolean,
    val canReadArtwork: Boolean,
    val canWriteArtwork: Boolean,
    val tagStandard: String,
    val supportedFields: Set<TagField>,
    val notes: String,
)

enum class TagField(
    val propertyKey: String,
    val labelAz: String,
    val isNumeric: Boolean = false,
) {
    TITLE("TITLE", "Başlıq (Title)"),
    ARTIST("ARTIST", "İfaçı (Artist)"),
    ALBUM("ALBUM", "Albom (Album)"),
    ALBUM_ARTIST("ALBUMARTIST", "Albom ifaçısı (Album Artist)"),
    GENRE("GENRE", "Janr (Genre)"),
    COMPOSER("COMPOSER", "Bəstəkar (Composer)"),
    CONDUCTOR("CONDUCTOR", "Dirijor (Conductor)"),
    YEAR("YEAR", "İl (Year)", isNumeric = true),
    RELEASE_DATE("DATE", "Buraxılış tarixi (Release Date)"),
    TRACK_NUMBER("TRACKNUMBER", "Trek nömrəsi (Track #)", isNumeric = true),
    TOTAL_TRACKS("TOTALTRACKS", "Ümumi trek sayı (Total Tracks)", isNumeric = true),
    DISC_NUMBER("DISCNUMBER", "Disk nömrəsi (Disc #)", isNumeric = true),
    TOTAL_DISCS("TOTALDISCS", "Ümumi disk sayı (Total Discs)", isNumeric = true),
    COMMENT("COMMENT", "Şərh (Comment)"),
    DESCRIPTION("DESCRIPTION", "Təsvir (Description)"),
    COPYRIGHT("COPYRIGHT", "Müəllif hüququ (Copyright)"),
    PUBLISHER("PUBLISHER", "Nəşriyyat (Publisher)"),
    RECORD_LABEL("LABEL", "Səsyazma şirkəti (Record Label)"),
    GROUPING("GROUPING", "Qruplaşdırma (Grouping)"),
    BPM("BPM", "Temp (BPM)", isNumeric = true),
    RATING("RATING", "Reytinq (Rating 0–100 / 1–5)", isNumeric = true),
}

data class TagArtworkEntry(
    val data: ByteArray,
    val mimeType: String,
    val pictureType: String = "Front Cover",
    val description: String = "",
) {
    val sizeBytes: Int get() = data.size

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TagArtworkEntry) return false
        return mimeType == other.mimeType &&
            pictureType == other.pictureType &&
            description == other.description &&
            data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var result = data.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + pictureType.hashCode()
        result = 31 * result + description.hashCode()
        return result
    }
}

data class ContainerInspection(
    val containerType: AudioContainerType,
    val containerLabel: String,
    val codecLabel: String,
    val tagStandard: String,
    val supportProfile: FormatSupportProfile,
    val headerVerified: Boolean,
    val bitDepthBits: Int? = null,
    val sampleRateFromHeader: Int? = null,
    val channelsFromHeader: Int? = null,
)

data class AudioTagDocument(
    val contentUri: String,
    val displayName: String,
    val fields: Map<TagField, String>,
    val rawPropertyMap: Map<String, List<String>>,
    val pictures: List<TagArtworkEntry>,
    val inspection: ContainerInspection,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val channels: Int?,
    val bitDepthBits: Int?,
    val durationMillis: Long,
    val fileSizeBytes: Long,
    val lastModifiedMillis: Long?,
    val mimeType: String,
    val locationLabel: String,
)

data class FieldDiffItem(
    val field: TagField,
    val oldValue: String,
    val newValue: String,
)

enum class BatchFieldMode {
    KEEP_UNCHANGED,
    SET_VALUE,
    CLEAR_VALUE,
}

data class BatchFieldEdit(
    val field: TagField,
    val mode: BatchFieldMode = BatchFieldMode.KEEP_UNCHANGED,
    val value: String = "",
)

enum class BatchFileResultStatus(val badgeText: String) {
    SUCCESS("SUCCESS"),
    FAILED("FAILED"),
    PARTIAL("PARTIAL"),
    SKIPPED("SKIPPED"),
}

data class BatchTrackPlan(
    val track: AudioTrack,
    val diffs: List<FieldDiffItem>,
    val unsupportedRequestedFields: List<TagField>,
    val statusPreview: BatchFileResultStatus,
    val reason: String? = null,
)

data class BatchTrackOutcome(
    val trackUri: String,
    val displayName: String,
    val status: BatchFileResultStatus,
    val updatedFieldsCount: Int,
    val message: String,
)

data class BatchEditResultSummary(
    val batchGroupId: String,
    val totalCount: Int,
    val successCount: Int,
    val partialCount: Int,
    val failedCount: Int,
    val skippedCount: Int,
    val outcomes: List<BatchTrackOutcome>,
)

enum class CoverArtSourceType(val priorityOrder: Int, val labelAz: String) {
    EMBEDDED(1, "Fayl daxili (Embedded)"),
    FOLDER_JPG(2, "Qovluq: folder.jpg"),
    COVER_JPG(3, "Qovluq: cover.jpg"),
    FRONT_JPG(4, "Qovluq: front.jpg"),
    ALBUM_JPG(5, "Qovluq: album.jpg"),
    FOLDER_OTHER(6, "Qovluq digər şəkil"),
    USER_PICKED(0, "İstifadəçi seçimi"),
}

data class CoverArtCandidate(
    val id: String,
    val sourceType: CoverArtSourceType,
    val label: String,
    val uriString: String? = null,
    val embeddedEntry: TagArtworkEntry? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val sizeBytes: Int? = null,
)

enum class CoverImageFormat(val mimeType: String, val extension: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val isFullImage: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f
}

data class CoverArtExportOptions(
    val format: CoverImageFormat = CoverImageFormat.JPEG,
    val maxDimensionPx: Int? = 1200,
    val jpegQuality: Int = 92,
    val cropRect: NormalizedCropRect = NormalizedCropRect(),
    val keepOriginalBackup: Boolean = true,
)

data class TechnicalAudioInfo(
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val container: String,
    val codec: String,
    val bitrate: String,
    val sampleRate: String,
    val bitDepth: String,
    val channels: String,
    val duration: String,
    val fileSize: String,
    val lastModified: String,
    val fileLocation: String,
    val contentUri: String,
    val tagVersion: String,
    val metadataStatus: String,
    val artworkStatus: String,
    val supportProfile: FormatSupportProfile,
)

enum class FileConflictStrategy {
    OVERWRITE,
    AUTO_RENAME,
    SKIP,
}

data class SafDocumentCapability(
    val documentUri: String,
    val displayName: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val supportsWrite: Boolean,
    val supportsDelete: Boolean,
    val supportsRename: Boolean,
    val supportsMove: Boolean,
    val supportsCreateChild: Boolean,
)

data class SafDirectoryListing(
    val treeUri: String,
    val directoryUri: String,
    val directoryName: String,
    val capabilities: SafDocumentCapability?,
    val entries: List<SafDocumentCapability>,
    val errorMessage: String? = null,
)

enum class FileOperationStatus {
    SUCCESS,
    FAILED,
    SKIPPED,
    CONFLICT_DETECTED,
    REQUIRES_PLATFORM_CONFIRMATION,
}

data class FileOperationOutcome(
    val status: FileOperationStatus,
    val message: String,
    val affectedUri: String? = null,
    val newUri: String? = null,
    val newDisplayName: String? = null,
    val conflictTargetName: String? = null,
    val verifiedBytes: Long? = null,
)

data class TagAuditRecord(
    val id: Long,
    val batchGroupId: String?,
    val trackUri: String,
    val displayName: String,
    val actionType: String,
    val status: String,
    val summaryText: String,
    val errorMessage: String?,
    val backupFilePath: String?,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val isUndone: Boolean,
    val createdAtMillis: Long,
)
