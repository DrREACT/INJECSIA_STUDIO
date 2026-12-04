package injecsia.pro.data.audio

import android.content.Context
import android.net.Uri
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.ScanRoot
import injecsia.pro.core.model.ScanStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioScanOutcome(
    val tracks: List<AudioTrack>,
    val roots: List<ScanRoot>,
    val status: ScanStatus,
)

class AudioScanner(
    context: Context,
    private val mediaStoreDataSource: MediaStoreAudioDataSource = MediaStoreAudioDataSource(context),
    private val safDataSource: SafAudioDataSource = SafAudioDataSource(context),
) {
    private val appContext = context.applicationContext

    suspend fun scanAll(
        savedSafTreeUris: Set<String>,
        onProgress: (ScanStatus) -> Unit,
    ): AudioScanOutcome = withContext(Dispatchers.IO) {
        onProgress(ScanStatus(isScanning = true))

        val mediaStoreTracks = mediaStoreDataSource.scanAudioTracks { msScanned ->
            onProgress(
                ScanStatus(
                    isScanning = true,
                    scannedCount = msScanned,
                ),
            )
        }

        val safResult = safDataSource.scanSafRoots(savedSafTreeUris) { safScanned ->
            onProgress(
                ScanStatus(
                    isScanning = true,
                    scannedCount = mediaStoreTracks.size + safScanned,
                    foundCount = mediaStoreTracks.size,
                ),
            )
        }

        val deduplicated = deduplicateTracks(mediaStoreTracks + safResult.tracks)
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

        val roots = safDataSource.resolveScanRoots(savedSafTreeUris)

        val finalStatus = ScanStatus(
            isScanning = false,
            scannedCount = mediaStoreTracks.size + safResult.scannedFiles,
            foundCount = deduplicated.size,
            errorCount = safResult.errorCount,
            lastError = null,
            revokedRoots = safResult.revokedRoots,
        )
        onProgress(finalStatus)

        AudioScanOutcome(
            tracks = deduplicated,
            roots = roots,
            status = finalStatus,
        )
    }

    suspend fun isUriAccessible(uriString: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    companion object {
        internal fun deduplicateTracks(tracks: List<AudioTrack>): List<AudioTrack> {
            val seenUris = HashSet<String>(tracks.size)
            val seenSignatures = HashSet<String>(tracks.size)
            val result = ArrayList<AudioTrack>(tracks.size)

            for (track in tracks) {
                if (!seenUris.add(track.contentUri)) continue
                if (!seenSignatures.add(track.dedupSignature)) continue
                result.add(track)
            }
            return result
        }
    }
}
