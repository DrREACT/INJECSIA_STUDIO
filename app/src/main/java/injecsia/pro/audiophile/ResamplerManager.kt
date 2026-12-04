package injecsia.pro.audiophile

import injecsia.pro.core.model.DitherConfig
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Pure-Kotlin, zero-per-sample-allocation real-time Polyphase Windowed Sinc Resampler
 * with anti-aliasing cutoff scaling for downsampling and a fast linear mode for low-CPU fallback.
 *
 * Strictly bypassed when Bit-Perfect lock is active or inputRate == outputRate.
 */
class ResamplerManager {

    @Volatile
    private var inputSampleRateHz: Int = 44100

    @Volatile
    private var outputSampleRateHz: Int = 44100

    @Volatile
    private var channelCount: Int = 2

    @Volatile
    private var algorithm: ResamplerAlgorithm = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE

    // Precomputed polyphase sinc filter bank: PHASE_COUNT x TAPS
    private var polyphaseTable = DoubleArray(PHASE_COUNT * SINC_TAPS)
    private var tableCutoffRatio = -1.0

    // Circular delay history per channel: MAX_CHANNELS * HISTORY_LEN
    private val history = DoubleArray(MAX_CHANNELS * HISTORY_LEN)
    private var historyWritePos = 0
    private var phasePosition = 0.0
    private var stepRatio = 1.0

    private var outputScratch = DoubleArray(8192)

    fun configure(
        inSampleRateHz: Int,
        outSampleRateHz: Int,
        channels: Int,
        algo: ResamplerAlgorithm,
    ) {
        val safeIn = inSampleRateHz.coerceAtLeast(8000)
        val safeOut = outSampleRateHz.coerceAtLeast(8000)
        val safeCh = channels.coerceIn(1, MAX_CHANNELS)
        val changedRates = (safeIn != inputSampleRateHz || safeOut != outputSampleRateHz || safeCh != channelCount)

        inputSampleRateHz = safeIn
        outputSampleRateHz = safeOut
        channelCount = safeCh
        algorithm = algo
        stepRatio = safeIn.toDouble() / safeOut.toDouble()

        val targetCutoff = min(1.0, safeOut.toDouble() / safeIn.toDouble()) * 0.92
        if (kotlin.math.abs(targetCutoff - tableCutoffRatio) > 1e-4) {
            rebuildSincTable(targetCutoff)
            tableCutoffRatio = targetCutoff
        }
        if (changedRates) {
            reset()
        }
    }

    fun reset() {
        history.fill(0.0)
        historyWritePos = 0
        phasePosition = 0.0
    }

    fun isConversionNeeded(): Boolean = inputSampleRateHz != outputSampleRateHz

    /**
     * Resamples [inputFrames] frames from [inInterleaved] and returns (outputArray, outputFrameCount).
     * Never allocates inside the sample loop; grows scratch only when buffer size increases.
     */
    fun process(
        inInterleaved: DoubleArray,
        inputFrames: Int,
    ): Pair<DoubleArray, Int> {
        if (inputFrames <= 0 || inputSampleRateHz == outputSampleRateHz) {
            return inInterleaved to inputFrames
        }

        val chCount = channelCount
        val estimatedOut = ((inputFrames.toDouble() / stepRatio) + 16).toInt().coerceAtLeast(16)
        val neededSamples = estimatedOut * chCount
        if (outputScratch.size < neededSamples) {
            outputScratch = DoubleArray(neededSamples * 2)
        }

        val halfTaps = SINC_TAPS / 2
        var outFrame = 0

        for (i in 0 until inputFrames) {
            val baseIn = i * chCount
            val baseHist = historyWritePos * MAX_CHANNELS
            for (ch in 0 until chCount) {
                history[baseHist + ch] = inInterleaved[baseIn + ch]
            }
            historyWritePos = (historyWritePos + 1) and HISTORY_MASK

            // Generate output frames while phasePosition stays inside the newly fed input window
            while (phasePosition < 1.0) {
                if (outFrame * chCount + chCount > outputScratch.size) {
                    outputScratch = outputScratch.copyOf(outputScratch.size * 2)
                }

                val outBase = outFrame * chCount
                if (algorithm == ResamplerAlgorithm.LINEAR_INTERPOLATION) {
                    val newestIdx = (historyWritePos - 1) and HISTORY_MASK
                    val prevIdx = (historyWritePos - 2) and HISTORY_MASK
                    val frac = phasePosition
                    val invFrac = 1.0 - frac
                    val offNewest = newestIdx * MAX_CHANNELS
                    val offPrev = prevIdx * MAX_CHANNELS
                    for (ch in 0 until chCount) {
                        outputScratch[outBase + ch] =
                            (history[offPrev + ch] * invFrac + history[offNewest + ch] * frac)
                                .coerceIn(-1.0, 1.0)
                    }
                } else {
                    val phaseIdx = (phasePosition * PHASE_COUNT).toInt().coerceIn(0, PHASE_COUNT - 1)
                    val tableOffset = phaseIdx * SINC_TAPS
                    // Center around sample (historyWritePos - halfTaps) so filter is causal & symmetric
                    val centerPos = historyWritePos - halfTaps
                    for (ch in 0 until chCount) {
                        var acc = 0.0
                        for (t in 0 until SINC_TAPS) {
                            val rel = t - halfTaps + 1
                            val ringIdx = (centerPos - rel) and HISTORY_MASK
                            acc += history[ringIdx * MAX_CHANNELS + ch] * polyphaseTable[tableOffset + t]
                        }
                        outputScratch[outBase + ch] = acc.coerceIn(-1.0, 1.0)
                    }
                }
                outFrame++
                phasePosition += stepRatio
            }
            phasePosition -= 1.0
        }

        return outputScratch to outFrame
    }

    private fun rebuildSincTable(cutoff: Double) {
        val half = (SINC_TAPS - 1) * 0.5
        for (p in 0 until PHASE_COUNT) {
            val frac = p.toDouble() / PHASE_COUNT.toDouble()
            val rowOffset = p * SINC_TAPS
            var sum = 0.0
            for (t in 0 until SINC_TAPS) {
                val x = (t.toDouble() - half) - frac
                val sinc = if (kotlin.math.abs(x) < 1e-9) {
                    cutoff
                } else {
                    sin(PI * cutoff * x) / (PI * x)
                }
                // 4-term Blackman-Harris window for > 90 dB stopband attenuation
                val n = ((t.toDouble() - frac) / (SINC_TAPS - 1)).coerceIn(0.0, 1.0)
                val w = 0.35875 -
                    0.48829 * cos(2.0 * PI * n) +
                    0.14128 * cos(4.0 * PI * n) -
                    0.01168 * cos(6.0 * PI * n)
                val coeff = sinc * w
                polyphaseTable[rowOffset + t] = coeff
                sum += coeff
            }
            if (kotlin.math.abs(sum) > 1e-12) {
                val invSum = 1.0 / sum
                for (t in 0 until SINC_TAPS) {
                    polyphaseTable[rowOffset + t] *= invSum
                }
            }
        }
    }

    companion object {
        private const val MAX_CHANNELS = 8
        private const val SINC_TAPS = 24
        private const val PHASE_COUNT = 256
        private const val HISTORY_LEN = 64 // power of 2 >= SINC_TAPS
        private const val HISTORY_MASK = HISTORY_LEN - 1

        fun resolveTargetSampleRate(
            mode: ResamplerMode,
            sourceRateHz: Int,
            deviceSupportedRates: List<Int>,
            manualRateHz: Int?,
        ): Int {
            return when (mode) {
                ResamplerMode.DISABLED,
                ResamplerMode.NATIVE_SOURCE_RATE -> sourceRateHz
                ResamplerMode.MANUAL_SAMPLE_RATE,
                ResamplerMode.HIGH_QUALITY,
                ResamplerMode.HIGH_PERFORMANCE -> {
                    if (manualRateHz != null && manualRateHz > 0) {
                        if (deviceSupportedRates.isEmpty() || manualRateHz in deviceSupportedRates) {
                            manualRateHz
                        } else {
                            closestSupportedRate(manualRateHz, deviceSupportedRates)
                        }
                    } else {
                        sourceRateHz
                    }
                }
                ResamplerMode.AUTOMATIC -> {
                    if (deviceSupportedRates.isEmpty() || sourceRateHz in deviceSupportedRates) {
                        sourceRateHz
                    } else {
                        closestSupportedRate(sourceRateHz, deviceSupportedRates)
                    }
                }
            }
        }

        private fun closestSupportedRate(target: Int, supported: List<Int>): Int {
            if (supported.isEmpty()) return target
            // Prefer exact integer multiples >= target, else nearest supported rate
            val multiples = supported.filter { it >= target && it % target == 0 }
            if (multiples.isNotEmpty()) return multiples.min()
            return supported.minByOrNull { kotlin.math.abs(it - target) } ?: target
        }
    }
}

/**
 * TPDF Dithering & First-Order Error-Feedback Noise Shaping.
 * Only executes when bit depth is actually reduced (e.g., 32/Float -> 16-bit or 24-bit)
 * and is strictly bypassed in Bit-Perfect mode.
 */
class DitherProcessor {

    private var rngState: Long = 0x5DEECE66DL
    private val errorFeedback = DoubleArray(8)

    fun reset() {
        errorFeedback.fill(0.0)
    }

    fun shouldApplyDither(
        config: DitherConfig,
        sourceBitDepth: Int,
        targetBitDepthOption: OutputBitDepthOption,
        bitPerfectActive: Boolean,
    ): Boolean {
        if (bitPerfectActive || !config.enabled) return false
        val targetBits = when (targetBitDepthOption) {
            OutputBitDepthOption.AUTO_FOLLOW_STREAM -> sourceBitDepth
            OutputBitDepthOption.PCM_16 -> 16
            OutputBitDepthOption.PCM_24 -> 24
            OutputBitDepthOption.PCM_32,
            OutputBitDepthOption.PCM_FLOAT -> 32
        }
        // Only apply dither when reducing precision (do not inject noise needlessly if bit depth unchanged or higher)
        return targetBits in 8..24 && (sourceBitDepth <= 0 || targetBits < sourceBitDepth || sourceBitDepth == 32)
    }

    fun processFrames(
        interleaved: DoubleArray,
        frameCount: Int,
        channelCount: Int,
        targetBitDepthOption: OutputBitDepthOption,
        tpdf: Boolean,
        noiseShaping: Boolean,
    ) {
        val bits = when (targetBitDepthOption) {
            OutputBitDepthOption.PCM_16 -> 16
            OutputBitDepthOption.PCM_24 -> 24
            else -> return
        }
        val scale = if (bits == 16) 32767.0 else 8388607.0
        val invScale = 1.0 / scale
        val chCount = channelCount.coerceIn(1, 8)

        for (f in 0 until frameCount) {
            val base = f * chCount
            for (ch in 0 until chCount) {
                val inputSample = interleaved[base + ch]
                val shaped = if (noiseShaping) {
                    inputSample + 0.5 * errorFeedback[ch]
                } else {
                    inputSample
                }
                val ditherLsb = if (tpdf) {
                    (nextUniformMinus1To1() + nextUniformMinus1To1()) * 0.5
                } else {
                    0.0
                }
                val quantizedInt = floor((shaped * scale + ditherLsb) + 0.5)
                val quantized = (quantizedInt * invScale).coerceIn(-1.0, 1.0)
                if (noiseShaping) {
                    errorFeedback[ch] = (shaped - quantized).coerceIn(-2.0 * invScale, 2.0 * invScale)
                }
                interleaved[base + ch] = quantized
            }
        }
    }

    private fun nextUniformMinus1To1(): Double {
        // Fast xorshift64* PRNG, zero object allocations
        var x = rngState
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        rngState = x
        val u = ((x * 0x2545F4914F6CDD1DL) ushr 11).toDouble() / (1L shl 53).toDouble()
        return u * 2.0 - 1.0
    }
}
