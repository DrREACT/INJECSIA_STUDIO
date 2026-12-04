package injecsia.pro.dsp

import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * High-precision RBJ Audio EQ Cookbook biquad coefficient solver and
 * zero-allocation Direct Form II Transposed processor with parameter smoothing.
 */
object BiquadFilter {

    const val MAX_CHANNELS = 8
    const val DB_FLOOR = -96.0
    private val LN10 = ln(10.0)

    data class Coefficients(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
        val active: Boolean = true,
    ) {
        fun magnitudeResponseDb(freqHz: Double, sampleRateHz: Double): Double {
            if (!active || sampleRateHz <= 0.0 || freqHz <= 0.0 || freqHz >= sampleRateHz * 0.5) {
                return 0.0
            }
            val w = 2.0 * PI * freqHz / sampleRateHz
            val cosW = cos(w)
            val cos2W = cos(2.0 * w)
            val sinW = sin(w)
            val sin2W = sin(2.0 * w)

            val numRe = b0 + b1 * cosW + b2 * cos2W
            val numIm = -b1 * sinW - b2 * sin2W
            val denRe = 1.0 + a1 * cosW + a2 * cos2W
            val denIm = -a1 * sinW - a2 * sin2W

            val numMagSq = numRe * numRe + numIm * numIm
            val denMagSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-24)
            val mag = sqrt(numMagSq / denMagSq).coerceAtLeast(1e-12)
            return 20.0 * log10(mag)
        }

        companion object {
            val BYPASS = Coefficients(1.0, 0.0, 0.0, 0.0, 0.0, active = false)
        }
    }

    fun isFrequencySupported(freqHz: Double, sampleRateHz: Double): Boolean {
        if (sampleRateHz <= 0.0) return false
        val nyquist = sampleRateHz * 0.5
        return freqHz in 5.0..(nyquist * 0.98)
    }

    fun computeCoefficients(
        filterType: PeqFilterType,
        frequencyHz: Double,
        gainDb: Double,
        qFactor: Double,
        sampleRateHz: Double,
    ): Coefficients {
        if (!isFrequencySupported(frequencyHz, sampleRateHz)) {
            return Coefficients.BYPASS
        }
        val safeQ = qFactor.coerceIn(0.05, 30.0)
        val clampedGain = gainDb.coerceIn(-24.0, 24.0)
        if ((filterType == PeqFilterType.PEAKING ||
                filterType == PeqFilterType.LOW_SHELF ||
                filterType == PeqFilterType.HIGH_SHELF) &&
            abs(clampedGain) < 0.01
        ) {
            return Coefficients.BYPASS
        }

        val w0 = 2.0 * PI * frequencyHz / sampleRateHz
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * safeQ)
        val aAmp = 10.0.pow(clampedGain / 40.0)

        var b0: Double
        var b1: Double
        var b2: Double
        var a0: Double
        var a1: Double
        var a2: Double

        when (filterType) {
            PeqFilterType.PEAKING -> {
                b0 = 1.0 + alpha * aAmp
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * aAmp
                a0 = 1.0 + alpha / aAmp
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / aAmp
            }

            PeqFilterType.LOW_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * aAmp * ((aAmp - 1.0) - (aAmp + 1.0) * cosW0)
                b2 = aAmp * ((aAmp + 1.0) - (aAmp - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) + (aAmp - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((aAmp - 1.0) + (aAmp + 1.0) * cosW0)
                a2 = (aAmp + 1.0) + (aAmp - 1.0) * cosW0 - twoSqrtAAlpha
            }

            PeqFilterType.HIGH_SHELF -> {
                val twoSqrtAAlpha = 2.0 * sqrt(aAmp) * alpha
                b0 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * aAmp * ((aAmp - 1.0) + (aAmp + 1.0) * cosW0)
                b2 = aAmp * ((aAmp + 1.0) + (aAmp - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (aAmp + 1.0) - (aAmp - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((aAmp - 1.0) - (aAmp + 1.0) * cosW0)
                a2 = (aAmp + 1.0) - (aAmp - 1.0) * cosW0 - twoSqrtAAlpha
            }

            PeqFilterType.LOW_PASS -> {
                b0 = (1.0 - cosW0) * 0.5
                b1 = 1.0 - cosW0
                b2 = (1.0 - cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }

            PeqFilterType.HIGH_PASS -> {
                b0 = (1.0 + cosW0) * 0.5
                b1 = -(1.0 + cosW0)
                b2 = (1.0 + cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }

            PeqFilterType.BAND_PASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }

            PeqFilterType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cosW0
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }

            PeqFilterType.ALL_PASS -> {
                b0 = 1.0 - alpha
                b1 = -2.0 * cosW0
                b2 = 1.0 + alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
        }

        if (abs(a0) < 1e-18) return Coefficients.BYPASS
        val invA0 = 1.0 / a0
        return Coefficients(
            b0 = b0 * invA0,
            b1 = b1 * invA0,
            b2 = b2 * invA0,
            a1 = a1 * invA0,
            a2 = a2 * invA0,
            active = true,
        )
    }

    fun dbToLinear(db: Double): Double = kotlin.math.exp(db * LN10 / 20.0)

    fun linearToDb(linear: Double): Double {
        val absVal = abs(linear)
        return if (absVal <= 1e-5) DB_FLOOR else 20.0 * log10(absVal)
    }
}

/**
 * Zero-allocation pre-allocated bank of biquad filters across up to [BiquadFilter.MAX_CHANNELS].
 * Coefficients smoothly slew toward their target values per sample to eliminate zipper noise / clicks.
 */
class SmoothBiquadBank(private val maxBands: Int) {
    private val curB0 = DoubleArray(maxBands) { 1.0 }
    private val curB1 = DoubleArray(maxBands)
    private val curB2 = DoubleArray(maxBands)
    private val curA1 = DoubleArray(maxBands)
    private val curA2 = DoubleArray(maxBands)

    private val tgtB0 = DoubleArray(maxBands) { 1.0 }
    private val tgtB1 = DoubleArray(maxBands)
    private val tgtB2 = DoubleArray(maxBands)
    private val tgtA1 = DoubleArray(maxBands)
    private val tgtA2 = DoubleArray(maxBands)

    private val bandActive = BooleanArray(maxBands)
    private val channelMask = IntArray(maxBands) { CHANNEL_ALL }

    // Flattened DF-II Transposed delay states: index = band * MAX_CHANNELS + ch
    private val z1 = DoubleArray(maxBands * BiquadFilter.MAX_CHANNELS)
    private val z2 = DoubleArray(maxBands * BiquadFilter.MAX_CHANNELS)

    @Volatile
    private var activeSlotCount = 0

    @Volatile
    private var coeffSmoothAlpha = 0.01

    fun prepare(sampleRateHz: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        // ~12 ms time constant for smooth click-free coefficient transitions
        coeffSmoothAlpha = (1.0 - kotlin.math.exp(-1.0 / (0.012 * sr))).coerceIn(0.0005, 0.25)
        resetStates()
    }

    fun resetStates() {
        z1.fill(0.0)
        z2.fill(0.0)
        for (i in 0 until maxBands) {
            curB0[i] = tgtB0[i]
            curB1[i] = tgtB1[i]
            curB2[i] = tgtB2[i]
            curA1[i] = tgtA1[i]
            curA2[i] = tgtA2[i]
        }
    }

    fun setTargetSlot(
        slot: Int,
        coeffs: BiquadFilter.Coefficients,
        target: PeqChannelTarget = PeqChannelTarget.ALL,
        snapImmediately: Boolean = false,
    ) {
        if (slot !in 0 until maxBands) return
        tgtB0[slot] = coeffs.b0
        tgtB1[slot] = coeffs.b1
        tgtB2[slot] = coeffs.b2
        tgtA1[slot] = coeffs.a1
        tgtA2[slot] = coeffs.a2
        bandActive[slot] = coeffs.active
        channelMask[slot] = when (target) {
            PeqChannelTarget.ALL -> CHANNEL_ALL
            PeqChannelTarget.LEFT -> CHANNEL_LEFT
            PeqChannelTarget.RIGHT -> CHANNEL_RIGHT
        }
        if (snapImmediately) {
            curB0[slot] = coeffs.b0
            curB1[slot] = coeffs.b1
            curB2[slot] = coeffs.b2
            curA1[slot] = coeffs.a1
            curA2[slot] = coeffs.a2
        }
    }

    fun setSlotCount(count: Int) {
        val clamped = count.coerceIn(0, maxBands)
        for (i in clamped until maxBands) {
            bandActive[i] = false
            tgtB0[i] = 1.0
            tgtB1[i] = 0.0
            tgtB2[i] = 0.0
            tgtA1[i] = 0.0
            tgtA2[i] = 0.0
        }
        activeSlotCount = clamped
    }

    fun processFrame(frame: DoubleArray, channelCount: Int) {
        val slots = activeSlotCount
        if (slots <= 0) return
        val channels = channelCount.coerceIn(1, BiquadFilter.MAX_CHANNELS)
        val alpha = coeffSmoothAlpha

        for (b in 0 until slots) {
            val cb0 = curB0[b] + alpha * (tgtB0[b] - curB0[b])
            val cb1 = curB1[b] + alpha * (tgtB1[b] - curB1[b])
            val cb2 = curB2[b] + alpha * (tgtB2[b] - curB2[b])
            val ca1 = curA1[b] + alpha * (tgtA1[b] - curA1[b])
            val ca2 = curA2[b] + alpha * (tgtA2[b] - curA2[b])
            curB0[b] = cb0
            curB1[b] = cb1
            curB2[b] = cb2
            curA1[b] = ca1
            curA2[b] = ca2

            val isBypassed = !bandActive[b] &&
                abs(cb0 - 1.0) < 1e-6 &&
                abs(cb1) < 1e-6 &&
                abs(cb2) < 1e-6 &&
                abs(ca1) < 1e-6 &&
                abs(ca2) < 1e-6
            if (isBypassed) continue

            val mask = channelMask[b]
            val baseOffset = b * BiquadFilter.MAX_CHANNELS
            for (ch in 0 until channels) {
                if (mask == CHANNEL_LEFT && ch != 0) continue
                if (mask == CHANNEL_RIGHT && ch != 1) continue
                val idx = baseOffset + ch
                val x = frame[ch]
                val y = cb0 * x + z1[idx]
                z1[idx] = cb1 * x - ca1 * y + z2[idx]
                z2[idx] = cb2 * x - ca2 * y
                frame[ch] = y
            }
        }
    }

    companion object {
        private const val CHANNEL_ALL = 0
        private const val CHANNEL_LEFT = 1
        private const val CHANNEL_RIGHT = 2
    }
}
