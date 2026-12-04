package injecsia.pro.dsp

import injecsia.pro.core.model.CompressorState
import injecsia.pro.core.model.LimiterState
import injecsia.pro.core.model.SoftClipperState
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.tanh

/**
 * Single-Band Dynamics Processor containing:
 * 1. Soft-knee Envelope Compressor (Threshold, Ratio, Attack, Release, Knee, Makeup Gain)
 * 2. Standalone Soft Clipper (tanh saturation curve with Drive & Threshold — distinct from Limiter)
 * 3. Peak Limiter (Threshold, Ceiling, Release, hard ceiling safety)
 *
 * Extensible architecture ready for future Multiband crossover stages.
 */
class DynamicsProcessor : DspProcessor {

    @Volatile
    private var compressor = CompressorState()

    @Volatile
    private var limiter = LimiterState()

    @Volatile
    private var softClipper = SoftClipperState()

    @Volatile
    private var compAttackCoeff = 0.9

    @Volatile
    private var compReleaseCoeff = 0.99

    @Volatile
    private var limReleaseCoeff = 0.99

    private var compEnvLinear = 0.0
    private var limGainLinear = 1.0

    @Volatile
    var lastGainReductionDb: Float = 0f
        private set

    override fun prepare(sampleRateHz: Int, channelCount: Int) {
        updateTimeConstants(sampleRateHz.coerceAtLeast(8000))
        reset()
    }

    override fun reset() {
        compEnvLinear = 0.0
        limGainLinear = 1.0
        lastGainReductionDb = 0f
    }

    fun updateSettings(
        comp: CompressorState,
        lim: LimiterState,
        clipper: SoftClipperState,
        sampleRateHz: Int,
    ) {
        compressor = comp
        limiter = lim
        softClipper = clipper
        updateTimeConstants(sampleRateHz.coerceAtLeast(8000))
    }

    private fun updateTimeConstants(sampleRateHz: Int) {
        val sr = sampleRateHz.toDouble()
        val atkSec = (compressor.attackMs.coerceIn(0.5f, 250f) / 1000.0)
        val relSec = (compressor.releaseMs.coerceIn(10f, 2000f) / 1000.0)
        val limRelSec = (limiter.releaseMs.coerceIn(5f, 500f) / 1000.0)

        compAttackCoeff = exp(-1.0 / (atkSec * sr))
        compReleaseCoeff = exp(-1.0 / (relSec * sr))
        limReleaseCoeff = exp(-1.0 / (limRelSec * sr))
    }

    override fun processFrame(frame: DoubleArray, channelCount: Int) {
        if (channelCount <= 0) return

        // Linked stereo/multichannel peak detector
        var framePeak = 0.0
        for (ch in 0 until channelCount) {
            val a = abs(frame[ch])
            if (a > framePeak) framePeak = a
        }

        var totalGrDb = 0.0

        // 1. Single-Band Soft-Knee Compressor
        val comp = compressor
        if (comp.enabled) {
            compEnvLinear = if (framePeak > compEnvLinear) {
                compAttackCoeff * compEnvLinear + (1.0 - compAttackCoeff) * framePeak
            } else {
                compReleaseCoeff * compEnvLinear + (1.0 - compReleaseCoeff) * framePeak
            }

            val envDb = BiquadFilter.linearToDb(compEnvLinear)
            val threshold = comp.thresholdDb.toDouble().coerceIn(-60.0, 0.0)
            val ratio = comp.ratio.toDouble().coerceIn(1.0, 20.0)
            val knee = comp.kneeDb.toDouble().coerceIn(0.0, 24.0)
            val halfKnee = knee * 0.5

            val outputDb = when {
                knee > 0.0 && envDb > (threshold - halfKnee) && envDb < (threshold + halfKnee) -> {
                    val over = envDb - threshold + halfKnee
                    envDb + ((1.0 / ratio) - 1.0) * (over * over) / (2.0 * knee)
                }
                envDb >= threshold + halfKnee -> {
                    threshold + (envDb - threshold) / ratio
                }
                else -> envDb
            }

            val gainReductionDb = (outputDb - envDb).coerceAtMost(0.0) // <= 0 dB
            totalGrDb += gainReductionDb
            val totalCompGainDb = gainReductionDb + comp.makeupGainDb.toDouble().coerceIn(-12.0, 24.0)
            val compGainLinear = BiquadFilter.dbToLinear(totalCompGainDb)

            for (ch in 0 until channelCount) {
                frame[ch] *= compGainLinear
            }
        } else {
            compEnvLinear = 0.0
        }

        // 2. Soft Clipper (harmonic saturation stage — intentionally separate from Limiter)
        val sc = softClipper
        if (sc.enabled) {
            val drive = BiquadFilter.dbToLinear(sc.driveDb.toDouble().coerceIn(0.0, 18.0))
            val threshLin = BiquadFilter.dbToLinear(sc.thresholdDb.toDouble().coerceIn(-12.0, 0.0)).coerceIn(0.1, 1.0)
            for (ch in 0 until channelCount) {
                val driven = frame[ch] * drive
                val absVal = abs(driven)
                if (absVal > threshLin) {
                    val sign = if (driven >= 0.0) 1.0 else -1.0
                    val excess = (absVal - threshLin) / (1.0 - threshLin + 0.25)
                    val saturated = threshLin + (1.0 - threshLin) * tanh(excess)
                    frame[ch] = sign * saturated
                } else {
                    frame[ch] = driven
                }
            }
        }

        // 3. Peak Limiter & Clipping Protection
        val lim = limiter
        if (lim.enabled) {
            var postCompPeak = 0.0
            for (ch in 0 until channelCount) {
                val a = abs(frame[ch])
                if (a > postCompPeak) postCompPeak = a
            }
            val threshLin = BiquadFilter.dbToLinear(lim.thresholdDb.toDouble().coerceIn(-24.0, 0.0))
            val ceilingLin = BiquadFilter.dbToLinear(lim.ceilingDb.toDouble().coerceIn(-12.0, 0.0))

            val neededGain = if (postCompPeak > threshLin && postCompPeak > 1e-9) {
                (ceilingLin / postCompPeak).coerceIn(0.001, 1.0)
            } else {
                1.0
            }

            limGainLinear = if (neededGain < limGainLinear) {
                // Fast instant attack to catch digital peaks
                neededGain
            } else {
                limReleaseCoeff * limGainLinear + (1.0 - limReleaseCoeff) * neededGain
            }

            if (limGainLinear < 0.999) {
                totalGrDb += BiquadFilter.linearToDb(limGainLinear)
            }

            for (ch in 0 until channelCount) {
                var sample = frame[ch] * limGainLinear
                if (lim.clippingProtectionEnabled) {
                    sample = sample.coerceIn(-ceilingLin, ceilingLin)
                }
                frame[ch] = sample
            }
        } else {
            limGainLinear = 1.0
        }

        lastGainReductionDb = (-totalGrDb).toFloat().coerceAtLeast(0f)
    }
}
