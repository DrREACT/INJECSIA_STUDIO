package injecsia.pro.dsp

import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.ParametricEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType

/**
 * Parametric Equalizer processor with pre-allocated 64-band internal architecture
 * (UI user limit currently capped at 10 active bands per Phase 4.0 Section 4.1).
 */
class ParametricEqProcessor : DspProcessor {

    private val bank = SmoothBiquadBank(DspConfiguration.INTERNAL_MAX_PEQ_BANDS)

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
    private var cachedCoefficients: List<Pair<PeqChannelTarget, BiquadFilter.Coefficients>> = emptyList()

    override fun prepare(sampleRateHz: Int, channelCount: Int) {
        this.sampleRateHz = sampleRateHz.coerceAtLeast(8000)
        bank.prepare(this.sampleRateHz)
    }

    override fun reset() {
        bank.resetStates()
    }

    fun updateSettings(
        enabled: Boolean,
        bands: List<ParametricEqBand>,
        snapImmediately: Boolean = false,
    ) {
        val sr = sampleRateHz.toDouble()
        val capped = bands.take(DspConfiguration.INTERNAL_MAX_PEQ_BANDS)
        bank.setSlotCount(capped.size)

        val list = ArrayList<Pair<PeqChannelTarget, BiquadFilter.Coefficients>>(capped.size)
        var active = 0
        var skipped = 0
        var posGain = 0.0

        capped.forEachIndexed { index, band ->
            val supported = BiquadFilter.isFrequencySupported(band.frequencyHz.toDouble(), sr)
            if (!supported && enabled && band.enabled) {
                skipped++
            }
            val coeffs = if (enabled && band.enabled && supported) {
                val computed = BiquadFilter.computeCoefficients(
                    filterType = band.filterType,
                    frequencyHz = band.frequencyHz.toDouble(),
                    gainDb = band.gainDb.toDouble(),
                    qFactor = band.qFactor.toDouble(),
                    sampleRateHz = sr,
                )
                if (computed.active) {
                    active++
                    if (band.gainDb > 0f && (
                            band.filterType == PeqFilterType.PEAKING ||
                                band.filterType == PeqFilterType.LOW_SHELF ||
                                band.filterType == PeqFilterType.HIGH_SHELF
                            )
                    ) {
                        posGain += band.gainDb * 0.55
                    }
                }
                computed
            } else {
                BiquadFilter.Coefficients.BYPASS
            }

            bank.setTargetSlot(
                slot = index,
                coeffs = coeffs,
                target = band.channelTarget,
                snapImmediately = snapImmediately,
            )
            list.add(band.channelTarget to coeffs)
        }

        cachedCoefficients = list
        activeFilterCount = active
        skippedAboveNyquistCount = skipped
        positiveGainEstimateDb = posGain.coerceAtMost(18.0)
    }

    override fun processFrame(frame: DoubleArray, channelCount: Int) {
        bank.processFrame(frame, channelCount)
    }

    fun magnitudeDbAt(freqHz: Double, sampleRate: Double, channel: PeqChannelTarget = PeqChannelTarget.ALL): Double {
        var sum = 0.0
        for ((target, c) in cachedCoefficients) {
            if (!c.active) continue
            if (channel == PeqChannelTarget.ALL || target == PeqChannelTarget.ALL || target == channel) {
                sum += c.magnitudeResponseDb(freqHz, sampleRate)
            }
        }
        return sum
    }
}
