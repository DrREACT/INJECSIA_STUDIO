package injecsia.pro.core.model

enum class MediaItemCategory {
    MUSIC,
    CUE_TRACK,
    AUDIOBOOK,
    PODCAST,
    RADIO,
}

enum class LyricsFormatType(val extension: String, val labelAz: String) {
    LRC("lrc", "Sinxron LRC"),
    ENHANCED_LRC("lrc", "Söz-söz Enhanced LRC"),
    SRT("srt", "SubRip (.srt)"),
    VTT("vtt", "WebVTT (.vtt)"),
    TXT("txt", "Mətn (.txt)"),
}

data class LyricsWordToken(
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
)

data class LyricsLine(
    val index: Int,
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
    val words: List<LyricsWordToken> = emptyList(),
    val isTimed: Boolean = false,
)

data class LyricsDocument(
    val trackUri: String,
    val title: String = "",
    val artist: String = "",
    val sourceLabel: String = "",
    val format: LyricsFormatType = LyricsFormatType.TXT,
    val offsetMs: Long = 0L,
    val isSynchronized: Boolean = false,
    val hasWordTiming: Boolean = false,
    val lines: List<LyricsLine> = emptyList(),
    val rawContent: String = "",
) {
    fun findActiveLineIndex(positionMs: Long): Int {
        if (!isSynchronized || lines.isEmpty()) return -1
        val adjusted = (positionMs - offsetMs).coerceAtLeast(0L)
        var bestIdx = -1
        for (i in lines.indices) {
            val line = lines[i]
            if (!line.isTimed) continue
            if (line.startMs <= adjusted) {
                if (line.endMs == null || adjusted < line.endMs) {
                    bestIdx = i
                } else {
                    bestIdx = i
                }
            } else {
                break
            }
        }
        return bestIdx
    }

    fun findActiveWordIndex(line: LyricsLine, positionMs: Long): Int {
        if (!hasWordTiming || line.words.isEmpty()) return -1
        val adjusted = (positionMs - offsetMs).coerceAtLeast(0L)
        var best = -1
        for (i in line.words.indices) {
            val w = line.words[i]
            if (w.startMs <= adjusted) {
                best = i
            } else {
                break
            }
        }
        return best
    }
}

enum class LyricsFontFamilyChoice(val labelAz: String) {
    SANS("Sans-Serif"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

data class LyricsAppearanceConfig(
    val fontSizeSp: Float = 18f,
    val fontFamily: LyricsFontFamilyChoice = LyricsFontFamilyChoice.SANS,
    val textColorArgb: Long = 0xFFE2E8F0L,
    val activeColorArgb: Long = 0xFF38BDF8L,
    val backgroundColorArgb: Long = 0xFF0F172AL,
    val autoScroll: Boolean = true,
    val fullscreenMode: Boolean = false,
    val landscapeSplitMode: Boolean = false,
)

data class CueTrackEntry(
    val trackNumber: Int,
    val title: String,
    val performer: String,
    val album: String,
    val fileName: String,
    val trackType: String = "AUDIO",
    val index00Ms: Long? = null,
    val index01Ms: Long,
    val pregapMs: Long? = null,
    val postgapMs: Long? = null,
    val endMs: Long? = null,
) {
    val effectiveDurationMs: Long?
        get() = endMs?.let { (it - index01Ms).coerceAtLeast(0L) }
}

data class CueSheetDocument(
    val id: Long = 0L,
    val sourceUri: String,
    val displayName: String,
    val title: String,
    val performer: String,
    val genre: String = "",
    val date: String = "",
    val audioFileReference: String = "",
    val audioFileUri: String? = null,
    val audioDurationMs: Long = 0L,
    val tracks: List<CueTrackEntry> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

data class AudiobookItem(
    val id: Long = 0L,
    val title: String,
    val author: String,
    val narrator: String = "",
    val category: String = "Ümumi",
    val sourceUri: String,
    val folderKey: String = "audiobook",
    val coverUri: String? = null,
    val totalDurationMs: Long = 0L,
    val currentChapterIndex: Int = 0,
    val lastPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val lastPlayedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val remainingMillis: Long
        get() = (totalDurationMs - lastPositionMs).coerceAtLeast(0L)

    val effectiveRemainingAtSpeedMillis: Long
        get() = (remainingMillis / playbackSpeed.coerceIn(0.5f, 3.0f)).toLong()
}

data class AudiobookChapter(
    val id: Long = 0L,
    val audiobookId: Long,
    val chapterIndex: Int,
    val title: String,
    val sourceUri: String,
    val startMs: Long = 0L,
    val endMs: Long? = null,
    val durationMs: Long = 0L,
)

data class AudiobookBookmark(
    val id: Long = 0L,
    val audiobookId: Long,
    val chapterIndex: Int,
    val chapterTitle: String,
    val positionMs: Long,
    val name: String,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

object AudiobookSpeedPresets {
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.1f, 1.2f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)
}

enum class EpisodeDownloadStatus(val labelAz: String) {
    NOT_DOWNLOADED("Yüklənməyib"),
    DOWNLOADING("Yüklənir"),
    PAUSED("Dayandırılıb"),
    COMPLETED("Offline hazırdır"),
    FAILED("Yükləmə xətası"),
}

data class PodcastFeed(
    val id: Long = 0L,
    val rssUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val imageUrl: String? = null,
    val language: String = "",
    val lastRefreshedMillis: Long = System.currentTimeMillis(),
)

data class PodcastEpisode(
    val id: Long = 0L,
    val podcastId: Long,
    val guid: String,
    val title: String,
    val description: String,
    val audioUrl: String,
    val mimeType: String = "audio/mpeg",
    val imageUrl: String? = null,
    val pubDateText: String = "",
    val publishedAtMillis: Long = 0L,
    val durationMillis: Long = 0L,
    val localFilePath: String? = null,
    val downloadStatus: EpisodeDownloadStatus = EpisodeDownloadStatus.NOT_DOWNLOADED,
    val downloadProgress: Float = 0f,
    val lastPositionMs: Long = 0L,
    val isBookmarked: Boolean = false,
    val isPlayed: Boolean = false,
    val lastPlayedAtMillis: Long? = null,
)

enum class RadioStreamFormat(val labelAz: String) {
    AUTO("Avtomatik (HTTP / Icecast)"),
    MP3("MP3 Stream"),
    AAC("AAC / ADTS"),
    OGG("Ogg Vorbis / Opus"),
    FLAC("FLAC Stream"),
}

data class RadioStation(
    val id: Long = 0L,
    val name: String,
    val streamUrl: String,
    val category: String = "Ümumi",
    val country: String = "",
    val bitrateKbps: Int? = null,
    val codecHint: RadioStreamFormat = RadioStreamFormat.AUTO,
    val homepageUrl: String = "",
    val isFavorite: Boolean = false,
    val lastPlayedAtMillis: Long? = null,
    val playCount: Int = 0,
)

data class RadioLiveStatus(
    val activeStation: RadioStation? = null,
    val isStreaming: Boolean = false,
    val isBuffering: Boolean = false,
    val isReconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val isNetworkOnline: Boolean = true,
    val streamTitle: String? = null,
    val streamArtist: String? = null,
    val errorMessage: String? = null,
    val hasStreamMetadata: Boolean = false,
)

enum class VisualizerMode(
    val displayNameAz: String,
    val categoryAz: String,
) {
    SPECTRUM_ANALYZER("Spectrum Analyzer", "Spektral"),
    FREQUENCY_SPECTRUM("Frequency Spectrum", "Spektral"),
    FFT_ANALYZER("FFT Analyzer", "Spektral"),
    WAVEFORM("Waveform", "Zaman Domeni"),
    OSCILLOSCOPE("Oscilloscope", "Zaman Domeni"),
    STEREO_WAVEFORM("Stereo Waveform", "Zaman Domeni"),
    STEREO_SPECTRUM("Stereo Spectrum", "Spektral"),
    CIRCULAR_SPECTRUM("Circular Spectrum", "Dairəvi"),
    RADIAL_VISUALIZER("Radial Visualizer", "Dairəvi"),
    BARS_VISUALIZER("Bars Visualizer", "Spektral"),
    MIRROR_SPECTRUM("Mirror Spectrum", "Spektral"),
    FREQUENCY_CIRCLE("Frequency Circle", "Dairəvi"),
    VU_METER("VU Meter", "Ölçü"),
    PEAK_METER("Peak Meter", "Ölçü"),
    RMS_METER("RMS Meter", "Ölçü"),
    STEREO_VU("Stereo VU", "Ölçü"),
    ANALOG_VU("Analog VU", "Ölçü"),
    DIGITAL_VU("Digital VU", "Ölçü"),
    SOUND_WAVE("Sound Wave", "Zaman Domeni"),
    PARTICLE_VISUALIZER("Particle Visualizer", "Reaktiv"),
    AUDIO_REACTIVE_SHAPES("Audio-Reactive Shapes", "Reaktiv"),
    FULLSCREEN_VISUALIZER("Full-Screen Visualizer", "Reaktiv"),
}

enum class VisualizerThemePreset(
    val labelAz: String,
    val primaryColorArgb: Long,
    val secondaryColorArgb: Long,
    val accentColorArgb: Long,
    val backgroundArgb: Long,
) {
    NEON_BLUE("Neon Blue", 0xFF38BDF8L, 0xFF818CF8L, 0xFFE0F2FEL, 0xFF060B16L),
    RETRO_VU("Retro Analog VU", 0xFFF59E0BL, 0xFFEF4444L, 0xFFFEF3C7L, 0xFF1A140BL),
    STUDIO_GREEN("Studio Precision", 0xFF22C55EL, 0xFFEAB308L, 0xFFEF4444L, 0xFF07130BL),
    INFRARED("Infrared Plasma", 0xFFF43F5EL, 0xFFFB923CL, 0xFFFDE047L, 0xFF16070CL),
    MINIMAL_MONO("Minimal Monochrome", 0xFFE2E8F0L, 0xFF94A3B8L, 0xFFFFFFFFL, 0xFF0A0A0CL),
}

data class VisualizerSettings(
    val enabled: Boolean = false,
    val activeMode: VisualizerMode = VisualizerMode.SPECTRUM_ANALYZER,
    val barCount: Int = 48,
    val sensitivity: Float = 1.0f,
    val smoothingFactor: Float = 0.65f,
    val peakFalloffSpeed: Float = 0.04f,
    val targetFps: Int = 45,
    val minFreqHz: Int = 20,
    val maxFreqHz: Int = 20000,
    val showGridAndLabels: Boolean = true,
    val gradientEnabled: Boolean = true,
    val alpha: Float = 0.92f,
    val rotationSpeed: Float = 0.5f,
    val animSpeed: Float = 1.0f,
    val themePreset: VisualizerThemePreset = VisualizerThemePreset.NEON_BLUE,
    val customPrimaryArgb: Long = 0xFF38BDF8L,
    val customSecondaryArgb: Long = 0xFF818CF8L,
    val fullscreenMode: Boolean = false,
)

data class VisualizerAnalysisFrame(
    val spectrumBins: FloatArray = FloatArray(64),
    val peakBins: FloatArray = FloatArray(64),
    val fftMagnitudes: FloatArray = FloatArray(512),
    val waveformLeft: FloatArray = FloatArray(256),
    val waveformRight: FloatArray = FloatArray(256),
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val rmsLeft: Float = 0f,
    val rmsRight: Float = 0f,
    val bassEnergy: Float = 0f,
    val midEnergy: Float = 0f,
    val highEnergy: Float = 0f,
    val sampleRateHz: Int = 48000,
    val hasLiveSignal: Boolean = false,
    val timestampMs: Long = 0L,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VisualizerAnalysisFrame) return false
        return timestampMs == other.timestampMs &&
            peakLeft == other.peakLeft &&
            peakRight == other.peakRight &&
            hasLiveSignal == other.hasLiveSignal
    }

    override fun hashCode(): Int {
        var result = timestampMs.hashCode()
        result = 31 * result + peakLeft.hashCode()
        result = 31 * result + peakRight.hashCode()
        result = 31 * result + hasLiveSignal.hashCode()
        return result
    }
}

enum class SleepTimerMode(val labelAz: String) {
    DURATION_MINUTES("Müddət (dəqiqə)"),
    END_OF_TRACK("Cari mahnının sonu"),
    END_OF_CHAPTER("Cari fəslin sonu"),
}

data class SleepTimerState(
    val isActive: Boolean = false,
    val mode: SleepTimerMode = SleepTimerMode.DURATION_MINUTES,
    val configuredMinutes: Int = 15,
    val remainingMillis: Long = 0L,
    val totalMillis: Long = 0L,
    val fadeOutEnabled: Boolean = true,
    val fadeDurationSeconds: Int = 10,
    val isFadingOut: Boolean = false,
    val bitPerfectFadeWarning: Boolean = false,
)

data class ExtendedAudioMetadata(
    val albumArtist: String = "",
    val composer: String = "",
    val conductor: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: String = "",
    val discNumber: String = "",
    val lyrics: String = "",
    val comment: String = "",
    val copyright: String = "",
    val publisher: String = "",
    val isrc: String = "",
    val bpm: String = "",
    val replayGainTrackGain: String = "",
    val replayGainAlbumGain: String = "",
    val replayGainTrackPeak: String = "",
    val hasEmbeddedArtwork: Boolean = false,
)
