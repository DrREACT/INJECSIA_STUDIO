package injecsia.pro.media.service

import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.MediaItemCategory

object MediaItemMapper {

    private const val EXTRA_TRACK_ID = "injecsia_track_id"
    private const val EXTRA_CONTENT_URI = "injecsia_content_uri"
    private const val EXTRA_DURATION_MS = "injecsia_duration_ms"
    private const val EXTRA_FILE_SIZE = "injecsia_file_size"
    private const val EXTRA_MIME_TYPE = "injecsia_mime_type"
    private const val EXTRA_DISPLAY_NAME = "injecsia_display_name"
    private const val EXTRA_DATE_ADDED = "injecsia_date_added"
    private const val EXTRA_FOLDER_NAME = "injecsia_folder_name"
    private const val EXTRA_FOLDER_KEY = "injecsia_folder_key"
    private const val EXTRA_ALBUM_ID = "injecsia_album_id"
    private const val EXTRA_SOURCE_TYPE = "injecsia_source_type"
    private const val EXTRA_SOURCE_ROOT_URI = "injecsia_source_root_uri"
    private const val EXTRA_COMPOSER = "injecsia_composer"
    private const val EXTRA_YEAR = "injecsia_year"
    private const val EXTRA_CLIP_START_MS = "injecsia_clip_start_ms"
    private const val EXTRA_CLIP_END_MS = "injecsia_clip_end_ms"
    private const val EXTRA_MEDIA_CATEGORY = "injecsia_media_category"
    private const val EXTRA_CHAPTER_INDEX = "injecsia_chapter_index"
    private const val EXTRA_SOURCE_ENTITY_ID = "injecsia_source_entity_id"

    fun toMediaItem(
        track: AudioTrack,
        artworkBytes: ByteArray? = null,
    ): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_TRACK_ID, track.id)
            putString(EXTRA_CONTENT_URI, track.contentUri)
            putLong(EXTRA_DURATION_MS, track.durationMillis)
            putLong(EXTRA_FILE_SIZE, track.fileSizeBytes)
            putString(EXTRA_MIME_TYPE, track.mimeType)
            putString(EXTRA_DISPLAY_NAME, track.displayName)
            putLong(EXTRA_DATE_ADDED, track.dateAddedSeconds)
            putString(EXTRA_FOLDER_NAME, track.folderName)
            putString(EXTRA_FOLDER_KEY, track.folderKey)
            putLong(EXTRA_ALBUM_ID, track.albumId ?: -1L)
            putString(EXTRA_SOURCE_TYPE, track.sourceType.name)
            putString(EXTRA_SOURCE_ROOT_URI, track.sourceRootUri ?: "")
            putString(EXTRA_COMPOSER, track.composer)
            putInt(EXTRA_YEAR, track.year)
            putLong(EXTRA_CLIP_START_MS, track.clipStartMs ?: -1L)
            putLong(EXTRA_CLIP_END_MS, track.clipEndMs ?: -1L)
            putString(EXTRA_MEDIA_CATEGORY, track.mediaCategory.name)
            putInt(EXTRA_CHAPTER_INDEX, track.chapterIndex ?: -1)
            putLong(EXTRA_SOURCE_ENTITY_ID, track.sourceEntityId ?: -1L)
        }

        val albumArtUri = track.albumId?.takeIf { it > 0L }?.let { id ->
            ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                id,
            )
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setAlbumArtist(track.albumArtist)
            .setGenre(track.genre)
            .setTrackNumber(track.trackNumber.takeIf { it > 0 })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(extras)

        if (artworkBytes != null) {
            metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        } else if (albumArtUri != null) {
            metadataBuilder.setArtworkUri(albumArtUri)
        }

        val builder = MediaItem.Builder()
            .setMediaId(track.id.ifBlank { track.contentUri })
            .setUri(Uri.parse(track.contentUri))
            .setMimeType(track.mimeType.takeIf { it.isNotBlank() && it != "audio/*" })
            .setMediaMetadata(metadataBuilder.build())

        val clipStart = track.clipStartMs
        val clipEnd = track.clipEndMs
        if (clipStart != null && clipStart >= 0L && (clipEnd == null || clipEnd > clipStart)) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clipStart)
            if (clipEnd != null && clipEnd > clipStart) {
                clipBuilder.setEndPositionMs(clipEnd)
            }
            builder.setClippingConfiguration(clipBuilder.build())
        }

        if (track.mediaCategory == MediaItemCategory.RADIO) {
            builder.setLiveConfiguration(
                MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(2_000L)
                    .build(),
            )
        }

        return builder.build()
    }

    fun fromMediaItem(mediaItem: MediaItem): AudioTrack {
        val meta = mediaItem.mediaMetadata
        val extras = meta.extras
        val contentUri = extras?.getString(EXTRA_CONTENT_URI)
            ?: mediaItem.localConfiguration?.uri?.toString()
            ?: mediaItem.mediaId

        val albumIdRaw = extras?.getLong(EXTRA_ALBUM_ID, -1L) ?: -1L
        val sourceRoot = extras?.getString(EXTRA_SOURCE_ROOT_URI)?.takeIf { it.isNotBlank() }
        val sourceType = runCatching {
            AudioSourceType.valueOf(
                extras?.getString(EXTRA_SOURCE_TYPE) ?: AudioSourceType.MEDIA_STORE.name,
            )
        }.getOrDefault(AudioSourceType.MEDIA_STORE)

        val clipStartRaw = extras?.getLong(EXTRA_CLIP_START_MS, -1L) ?: -1L
        val clipEndRaw = extras?.getLong(EXTRA_CLIP_END_MS, -1L) ?: -1L
        val chapterRaw = extras?.getInt(EXTRA_CHAPTER_INDEX, -1) ?: -1
        val entityIdRaw = extras?.getLong(EXTRA_SOURCE_ENTITY_ID, -1L) ?: -1L
        val mediaCategory = runCatching {
            MediaItemCategory.valueOf(
                extras?.getString(EXTRA_MEDIA_CATEGORY) ?: MediaItemCategory.MUSIC.name,
            )
        }.getOrDefault(MediaItemCategory.MUSIC)

        return AudioTrack(
            id = extras?.getString(EXTRA_TRACK_ID) ?: contentUri,
            contentUri = contentUri,
            title = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: "Naməlum trek",
            artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Naməlum ifaçı",
            album = meta.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: "Naməlum albom",
            albumArtist = meta.albumArtist?.toString()?.takeIf { it.isNotBlank() }
                ?: meta.artist?.toString().orEmpty(),
            genre = meta.genre?.toString()?.takeIf { it.isNotBlank() } ?: "Naməlum janr",
            durationMillis = extras?.getLong(EXTRA_DURATION_MS, 0L) ?: 0L,
            fileSizeBytes = extras?.getLong(EXTRA_FILE_SIZE, 0L) ?: 0L,
            mimeType = extras?.getString(EXTRA_MIME_TYPE) ?: "audio/*",
            displayName = extras?.getString(EXTRA_DISPLAY_NAME) ?: meta.title?.toString().orEmpty(),
            dateAddedSeconds = extras?.getLong(EXTRA_DATE_ADDED, 0L) ?: 0L,
            trackNumber = meta.trackNumber ?: 0,
            folderName = extras?.getString(EXTRA_FOLDER_NAME) ?: "Musiqi",
            folderKey = extras?.getString(EXTRA_FOLDER_KEY) ?: "default",
            albumId = albumIdRaw.takeIf { it > 0L },
            sourceType = sourceType,
            sourceRootUri = sourceRoot,
            composer = extras?.getString(EXTRA_COMPOSER).orEmpty(),
            year = extras?.getInt(EXTRA_YEAR, 0) ?: 0,
            clipStartMs = clipStartRaw.takeIf { it >= 0L },
            clipEndMs = clipEndRaw.takeIf { it > 0L },
            mediaCategory = mediaCategory,
            chapterIndex = chapterRaw.takeIf { it >= 0 },
            sourceEntityId = entityIdRaw.takeIf { it > 0L },
        )
    }
}
