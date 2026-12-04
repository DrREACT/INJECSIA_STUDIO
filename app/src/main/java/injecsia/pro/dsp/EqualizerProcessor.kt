package injecsia.pro.dsp

import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.GraphicEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import kotlin.math.abs

/**
 * Unified Graphic Equalizer processor supporting 10, 15, 20, and 31 bands
 * on a single pre-allocated SmoothBiquadBank without allocating per-sample objects.
 */
class EqualizerProcessor : DspProcessor {

    private val bank = SmoothBiquadBank(MAX_GRAPHIC_BANDS)

    @Volatile
    private var sampleRateHz: Int = 44100

    @Volatile
    var activeFilterCount: Int = 0
        private set

    @Volatile
    var skippedAboveNyquistCount: Int = 0
        private set

    @Volatile
    var positiveGainEstimateDb: Double = 0.0
        private set

    @Volatile
    private var cachedCoefficients: List<BiquadFilter.Coefficients> = emptyList()

    @Volatile
    private var cachedBandCount: GraphicBandCount = GraphicBandCount.BAND_10

    override fun prepare(sampleRateHz: Int, channelCount: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        bank.prepare(this.sampleRateHz)
    }

    override fun reset() {
        bank.resetStates()
    }

    fun updateSettings(
        enabled: Boolean,
        bandCount: GraphicBandCount,
        bands: List<GraphicEqBand>,
        snapImmediately: Boolean = false,
    ) {
        val sr = sampleRateHz.toDouble()
        val count = bandCount.count.coerceAtMost(MAX_GRAPHIC_BANDS)
        val qFactor = qForBandCount(bandCount)
        val coeffList = ArrayList<BiquadFilter.Coefficients>(count)
        var activeCount = 0
        var skippedNyquist = 0
        var positiveBoostSum = 0.0

        bank.setSlotCount(count)
        for (i in 0 until count) {
            val band = bands.getOrNull(i)
            val freq = (band?.frequencyHz ?: 1000f).toDouble()
            val gain = if (enabled && band?.enabled == true) band.gainDb.toDouble() else 0.0
            val supported = BiquadFilter.isFrequencySupported(freq, sr)
            if (!supported && enabled && band?.enabled == true) {
                skippedNyquist++
            }
            val coeffs = if (enabled && band?.enabled == true && supported && abs(gain) >= 0.01) {
                activeCount++
                if (gain > 0.0) {
                    positiveBoostSum += gain
                }
                BiquadFilter.computeCoefficients(
                    filterType = PeqFilterType.PEAKING,
                    frequencyHz = freq,
                    gainDb = gain,
                    qFactor = qFactor,
                    sampleRateHz = sr,
                )
            } else {
                BiquadFilter.Coefficients.BYPASS
            }
            bank.setTargetSlot(
                slot = i,
                coeffs = coeffs,
                target = PeqChannelTarget.ALL,
                snapImmediately = snapImmediately,
            )
            coeffList.add(coeffs)
        }

        cachedCoefficients = coeffList
        cachedBandCount = bandCount
        activeFilterCount = activeCount
        skippedAboveNyquistCount = skippedNyquist
        positiveGainEstimateDb = (positiveBoostSum * 0.45).coerceAtMost(18.0)
    }

    override fun processFrame(frame: DoubleArray, channelCount: Int) {
        bank.processFrame(frame, channelCount)
    }

    fun magnitudeDbAt(freqHz: Double, sampleRate: Double): Double {
        var total = 0.0
        for (c in cachedCoefficients) {
            if (c.active) {
                total += c.magnitudeResponseDb(freqHz, sampleRate)
            }
        }
        return total
    }

    companion object {
        const val MAX_GRAPHIC_BANDS = 31

        fun qForBandCount(bandCount: GraphicBandCount): Double = when (bandCount) {
            GraphicBandCount.BAND_10 -> 1.414 // ~1 octave ISO Q
            GraphicBandCount.BAND_15 -> 2.15  // ~2/3 octave
            GraphicBandCount.BAND_20 -> 2.87  // ~1/2 octave
            GraphicBandCount.BAND_31 -> 4.318 // ~1/3 octave ISO Q
        }
    }
}
