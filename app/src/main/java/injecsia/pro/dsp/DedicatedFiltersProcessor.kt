package injecsia.pro.dsp

import injecsia.pro.core.model.DedicatedFiltersState
import injecsia.pro.core.model.FilterSlope
import injecsia.pro.core.model.FilterStageConfig
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType

/**
 * Handles Subsonic, High-Pass, Low-Pass, and Ultrasonic filters
 * with selectable 12 dB/oct (1 biquad) and 24 dB/oct (2 cascaded Butterworth biquads) slopes.
 */
class DedicatedFiltersProcessor : DspProcessor {

    private val bank = SmoothBiquadBank(TOTAL_SLOTS)

    @Volatile
    private var sampleRateHz: Int = 44100

    @Volatile
    var skippedAboveNyquistCount: Int = 0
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

    fun updateSettings(state: DedicatedFiltersState, snapImmediately: Boolean = false) {
        val sr = sampleRateHz.toDouble()
        bank.setSlotCount(TOTAL_SLOTS)
        var skipped = 0
        val outCoeffs = ArrayList<BiquadFilter.Coefficients>(TOTAL_SLOTS)

        fun applyStage(slotOffset: Int, type: PeqFilterType, cfg: FilterStageConfig) {
            if (!cfg.enabled) {
                bank.setTargetSlot(slotOffset, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
                bank.setTargetSlot(slotOffset + 1, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
                return
            }
            val freq = cfg.frequencyHz.toDouble()
            if (!BiquadFilter.isFrequencySupported(freq, sr)) {
                skipped++
                bank.setTargetSlot(slotOffset, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
                bank.setTargetSlot(slotOffset + 1, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
                return
            }

            if (cfg.slope == FilterSlope.DB_12) {
                val c1 = BiquadFilter.computeCoefficients(type, freq, 0.0, 0.70710678, sr)
                bank.setTargetSlot(slotOffset, c1, PeqChannelTarget.ALL, snapImmediately)
                bank.setTargetSlot(slotOffset + 1, BiquadFilter.Coefficients.BYPASS, snapImmediately = snapImmediately)
                outCoeffs.add(c1)
            } else {
                // 4th-order Butterworth cascade: Q1 = 0.54119610, Q2 = 1.30656296
                val c1 = BiquadFilter.computeCoefficients(type, freq, 0.0, 0.54119610, sr)
                val c2 = BiquadFilter.computeCoefficients(type, freq, 0.0, 1.30656296, sr)
                bank.setTargetSlot(slotOffset, c1, PeqChannelTarget.ALL, snapImmediately)
                bank.setTargetSlot(slotOffset + 1, c2, PeqChannelTarget.ALL, snapImmediately)
                outCoeffs.add(c1)
                outCoeffs.add(c2)
            }
        }

        applyStage(0, PeqFilterType.HIGH_PASS, state.subsonic)
        applyStage(2, PeqFilterType.HIGH_PASS, state.highPass)
        applyStage(4, PeqFilterType.LOW_PASS, state.lowPass)
        applyStage(6, PeqFilterType.LOW_PASS, state.ultrasonic)

        cachedCoeffs = outCoeffs
        skippedAboveNyquistCount = skipped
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

    companion object {
        private const val TOTAL_SLOTS = 8
    }
}
