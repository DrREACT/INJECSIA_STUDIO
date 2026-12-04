package injecsia.pro.dsp

import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import injecsia.pro.core.model.TonalControlState
import kotlin.math.abs

/**
 * Single integrated Tonal Control processor implementing Bass Boost, Treble Boost,
 * Sub-bass, Mid-bass, Midrange, Presence, Brilliance, Low Shelf, High Shelf,
 * and Loudness Compensation in the shared DSP chain without duplicating effects.
 */
class TonalControlProcessor : DspProcessor {

    private val bank = SmoothBiquadBank(TONAL_SLOT_COUNT)

    @Volatile
    private var sampleRateHz: Int = 44100

    @Volatile
    var positiveGainEstimateDb: Double = 0.0
        private set

    @Volatile
    private var cachedCoeffs: List<BiquadFilter.Coefficients> = emptyList()

    override fun prepare(sampleRateHz: Int, channelCount: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        bank.prepare(this.sampleRateHz)
    }

    override fun reset() {
        bank.resetStates()
    }

    fun updateSettings(state: TonalControlState, snapImmediately: Boolean = false) {
        val sr = sampleRateHz.toDouble()
        bank.setSlotCount(TONAL_SLOT_COUNT)

        if (!state.enabled) {
            for (slot in 0 until TONAL_SLOT_COUNT) {
                bank.setTargetSlot(slot, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
            }
            cachedCoeffs = emptyList()
            positiveGainEstimateDb = 0.0
            return
        }

        // Loudness contour applies subtle Fletcher-Munson low/high lift scaled by intensity
        val loudnessScale = if (state.loudnessCompensationEnabled) {
            (state.loudnessIntensityPercent.coerceIn(0f, 100f) / 100.0)
        } else {
            0.0
        }
        val loudnessBass = loudnessScale * 5.0
        val loudnessTreble = loudnessScale * 3.2

        // Combine dedicated Bass/Treble + Shelf cleanly so no double-application occurs
        val lowShelfTotalDb = (state.lowShelfDb + state.bassBoostDb + loudnessBass).coerceIn(-12.0, 16.0)
        val highShelfTotalDb = (state.highShelfDb + state.trebleBoostDb + loudnessTreble).coerceIn(-12.0, 16.0)

        val specs = listOf(
            Spec(PeqFilterType.LOW_SHELF, 95.0, lowShelfTotalDb, 0.707),
            Spec(PeqFilterType.PEAKING, 45.0, state.subBassDb.toDouble().coerceIn(-12.0, 12.0), 0.9),
            Spec(PeqFilterType.PEAKING, 115.0, state.midBassDb.toDouble().coerceIn(-12.0, 12.0), 1.0),
            Spec(PeqFilterType.PEAKING, 900.0, state.midrangeDb.toDouble().coerceIn(-12.0, 12.0), 0.95),
            Spec(PeqFilterType.PEAKING, 3500.0, state.presenceDb.toDouble().coerceIn(-12.0, 12.0), 1.15),
            Spec(PeqFilterType.PEAKING, 10500.0, state.brillianceDb.toDouble().coerceIn(-12.0, 12.0), 1.1),
            Spec(PeqFilterType.HIGH_SHELF, 7800.0, highShelfTotalDb, 0.707),
        )

        var posGain = 0.0
        val coeffsOut = ArrayList<BiquadFilter.Coefficients>(TONAL_SLOT_COUNT)

        specs.forEachIndexed { idx, spec ->
            val coeffs = if (abs(spec.gainDb) >= 0.01 && BiquadFilter.isFrequencySupported(spec.freqHz, sr)) {
                if (spec.gainDb > 0.0) posGain += spec.gainDb * 0.55
                BiquadFilter.computeCoefficients(spec.type, spec.freqHz, spec.gainDb, spec.q, sr)
            } else {
                BiquadFilter.Coefficients.BYPASS
            }
            bank.setTargetSlot(idx, coeffs, PeqChannelTarget.ALL, snapImmediately)
            coeffsOut.add(coeffs)
        }

        cachedCoeffs = coeffsOut
        positiveGainEstimateDb = posGain.coerceAtMost(16.0)
    }

    override fun processFrame(frame: DoubleArray, channelCount: Int) {
        bank.processFrame(frame, channelCount)
    }

    fun magnitudeDbAt(freqHz: Double, sampleRate: Double): Double {
        var sum = 0.0
        for (c in cachedCoeffs) {
            if (c.active) sum += c.magnitudeResponseDb(freqHz, sampleRate)
        }
        return sum
    }

    private data class Spec(
        val type: PeqFilterType,
        val freqHz: Double,
        val gainDb: Double,
        val q: Double,
    )

    companion object {
        private const val TONAL_SLOT_COUNT = 7
    }
}
