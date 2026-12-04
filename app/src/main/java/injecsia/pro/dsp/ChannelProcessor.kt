package injecsia.pro.dsp

import injecsia.pro.core.model.ChannelControlState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Real-time PCM Channel & Stereo Processor:
 * - Left/Right Balance (constant-power / linear pan)
 * - Left/Right Independent Gain
 * - Channel Swap (L <-> R)
 * - Left / Right Phase Inversion (180 degrees)
 * - Stereo-to-Mono summing
 * - Mono-to-Stereo true decorrelation using short delay ring-buffer + all-pass phase network
 * - Real Mid/Side Stereo Width control (0.0 .. 2.0)
 *
 * Zero per-sample allocations; handles mono (1ch), stereo (2ch), and multichannel (>2ch) safely.
 */
class ChannelProcessor : DspProcessor {

    @Volatile
    private var config = ChannelControlState()

    @Volatile
    private var targetLeftLinear = 1.0

    @Volatile
    private var targetRightLinear = 1.0

    @Volatile
    private var currentLeftLinear = 1.0

    @Volatile
    private var currentRightLinear = 1.0

    @Volatile
    private var smoothAlpha = 0.01

    // Pre-allocated delay ring buffer for real Mono-to-Stereo Haas + All-Pass decorrelation
    private val haasRing = DoubleArray(MAX_DELAY_SAMPLES)
    private var haasWriteIdx = 0
    private var haasDelaySamples = 16
    private var allPassX1 = 0.0
    private var allPassY1 = 0.0
    private var allPassCoeff = 0.55

    override fun prepare(sampleRateHz: Int, channelCount: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        smoothAlpha = (1.0 - kotlin.math.exp(-1.0 / (0.012 * sr))).coerceIn(0.0005, 0.25)
        // ~0.35 ms micro-delay for decorrelated pseudo-stereo (never pure volume!)
        haasDelaySamples = (0.00035 * sr).toInt().coerceIn(4, MAX_DELAY_SAMPLES - 1)
        val apFreq = 900.0.coerceAtMost(sr * 0.25)
        val tanHalf = kotlin.math.tan(PI * apFreq / sr)
        allPassCoeff = ((tanHalf - 1.0) / (tanHalf + 1.0)).coerceIn(-0.9, 0.9)
        reset()
    }

    override fun reset() {
        haasRing.fill(0.0)
        haasWriteIdx = 0
        allPassX1 = 0.0
        allPassY1 = 0.0
        currentLeftLinear = targetLeftLinear
        currentRightLinear = targetRightLinear
    }

    fun updateSettings(state: ChannelControlState, snapImmediately: Boolean = false) {
        config = state
        if (!state.enabled) {
            targetLeftLinear = 1.0
            targetRightLinear = 1.0
        } else {
            val lDb = state.leftGainDb.toDouble().coerceIn(-12.0, 12.0)
            val rDb = state.rightGainDb.toDouble().coerceIn(-12.0, 12.0)
            val bal = state.balance.toDouble().coerceIn(-1.0, 1.0)
            // Balance attenuates opposite side cleanly without boosting above 0 dB
            val balLeft = if (bal > 0.0) 1.0 - bal else 1.0
            val balRight = if (bal < 0.0) 1.0 + bal else 1.0
            targetLeftLinear = BiquadFilter.dbToLinear(lDb) * balLeft
            targetRightLinear = BiquadFilter.dbToLinear(rDb) * balRight
        }
        if (snapImmediately) {
            currentLeftLinear = targetLeftLinear
            currentRightLinear = targetRightLinear
        }
    }

    override fun processFrame(frame: DoubleArray, channelCount: Int) {
        val cfg = config
        if (!cfg.enabled || channelCount <= 0) return

        currentLeftLinear += smoothAlpha * (targetLeftLinear - currentLeftLinear)
        currentRightLinear += smoothAlpha * (targetRightLinear - currentRightLinear)

        if (channelCount == 1) {
            var mono = frame[0] * currentLeftLinear
            if (cfg.invertLeftPhase) mono = -mono
            frame[0] = mono
            return
        }

        // Handle channels 0 (L) and 1 (R); preserve additional surround channels safely
        var left = frame[0]
        var right = frame[1]

        if (cfg.swapChannels) {
            val tmp = left
            left = right
            right = tmp
        }

        if (cfg.stereoToMono) {
            val mono = 0.5 * (left + right)
            left = mono
            right = mono
        } else if (cfg.monoToStereo) {
            // Real decorrelation: Mid sum + All-Pass & 0.35ms delayed difference side
            val mono = 0.5 * (left + right)
            haasRing[haasWriteIdx] = mono
            val readIdx = (haasWriteIdx - haasDelaySamples + MAX_DELAY_SAMPLES) % MAX_DELAY_SAMPLES
            val delayed = haasRing[readIdx]
            haasWriteIdx = (haasWriteIdx + 1) % MAX_DELAY_SAMPLES

            val apOut = allPassCoeff * delayed + allPassX1 - allPassCoeff * allPassY1
            allPassX1 = delayed
            allPassY1 = apOut

            // Comb/phase decorrelated side energy added in opposing polarity
            val decorSide = 0.32 * (mono - apOut)
            left = mono + decorSide
            right = mono - decorSide
        }

        // True Mid/Side Stereo Width (only meaningful when not forced mono)
        val width = cfg.stereoWidth.toDouble().coerceIn(0.0, 2.0)
        if (!cfg.stereoToMono && kotlin.math.abs(width - 1.0) > 1e-4) {
            val mid = 0.5 * (left + right)
            val side = 0.5 * (left - right) * width
            left = mid + side
            right = mid - side
        }

        left *= currentLeftLinear
        right *= currentRightLinear

        if (cfg.invertLeftPhase) left = -left
        if (cfg.invertRightPhase) right = -right

        frame[0] = left
        frame[1] = right
    }

    companion object {
        private const val MAX_DELAY_SAMPLES = 256
    }
}
