package injecsia.pro.dsp

import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.BitPerfectCompatibilityStatus
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.PeqChannelTarget
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Central real-time DSP Engine coordinating the entire PCM audio processing chain.
 *
 * Audio-thread guarantees:
 * - Zero disk / DB / network / JSON operations
 * - Zero per-sample object allocations
 * - Pre-allocated scratch frame buffer for up to [BiquadFilter.MAX_CHANNELS] channels
 * - Atomic configuration snapshots applied cleanly on buffer boundaries with smooth coefficient slewing
 */
class DspEngine {

    private val equalizerProcessor = EqualizerProcessor()
    private val parametricEqProcessor = ParametricEqProcessor()
    private val gainProcessor = GainProcessor()
    private val tonalControlProcessor = TonalControlProcessor()
    private val dedicatedFiltersProcessor = DedicatedFiltersProcessor()
    private val channelProcessor = ChannelProcessor()
    private val dynamicsProcessor = DynamicsProcessor()

    private val frameScratch = DoubleArray(BiquadFilter.MAX_CHANNELS)

    @Volatile
    private var currentConfig: DspConfiguration = DspConfiguration()

    @Volatile
    private var pendingConfigUpdate = false

    @Volatile
    private var configuredSampleRateHz: Int = 44100

    @Volatile
    private var configuredChannelCount: Int = 2

    @Volatile
    private var configuredEncodingLabel: String = "PCM 16-bit (gözlənilir)"

    @Volatile
    private var pcmPathSupported: Boolean = false

    @Volatile
    private var offloadDisabledForDsp: Boolean = false

    @Volatile
    private var detectedRouteType: AudioOutputRouteType = AudioOutputRouteType.BUILT_IN_SPEAKER

    @Volatile
    private var detectedRouteDescription: String = "Daxili dinamik"

    @Volatile
    private var audiophileBitPerfectLock: Boolean = false

    private val peakInputLinear = AtomicReference(0.0)
    private val peakOutputLinear = AtomicReference(0.0)
    private val clippedSamplesCounter = AtomicLong(0L)
    private val totalFramesCounter = AtomicLong(0L)
    private val lastProcessMicros = AtomicLong(0L)

    @Synchronized
    fun configureFormat(
        sampleRateHz: Int,
        channelCount: Int,
        encodingLabel: String,
        supported: Boolean,
    ) {
        configuredSampleRateHz = sampleRateHz.coerceAtLeast(8000)
        configuredChannelCount = channelCount.coerceIn(1, BiquadFilter.MAX_CHANNELS)
        configuredEncodingLabel = encodingLabel
        pcmPathSupported = supported

        equalizerProcessor.prepare(configuredSampleRateHz, configuredChannelCount)
        parametricEqProcessor.prepare(configuredSampleRateHz, configuredChannelCount)
        gainProcessor.prepare(configuredSampleRateHz)
        tonalControlProcessor.prepare(configuredSampleRateHz, configuredChannelCount)
        dedicatedFiltersProcessor.prepare(configuredSampleRateHz, configuredChannelCount)
        channelProcessor.prepare(configuredSampleRateHz, configuredChannelCount)
        dynamicsProcessor.prepare(configuredSampleRateHz, configuredChannelCount)

        applyConfigToProcessors(currentConfig, snapImmediately = true)
    }

    fun resetBuffers() {
        equalizerProcessor.reset()
        parametricEqProcessor.reset()
        gainProcessor.reset()
        tonalControlProcessor.reset()
        dedicatedFiltersProcessor.reset()
        channelProcessor.reset()
        dynamicsProcessor.reset()
        peakInputLinear.set(0.0)
        peakOutputLinear.set(0.0)
    }

    fun updateConfiguration(config: DspConfiguration) {
        currentConfig = config
        pendingConfigUpdate = true
        // Also update immediately if format already configured so telemetry & curves refresh right away
        applyConfigToProcessors(config, snapImmediately = false)
    }

    fun getConfiguration(): DspConfiguration = currentConfig

    fun setOffloadDisabledStatus(disabled: Boolean) {
        offloadDisabledForDsp = disabled
    }

    fun setDetectedAudioRoute(routeType: AudioOutputRouteType, description: String) {
        detectedRouteType = routeType
        detectedRouteDescription = description
    }

    fun setAudiophileBitPerfectLock(locked: Boolean) {
        if (audiophileBitPerfectLock != locked) {
            audiophileBitPerfectLock = locked
            pendingConfigUpdate = true
            applyConfigToProcessors(currentConfig, snapImmediately = true)
        }
    }

    fun isAudiophileBitPerfectLockActive(): Boolean = audiophileBitPerfectLock

    fun isDspChainEnabledForPlayback(): Boolean {
        val cfg = currentConfig
        return cfg.dspEnabled && !cfg.bypassActive && !audiophileBitPerfectLock
    }

    private fun applyConfigToProcessors(cfg: DspConfiguration, snapImmediately: Boolean) {
        val active = cfg.dspEnabled && !cfg.bypassActive && !audiophileBitPerfectLock

        equalizerProcessor.updateSettings(
            enabled = active && cfg.graphicEqEnabled,
            bandCount = cfg.graphicBandCount,
            bands = cfg.graphicBands,
            snapImmediately = snapImmediately,
        )
        parametricEqProcessor.updateSettings(
            enabled = active && cfg.parametricEqEnabled,
            bands = cfg.parametricBands,
            snapImmediately = snapImmediately,
        )
        tonalControlProcessor.updateSettings(
            state = if (active) cfg.tonal else cfg.tonal.copy(enabled = false),
            snapImmediately = snapImmediately,
        )
        dedicatedFiltersProcessor.updateSettings(
            state = if (active) cfg.filters else cfg.filters.copy(
                subsonic = cfg.filters.subsonic.copy(enabled = false),
                highPass = cfg.filters.highPass.copy(enabled = false),
                lowPass = cfg.filters.lowPass.copy(enabled = false),
                ultrasonic = cfg.filters.ultrasonic.copy(enabled = false),
            ),
            snapImmediately = snapImmediately,
        )
        channelProcessor.updateSettings(
            state = if (active) cfg.channel else cfg.channel.copy(enabled = false),
            snapImmediately = snapImmediately,
        )
        dynamicsProcessor.updateSettings(
            comp = if (active) cfg.compressor else cfg.compressor.copy(enabled = false),
            lim = if (active) cfg.limiter else cfg.limiter.copy(enabled = false),
            clipper = if (active) cfg.softClipper else cfg.softClipper.copy(enabled = false),
            sampleRateHz = configuredSampleRateHz,
        )

        val estPositiveBoost = equalizerProcessor.positiveGainEstimateDb +
            parametricEqProcessor.positiveGainEstimateDb +
            tonalControlProcessor.positiveGainEstimateDb

        gainProcessor.updateSettings(
            preamp = cfg.preamp,
            estimatedPositiveBoostDb = estPositiveBoost,
            isBypassed = !active,
            snapImmediately = snapImmediately,
        )
        pendingConfigUpdate = false
    }

    /**
     * Real-time zero-allocation interleaved Float/Double frame processing entry point.
     * Used directly by Media3 audio processor AND unit/performance benchmark tests.
     */
    fun processNormalizedFrames(
        interleavedSamples: DoubleArray,
        frameCount: Int,
        channelCount: Int,
    ) {
        if (frameCount <= 0 || channelCount <= 0) return
        val startNs = System.nanoTime()

        if (pendingConfigUpdate) {
            applyConfigToProcessors(currentConfig, snapImmediately = false)
        }

        val chCount = channelCount.coerceAtMost(BiquadFilter.MAX_CHANNELS)
        val cfg = currentConfig
        val processingActive = cfg.dspEnabled && !cfg.bypassActive && !audiophileBitPerfectLock

        var maxIn = 0.0
        var maxOut = 0.0
        var clips = 0L

        var sampleIdx = 0
        for (f in 0 until frameCount) {
            for (ch in 0 until chCount) {
                val s = interleavedSamples[sampleIdx + ch]
                frameScratch[ch] = s
                val a = abs(s)
                if (a > maxIn) maxIn = a
            }

            if (processingActive) {
                gainProcessor.applyInputStage(frameScratch, chCount)
                dedicatedFiltersProcessor.processFrame(frameScratch, chCount)
                tonalControlProcessor.processFrame(frameScratch, chCount)
                equalizerProcessor.processFrame(frameScratch, chCount)
                parametricEqProcessor.processFrame(frameScratch, chCount)
                channelProcessor.processFrame(frameScratch, chCount)
                dynamicsProcessor.processFrame(frameScratch, chCount)
                gainProcessor.applyOutputStage(frameScratch, chCount)
            }

            for (ch in 0 until chCount) {
                val out = frameScratch[ch]
                val a = abs(out)
                if (a > maxOut) maxOut = a
                if (a > 1.0001) clips++
                interleavedSamples[sampleIdx + ch] = out.coerceIn(-1.0, 1.0)
            }
            sampleIdx += channelCount
        }

        // Smooth decay for UI peak meter without locking
        val prevIn = peakInputLinear.get()
        peakInputLinear.set(if (maxIn >= prevIn) maxIn else prevIn * 0.85 + maxIn * 0.15)
        val prevOut = peakOutputLinear.get()
        peakOutputLinear.set(if (maxOut >= prevOut) maxOut else prevOut * 0.85 + maxOut * 0.15)

        if (clips > 0L) {
            clippedSamplesCounter.addAndGet(clips)
        }
        totalFramesCounter.addAndGet(frameCount.toLong())
        lastProcessMicros.set(((System.nanoTime() - startNs) / 1_000L).coerceAtLeast(0L))
    }

    /**
     * Converts and processes Media3 PCM ByteBuffer directly into output ByteBuffer.
     */
    fun processPcmByteBuffer(
        input: ByteBuffer,
        output: ByteBuffer,
        bytesPerSample: Int,
        channelCount: Int,
        encodingType: PcmEncodingKind,
        scratchBuffer: DoubleArray,
    ): DoubleArray {
        val remaining = input.remaining()
        val totalSamples = remaining / bytesPerSample
        val frameCount = totalSamples / channelCount
        if (frameCount <= 0) return scratchBuffer

        val working = if (scratchBuffer.size < totalSamples) {
            DoubleArray(totalSamples)
        } else {
            scratchBuffer
        }

        when (encodingType) {
            PcmEncodingKind.PCM_16 -> {
                for (i in 0 until totalSamples) {
                    working[i] = input.getShort().toDouble() / 32768.0
                }
            }

            PcmEncodingKind.PCM_24 -> {
                for (i in 0 until totalSamples) {
                    val b0 = input.get().toInt() and 0xFF
                    val b1 = input.get().toInt() and 0xFF
                    val b2 = input.get().toInt() // signed MSB
                    val int24 = (b2 shl 16) or (b1 shl 8) or b0
                    working[i] = int24.toDouble() / 8388608.0
                }
            }

            PcmEncodingKind.PCM_32 -> {
                for (i in 0 until totalSamples) {
                    working[i] = input.getInt().toDouble() / 2147483648.0
                }
            }

            PcmEncodingKind.PCM_FLOAT -> {
                for (i in 0 until totalSamples) {
                    working[i] = input.getFloat().toDouble()
                }
            }
        }

        processNormalizedFrames(working, frameCount, channelCount)

        when (encodingType) {
            PcmEncodingKind.PCM_16 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (working[i] * 32767.0).toInt().coerceIn(-32768, 32767)
                    output.putShort(scaled.toShort())
                }
            }

            PcmEncodingKind.PCM_24 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (working[i] * 8388607.0).toInt().coerceIn(-8388608, 8388607)
                    output.put((scaled and 0xFF).toByte())
                    output.put(((scaled ushr 8) and 0xFF).toByte())
                    output.put(((scaled ushr 16) and 0xFF).toByte())
                }
            }

            PcmEncodingKind.PCM_32 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (working[i] * 2147483647.0).toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                    output.putInt(scaled.toInt())
                }
            }

            PcmEncodingKind.PCM_FLOAT -> {
                for (i in 0 until totalSamples) {
                    output.putFloat(working[i].toFloat().coerceIn(-1.0f, 1.0f))
                }
            }
        }

        return working
    }

    /**
     * Computes actual mathematical frequency response curve (dB) across [frequenciesHz]
     * directly from live BiquadFilter coefficients (never fake visual curves).
     */
    fun computeFrequencyResponseCurveDb(
        frequenciesHz: List<Double>,
        includeGraphic: Boolean = true,
        includeParametric: Boolean = true,
        includeTonal: Boolean = true,
        includeDedicatedFilters: Boolean = true,
        peqChannel: PeqChannelTarget = PeqChannelTarget.ALL,
    ): List<Float> {
        val sr = configuredSampleRateHz.toDouble()
        val cfg = currentConfig
        if (!cfg.dspEnabled || cfg.bypassActive || audiophileBitPerfectLock) {
            return List(frequenciesHz.size) { 0f }
        }
        return frequenciesHz.map { f ->
            var db = 0.0
            if (includeGraphic && cfg.graphicEqEnabled) {
                db += equalizerProcessor.magnitudeDbAt(f, sr)
            }
            if (includeParametric && cfg.parametricEqEnabled) {
                db += parametricEqProcessor.magnitudeDbAt(f, sr, peqChannel)
            }
            if (includeTonal && cfg.tonal.enabled) {
                db += tonalControlProcessor.magnitudeDbAt(f, sr)
            }
            if (includeDedicatedFilters) {
                db += dedicatedFiltersProcessor.magnitudeDbAt(f, sr)
            }
            db.toFloat().coerceIn(-30f, 30f)
        }
    }

    fun getTelemetrySnapshot(): DspTelemetrySnapshot {
        val cfg = currentConfig
        val activeProcessing = pcmPathSupported && cfg.dspEnabled && !cfg.bypassActive && !audiophileBitPerfectLock
        val peakInDb = BiquadFilter.linearToDb(peakInputLinear.get()).toFloat()
        val peakOutDb = BiquadFilter.linearToDb(peakOutputLinear.get()).toFloat()
        val estBoost = gainProcessor.lastEstimatedPositiveBoostDb.toFloat()
        val netHeadroomDb = estBoost +
            cfg.preamp.preampDb +
            cfg.preamp.eqPreampDb +
            cfg.preamp.inputGainDb +
            cfg.preamp.outputGainDb +
            gainProcessor.lastAutoCompensationDb.toFloat()

        val clipRisk = (activeProcessing && !cfg.limiter.enabled && netHeadroomDb > 1.5f) ||
            peakOutputLinear.get() > 0.99

        val bitPerfectStatus = if (activeProcessing) {
            BitPerfectCompatibilityStatus.DSP_ACTIVE_MODIFIED
        } else {
            BitPerfectCompatibilityStatus.UNKNOWN_NOT_VERIFIED
        }

        return DspTelemetrySnapshot(
            activeSampleRateHz = configuredSampleRateHz,
            activeChannelCount = configuredChannelCount,
            activePcmEncodingLabel = configuredEncodingLabel,
            isPcmPathActive = pcmPathSupported,
            isOffloadDisabledForDsp = offloadDisabledForDsp,
            isDspActuallyProcessing = activeProcessing,
            isBypassed = cfg.bypassActive || !cfg.dspEnabled || audiophileBitPerfectLock,
            bitPerfectStatus = bitPerfectStatus,
            peakInputDb = peakInDb,
            peakOutputDb = peakOutDb,
            compressorGainReductionDb = dynamicsProcessor.lastGainReductionDb,
            autoGainCompensationDb = gainProcessor.lastAutoCompensationDb.toFloat(),
            estimatedPositiveGainDb = estBoost,
            clippingWarning = clipRisk,
            clippedSamplesCount = clippedSamplesCounter.get(),
            lastProcessMicros = lastProcessMicros.get(),
            totalProcessedFrames = totalFramesCounter.get(),
            graphicActiveBands = equalizerProcessor.activeFilterCount,
            peqActiveBands = parametricEqProcessor.activeFilterCount,
            skippedAboveNyquistCount = equalizerProcessor.skippedAboveNyquistCount +
                parametricEqProcessor.skippedAboveNyquistCount +
                dedicatedFiltersProcessor.skippedAboveNyquistCount,
            detectedRouteType = detectedRouteType,
            detectedRouteDescription = detectedRouteDescription,
        )
    }

    enum class PcmEncodingKind {
        PCM_16,
        PCM_24,
        PCM_32,
        PCM_FLOAT,
    }
}
