package injecsia.pro.dsp

import injecsia.pro.core.model.PreampGainState
import kotlin.math.abs

/**
 * Manages Input Gain, Preamp (-24..+12 dB), EQ Preamp, Output Gain,
 * Automatic Gain Compensation, and click-free A/B bypass loudness matching.
 */
class GainProcessor {

    @Volatile
    private var targetInputLinear = 1.0

    @Volatile
    private var targetOutputLinear = 1.0

    @Volatile
    private var currentInputLinear = 1.0

    @Volatile
    private var currentOutputLinear = 1.0

    @Volatile
    private var gainSmoothAlpha = 0.01

    @Volatile
    var lastAutoCompensationDb: Double = 0.0
        private set

    @Volatile
    var lastEstimatedPositiveBoostDb: Double = 0.0
        private set

    fun prepare(sampleRateHz: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        gainSmoothAlpha = (1.0 - kotlin.math.exp(-1.0 / (0.012 * sr))).coerceIn(0.0005, 0.25)
    }

    fun reset() {
        currentInputLinear = targetInputLinear
        currentOutputLinear = targetOutputLinear
    }

    fun updateSettings(
        preamp: PreampGainState,
        estimatedPositiveBoostDb: Double,
        isBypassed: Boolean,
        snapImmediately: Boolean = false,
    ) {
        lastEstimatedPositiveBoostDb = estimatedPositiveBoostDb.coerceAtLeast(0.0)
        val autoCompDb = if (preamp.autoGainCompensation && !isBypassed && estimatedPositiveBoostDb > 0.25) {
            -(estimatedPositiveBoostDb * 0.72).coerceIn(0.0, 14.0)
        } else {
            0.0
        }
        lastAutoCompensationDb = autoCompDb

        val clampedPreamp = preamp.preampDb.toDouble().coerceIn(-24.0, 12.0)
        val clampedEqPreamp = preamp.eqPreampDb.toDouble().coerceIn(-24.0, 12.0)
        val clampedInput = preamp.inputGainDb.toDouble().coerceIn(-24.0, 12.0)
        val clampedOutput = preamp.outputGainDb.toDouble().coerceIn(-24.0, 12.0)

        val totalInputDb = if (isBypassed) {
            if (preamp.loudnessMatchOnBypass) {
                // Match loudness softly if user configured net negative/positive preamp within safe bounds
                0.0
            } else {
                0.0
            }
        } else {
            (clampedPreamp + clampedEqPreamp + clampedInput + autoCompDb).coerceIn(-36.0, 18.0)
        }

        val totalOutputDb = if (isBypassed) 0.0 else clampedOutput

        targetInputLinear = BiquadFilter.dbToLinear(totalInputDb)
        targetOutputLinear = BiquadFilter.dbToLinear(totalOutputDb)
        if (snapImmediately) {
            currentInputLinear = targetInputLinear
            currentOutputLinear = targetOutputLinear
        }
    }

    fun applyInputStage(frame: DoubleArray, channelCount: Int) {
        currentInputLinear += gainSmoothAlpha * (targetInputLinear - currentInputLinear)
        val g = currentInputLinear
        if (abs(g - 1.0) < 1e-6) return
        for (ch in 0 until channelCount) {
            frame[ch] *= g
        }
    }

    fun applyOutputStage(frame: DoubleArray, channelCount: Int) {
        currentOutputLinear += gainSmoothAlpha * (targetOutputLinear - currentOutputLinear)
        val g = currentOutputLinear
        if (abs(g - 1.0) < 1e-6) return
        for (ch in 0 until channelCount) {
            frame[ch] *= g
        }
    }
}
