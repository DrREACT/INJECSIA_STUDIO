package injecsia.pro.data.audio

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class MediaStoreAudioDataSource(context: Context) {

    private val appContext = context.applicationContext

    fun hasAudioPermission(): Boolean {
        val permission = requiredAudioPermission()
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanAudioTracks(
        onProgress: (scanned: Int) -> Unit = {},
    ): List<AudioTrack> {
        if (!hasAudioPermission()) return emptyList()

        val resolver = appContext.contentResolver
        val genreByAudioId = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            loadLegacyGenresMap()
        } else {
            emptyMap()
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.COMPOSER)
            add(MediaStore.Audio.Media.YEAR)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_ID)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val tracks = mutableListOf<AudioTrack>()
        var scannedCount = 0

        runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val composerCol = cursor.getColumnIndex(MediaStore.Audio.Media.COMPOSER)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val bucketIdCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_ID)
                } else {
                    -1
                }
                val bucketNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else {
                    -1
                }
                val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else {
                    -1
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    scannedCount++
                    if (scannedCount % 25 == 0) {
                        onProgress(scannedCount)
                    }

                    val audioId = cursor.getLong(idCol)
                    val fileSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    if (fileSize <= 0L) continue

                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (mimeType.isNotBlank() && !mimeType.startsWith("audio/") && mimeType != "application/ogg") {
                        continue
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        audioId,
                    ).toString()

                    val displayName = if (displayNameCol >= 0) {
                        cursor.getString(displayNameCol).orEmpty()
                    } else {
                        ""
                    }
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty() else ""
                    val title = rawTitle.takeIf { it.isNotBlank() }
                        ?: stripExtension(displayName).ifBlank { "Naməlum trek" }

                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty() else ""
                    val artist = normalizeTag(rawArtist, UNKNOWN_ARTIST)

                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty() else ""
                    val album = normalizeTag(rawAlbum, UNKNOWN_ALBUM)

                    val rawAlbumArtist = if (albumArtistCol >= 0) {
                        cursor.getString(albumArtistCol).orEmpty()
                    } else {
                        ""
                    }
                    val albumArtist = rawAlbumArtist.takeIf {
                        it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
                    } ?: artist

                    val rawGenre = if (genreCol >= 0) {
                        cursor.getString(genreCol).orEmpty()
                    } else {
                        genreByAudioId[audioId].orEmpty()
                    }
                    val genre = normalizeTag(rawGenre, UNKNOWN_GENRE)

                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val dateAdded = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                    val trackNum = if (trackCol >= 0) (cursor.getInt(trackCol) % 1000) else 0
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol).takeIf { it > 0L } else null

                    val folderName = if (bucketNameCol >= 0) {
                        cursor.getString(bucketNameCol).orEmpty().ifBlank { DEFAULT_FOLDER }
                    } else {
                        DEFAULT_FOLDER
                    }
                    val bucketId = if (bucketIdCol >= 0) {
                        cursor.getString(bucketIdCol).orEmpty().ifBlank { folderName }
                    } else {
                        folderName
                    }

                    val composer = if (composerCol >= 0) {
                        cursor.getString(composerCol).orEmpty().trim()
                    } else {
                        ""
                    }
                    val year = if (yearCol >= 0) {
                        cursor.getInt(yearCol).takeIf { it in 1800..2200 } ?: 0
                    } else {
                        0
                    }

                    tracks.add(
                        AudioTrack(
                            id = "ms_$audioId",
                            contentUri = contentUri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumArtist = albumArtist,
                            genre = genre,
                            durationMillis = durationMs,
                            fileSizeBytes = fileSize,
                            mimeType = mimeType.ifBlank { "audio/*" },
                            displayName = displayName.ifBlank { title },
                            dateAddedSeconds = dateAdded,
                            trackNumber = trackNum,
                            folderName = folderName,
                            folderKey = "ms_folder_$bucketId",
                            albumId = albumId,
                            sourceType = AudioSourceType.MEDIA_STORE,
                            sourceRootUri = null,
                            composer = composer,
                            year = year,
                        ),
                    )
                }
            }
        }.onFailure { error ->
            Log.e(TAG, "MediaStore scan failed", error)
        }

        onProgress(scannedCount)
        return tracks
    }

    @Suppress("DEPRECATION")
    private fun loadLegacyGenresMap(): Map<Long, String> {
        val result = mutableMapOf<Long, String>()
        val resolver = appContext.contentResolver
        runCatching {
            resolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null,
            )?.use { genreCursor ->
                val gIdCol = genreCursor.getColumnIndex(MediaStore.Audio.Genres._ID)
                val gNameCol = genreCursor.getColumnIndex(MediaStore.Audio.Genres.NAME)
                if (gIdCol < 0 || gNameCol < 0) return@use
                while (genreCursor.moveToNext()) {
                    val genreId = genreCursor.getLong(gIdCol)
                    val genreName = genreCursor.getString(gNameCol).orEmpty()
                    if (genreName.isBlank()) continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    resolver.query(
                        membersUri,
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                        null,
                        null,
                        null,
                    )?.use { memberCursor ->
                        val aIdCol = memberCursor.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        if (aIdCol >= 0) {
                            while (memberCursor.moveToNext()) {
                                result[memberCursor.getLong(aIdCol)] = genreName
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    companion object {
        private const val TAG = "MediaStoreAudioDS"
        const val UNKNOWN_ARTIST = "Naməlum ifaçı"
        const val UNKNOWN_ALBUM = "Naməlum albom"
        const val UNKNOWN_GENRE = "Naməlum janr"
        const val DEFAULT_FOLDER = "Musiqi"

        fun requiredAudioPermission(): String {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
        }

        internal fun stripExtension(name: String): String {
            val dot = name.lastIndexOf('.')
            return if (dot > 0) name.substring(0, dot) else name
        }

        internal fun normalizeTag(value: String, fallback: String): String {
            return if (value.isBlank() || value.equals("<unknown>", ignoreCase = true)) {
                fallback
            } else {
                value.trim()
            }
        }
    }
}
