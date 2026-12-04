package injecsia.pro.core.model

enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    READY,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR,
}

enum class RepeatModeState {
    OFF,
    ALL,
    ONE,
}

data class PlaybackState(
    val currentTrack: AudioTrack? = null,
    val currentIndex: Int = -1,
    val positionMillis: Long = 0L,
    val durationMillis: Long = 0L,
    val bufferedPositionMillis: Long = 0L,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val shuffleEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val errorMessage: String? = null,
    val isServiceConnected: Boolean = false,
) {
    val isPlaying: Boolean get() = status == PlaybackStatus.PLAYING
    val hasActiveTrack: Boolean get() = currentTrack != null
}

data class PlaybackQueue(
    val items: List<AudioTrack> = emptyList(),
    val currentIndex: Int = -1,
) {
    val currentTrack: AudioTrack?
        get() = items.getOrNull(currentIndex)

    val previousTracks: List<AudioTrack>
        get() = if (currentIndex > 0) items.subList(0, currentIndex) else emptyList()

    val upcomingTracks: List<AudioTrack>
        get() = if (currentIndex in 0 until items.lastIndex) {
            items.subList(currentIndex + 1, items.size)
        } else {
            emptyList()
        }
}

data class ScanRoot(
    val treeUri: String,
    val displayName: String,
    val hasValidPermission: Boolean,
)

data class ScanStatus(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val foundCount: Int = 0,
    val errorCount: Int = 0,
    val lastError: String? = null,
    val revokedRoots: List<String> = emptyList(),
)
