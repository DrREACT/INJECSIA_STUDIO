package injecsia.pro.core.model

import kotlin.math.asinh
import kotlin.math.ln
import kotlin.math.sinh

enum class GraphicBandCount(val count: Int, val label: String) {
    BAND_10(10, "10 Band"),
    BAND_15(15, "15 Band"),
    BAND_20(20, "20 Band"),
    BAND_31(31, "31 Band"),
}

enum class PeqFilterType(val labelAz: String, val shortLabel: String) {
    PEAKING("Peaking / Bell", "Bell"),
    LOW_SHELF("Low Shelf", "L-Shelf"),
    HIGH_SHELF("High Shelf", "H-Shelf"),
    LOW_PASS("Low Pass", "LPF"),
    HIGH_PASS("High Pass", "HPF"),
    BAND_PASS("Band Pass", "BPF"),
    NOTCH("Notch", "Notch"),
    ALL_PASS("All-Pass", "AllPass"),
}

enum class PeqChannelTarget(val labelAz: String) {
    ALL("Hamısı (L+R)"),
    LEFT("Yalnız Sol (L)"),
    RIGHT("Yalnız Sağ (R)"),
}

enum class FilterSlope(val dbPerOctave: Int, val biquadStages: Int, val label: String) {
    DB_12(12, 1, "12 dB/oct"),
    DB_24(24, 2, "24 dB/oct"),
}

enum class AudioOutputRouteType(val labelAz: String, val descriptionAz: String) {
    BUILT_IN_SPEAKER("Daxili Dinamik", "Telefonun daxili dinamiki üçün profil"),
    WIRED_HEADPHONES("Simli Qulaqlıq", "3.5mm / USB-C simli qulaqlıq çıxışı"),
    USB_DAC("USB DAC", "Xarici USB audio çevirici (DAC)"),
    BLUETOOTH_HEADPHONES("Bluetooth Qulaqlıq", "A2DP / simsiz qulaqlıq çıxışı"),
    BLUETOOTH_SPEAKER("Bluetooth Dinamik", "Simsiz dinamik / soundbar çıxışı"),
    OTHER_OUTPUT("Digər Çıxış", "HDMI, line-out və ya naməlum marşrut"),
}

enum class BitPerfectCompatibilityStatus(val labelAz: String) {
    DSP_ACTIVE_MODIFIED("DSP Aktiv — Bit-Perfect Deaktiv (Siqnal emal olunur)"),
    UNKNOWN_NOT_VERIFIED("Unknown / Not Verified (Bit-Perfect təsdiqlənməyib)"),
}

data class GraphicEqBand(
    val index: Int,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val enabled: Boolean = true,
)

data class ParametricEqBand(
    val id: Long,
    val frequencyHz: Float = 1000f,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.414f,
    val filterType: PeqFilterType = PeqFilterType.PEAKING,
    val enabled: Boolean = true,
    val channelTarget: PeqChannelTarget = PeqChannelTarget.ALL,
) {
    val bandwidthOctaves: Float
        get() {
            val safeQ = qFactor.coerceIn(0.1f, 24f).toDouble()
            return (2.0 * asinh(1.0 / (2.0 * safeQ)) / ln(2.0)).toFloat()
        }

    companion object {
        fun qFromBandwidthOctaves(bwOctaves: Float): Float {
            val bw = bwOctaves.coerceIn(0.05f, 8.0f).toDouble()
            val arg = ln(2.0) * 0.5 * bw
            val q = 1.0 / (2.0 * sinh(arg))
            return q.toFloat().coerceIn(0.1f, 24f)
        }
    }
}

data class PreampGainState(
    val preampDb: Float = 0f,
    val eqPreampDb: Float = 0f,
    val inputGainDb: Float = 0f,
    val outputGainDb: Float = 0f,
    val autoGainCompensation: Boolean = true,
    val loudnessMatchOnBypass: Boolean = true,
)

data class TonalControlState(
    val enabled: Boolean = false,
    val bassBoostDb: Float = 0f,
    val trebleBoostDb: Float = 0f,
    val subBassDb: Float = 0f,
    val midBassDb: Float = 0f,
    val midrangeDb: Float = 0f,
    val presenceDb: Float = 0f,
    val brillianceDb: Float = 0f,
    val lowShelfDb: Float = 0f,
    val highShelfDb: Float = 0f,
    val loudnessCompensationEnabled: Boolean = false,
    val loudnessIntensityPercent: Float = 50f,
)

data class ChannelControlState(
    val enabled: Boolean = false,
    val balance: Float = 0f, // -1.0 (Left) .. +1.0 (Right)
    val stereoToMono: Boolean = false,
    val monoToStereo: Boolean = false,
    val leftGainDb: Float = 0f,
    val rightGainDb: Float = 0f,
    val swapChannels: Boolean = false,
    val invertLeftPhase: Boolean = false,
    val invertRightPhase: Boolean = false,
    val stereoWidth: Float = 1.0f, // 0.0 (mono) .. 2.0 (wide)
)

data class CompressorState(
    val enabled: Boolean = false,
    val thresholdDb: Float = -18f,
    val ratio: Float = 3.0f,
    val attackMs: Float = 12f,
    val releaseMs: Float = 120f,
    val kneeDb: Float = 6f,
    val makeupGainDb: Float = 0f,
)

data class LimiterState(
    val enabled: Boolean = true,
    val thresholdDb: Float = -1.5f,
    val ceilingDb: Float = -0.3f,
    val releaseMs: Float = 60f,
    val clippingProtectionEnabled: Boolean = true,
)

data class SoftClipperState(
    val enabled: Boolean = false,
    val driveDb: Float = 2f,
    val thresholdDb: Float = -1.5f,
)

data class FilterStageConfig(
    val enabled: Boolean = false,
    val frequencyHz: Float = 30f,
    val slope: FilterSlope = FilterSlope.DB_12,
)

data class DedicatedFiltersState(
    val subsonic: FilterStageConfig = FilterStageConfig(enabled = false, frequencyHz = 28f, slope = FilterSlope.DB_24),
    val highPass: FilterStageConfig = FilterStageConfig(enabled = false, frequencyHz = 60f, slope = FilterSlope.DB_12),
    val lowPass: FilterStageConfig = FilterStageConfig(enabled = false, frequencyHz = 16000f, slope = FilterSlope.DB_12),
    val ultrasonic: FilterStageConfig = FilterStageConfig(enabled = false, frequencyHz = 20500f, slope = FilterSlope.DB_24),
)

/**
 * Extensible structural spec reserved for future Multiband Dynamics phase.
 * Not exposed as a fake active engine in Phase 4.0.
 */
data class MultibandExpansionSpec(
    val plannedBandCount: Int = 3,
    val crossoverFrequenciesHz: List<Float> = listOf(200f, 3200f),
    val phaseStatusNote: String = "Gələcək mərhələ üçün struktur saxlanılıb (hazırda Single-Band aktivdir).",
)

data class DspConfiguration(
    val dspEnabled: Boolean = true,
    val bypassActive: Boolean = false,
    val graphicEqEnabled: Boolean = true,
    val graphicBandCount: GraphicBandCount = GraphicBandCount.BAND_10,
    val graphicBands: List<GraphicEqBand> = defaultGraphicBands(GraphicBandCount.BAND_10),
    val parametricEqEnabled: Boolean = false,
    val parametricBands: List<ParametricEqBand> = emptyList(),
    val preamp: PreampGainState = PreampGainState(),
    val tonal: TonalControlState = TonalControlState(),
    val channel: ChannelControlState = ChannelControlState(),
    val compressor: CompressorState = CompressorState(),
    val limiter: LimiterState = LimiterState(),
    val softClipper: SoftClipperState = SoftClipperState(),
    val filters: DedicatedFiltersState = DedicatedFiltersState(),
    val activePresetId: Long? = null,
    val activePresetName: String = "Flat",
    val activeProfileRoute: AudioOutputRouteType = AudioOutputRouteType.BUILT_IN_SPEAKER,
    val autoProfileSwitchEnabled: Boolean = true,
) {
    companion object {
        const val USER_MAX_PEQ_BANDS = 10
        const val INTERNAL_MAX_PEQ_BANDS = 64

        val STANDARD_10_BAND_FREQUENCIES = listOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f,
        )

        val STANDARD_15_BAND_FREQUENCIES = listOf(
            25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f,
            2500f, 4000f, 6300f, 10000f, 16000f,
        )

        val STANDARD_20_BAND_FREQUENCIES = listOf(
            25f, 35f, 50f, 70f, 100f, 140f, 200f, 280f, 400f, 560f,
            800f, 1120f, 1600f, 2240f, 3150f, 4500f, 6300f, 9000f, 12500f, 18000f,
        )

        val STANDARD_31_BAND_FREQUENCIES = listOf(
            20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
            200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
            2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f,
        )

        fun frequenciesFor(bandCount: GraphicBandCount): List<Float> = when (bandCount) {
            GraphicBandCount.BAND_10 -> STANDARD_10_BAND_FREQUENCIES
            GraphicBandCount.BAND_15 -> STANDARD_15_BAND_FREQUENCIES
            GraphicBandCount.BAND_20 -> STANDARD_20_BAND_FREQUENCIES
            GraphicBandCount.BAND_31 -> STANDARD_31_BAND_FREQUENCIES
        }

        fun defaultGraphicBands(
            bandCount: GraphicBandCount,
            gains: List<Float> = emptyList(),
        ): List<GraphicEqBand> {
            val freqs = frequenciesFor(bandCount)
            return freqs.mapIndexed { idx, freq ->
                GraphicEqBand(
                    index = idx,
                    frequencyHz = freq,
                    gainDb = gains.getOrElse(idx) { 0f }.coerceIn(-12f, 12f),
                    enabled = true,
                )
            }
        }
    }
}

data class DspPreset(
    val id: Long,
    val name: String,
    val isBuiltIn: Boolean,
    val graphicBandCount: GraphicBandCount,
    val graphicBands: List<GraphicEqBand>,
    val parametricBands: List<ParametricEqBand>,
    val preamp: PreampGainState,
    val tonal: TonalControlState,
    val channel: ChannelControlState,
    val compressor: CompressorState,
    val limiter: LimiterState,
    val softClipper: SoftClipperState,
    val filters: DedicatedFiltersState,
    val updatedAtMillis: Long,
)

data class DspProfile(
    val routeType: AudioOutputRouteType,
    val name: String,
    val autoSwitchEnabled: Boolean,
    val linkedPresetId: Long?,
    val linkedPresetName: String,
    val futureAutoScopeNote: String = "Track/Album/Artist üzrə avtomatik EQ genişlənməsi üçün struktur hazırdır.",
)

data class DspTelemetrySnapshot(
    val activeSampleRateHz: Int = 44100,
    val activeChannelCount: Int = 2,
    val activePcmEncodingLabel: String = "PCM 16-bit (gözlənilir)",
    val isPcmPathActive: Boolean = false,
    val isOffloadDisabledForDsp: Boolean = false,
    val isDspActuallyProcessing: Boolean = false,
    val isBypassed: Boolean = false,
    val bitPerfectStatus: BitPerfectCompatibilityStatus = BitPerfectCompatibilityStatus.UNKNOWN_NOT_VERIFIED,
    val peakInputDb: Float = -96f,
    val peakOutputDb: Float = -96f,
    val compressorGainReductionDb: Float = 0f,
    val autoGainCompensationDb: Float = 0f,
    val estimatedPositiveGainDb: Float = 0f,
    val clippingWarning: Boolean = false,
    val clippedSamplesCount: Long = 0L,
    val lastProcessMicros: Long = 0L,
    val totalProcessedFrames: Long = 0L,
    val graphicActiveBands: Int = 0,
    val peqActiveBands: Int = 0,
    val skippedAboveNyquistCount: Int = 0,
    val detectedRouteType: AudioOutputRouteType = AudioOutputRouteType.BUILT_IN_SPEAKER,
    val detectedRouteDescription: String = "Sistem cihazı gözlənilir",
)

enum class DspSettingsTab(val order: Int, val titleAz: String) {
    EQUALIZER(1, "Equalizer"),
    PARAMETRIC_EQ(2, "Parametric EQ"),
    PREAMP_GAIN(3, "Preamp & Gain"),
    BASS_TREBLE(4, "Bass & Treble"),
    CHANNEL_CONTROL(5, "Channel Control"),
    DYNAMICS(6, "Dynamics"),
    FILTERS(7, "Filters"),
    DSP_PROFILES(8, "DSP Profiles"),
    PRESETS(9, "Presets"),
}
