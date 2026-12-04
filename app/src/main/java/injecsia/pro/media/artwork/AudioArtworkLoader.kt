package injecsia.pro.media.artwork

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import injecsia.pro.core.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class AudioArtworkRequest(
    val contentUri: String,
    val albumId: Long?,
    val revision: Long = AudioArtworkLoader.getRevision(contentUri),
)

class AudioArtworkFetcher(
    private val context: Context,
    private val data: AudioArtworkRequest,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val targetSizePx = 512
        val bitmap = decodeAudioArtworkBitmap(context, data.contentUri, data.albumId, targetSizePx)
            ?: return@withContext null

        DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<AudioArtworkRequest> {
        override fun create(
            data: AudioArtworkRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher {
            return AudioArtworkFetcher(context.applicationContext, data, options)
        }
    }
}

object AudioArtworkLoader {
    @Volatile
    private var cachedLoader: ImageLoader? = null

    private val trackRevisions = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun getRevision(contentUri: String): Long = trackRevisions[contentUri] ?: 0L

    fun invalidateTrack(contentUri: String) {
        trackRevisions[contentUri] = (trackRevisions[contentUri] ?: 0L) + 1L
        cachedLoader?.memoryCache?.clear()
    }

    fun getImageLoader(context: Context): ImageLoader {
        return cachedLoader ?: synchronized(this) {
            cachedLoader ?: ImageLoader.Builder(context.applicationContext)
                .components {
                    add(AudioArtworkFetcher.Factory(context.applicationContext))
                }
                .crossfade(true)
                .build()
                .also { cachedLoader = it }
        }
    }

    suspend fun extractNotificationArtworkBytes(
        context: Context,
        track: AudioTrack,
    ): ByteArray? = withContext(Dispatchers.IO) {
        val bitmap = decodeAudioArtworkBitmap(
            context = context,
            contentUriString = track.contentUri,
            albumId = track.albumId,
            maxDimensionPx = 384,
        ) ?: return@withContext null

        try {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val bytes = stream.toByteArray()
            if (bytes.size <= 220_000) bytes else null
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}

internal fun decodeAudioArtworkBitmap(
    context: Context,
    contentUriString: String,
    albumId: Long?,
    maxDimensionPx: Int,
): Bitmap? {
    val uri = Uri.parse(contentUriString)

    // 1. Prefer embedded cover art inside the audio file itself
    val embeddedBytes = extractEmbeddedArtBytes(context, uri)
    if (embeddedBytes != null) {
        val decoded = decodeSampledBitmapFromBytes(embeddedBytes, maxDimensionPx)
        if (decoded != null) return decoded
    }

    // 2. Fallback to MediaStore thumbnail / album art
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val thumb = runCatching {
            context.contentResolver.loadThumbnail(uri, Size(maxDimensionPx, maxDimensionPx), null)
        }.getOrNull()
        if (thumb != null) return thumb
    }

    if (albumId != null && albumId > 0L) {
        val albumArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId,
        )
        runCatching {
            context.contentResolver.openInputStream(albumArtUri)?.use { input ->
                val bytes = input.readBytes()
                decodeSampledBitmapFromBytes(bytes, maxDimensionPx)
            }
        }.getOrNull()?.let { return it }
    }

    return null
}

private fun extractEmbeddedArtBytes(context: Context, uri: Uri): ByteArray? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.embeddedPicture
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun decodeSampledBitmapFromBytes(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val srcWidth = bounds.outWidth
    val srcHeight = bounds.outHeight
    if (srcWidth <= 0 || srcHeight <= 0) return null

    var sampleSize = 1
    while (srcWidth / sampleSize > maxDimensionPx * 2 || srcHeight / sampleSize > maxDimensionPx * 2) {
        sampleSize *= 2
    }

    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}
