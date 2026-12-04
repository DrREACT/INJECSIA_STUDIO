package injecsia.pro.advanced.visualizer

import injecsia.pro.advanced.AdvancedAudioPreferencesStore
import injecsia.pro.core.model.VisualizerAnalysisFrame
import injecsia.pro.core.model.VisualizerMode
import injecsia.pro.core.model.VisualizerSettings
import injecsia.pro.core.model.VisualizerThemePreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-free ring-buffered real-time FFT, Waveform, RMS & Peak audio analyzer.
 * Zero per-sample allocations on the Media3 audio thread; analysis coroutine runs
 * ONLY while Visualizer is enabled AND at least one UI screen is observing.
 */
class AudioVisualizerAnalyzer(
    private val preferencesStore: AdvancedAudioPreferencesStore? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _settings = MutableStateFlow(VisualizerSettings())
    val settings: StateFlow<VisualizerSettings> = _settings.asStateFlow()

    private val _frame = MutableStateFlow(VisualizerAnalysisFrame())
    val frame: StateFlow<VisualizerAnalysisFrame> = _frame.asStateFlow()

    private val observerCount = AtomicInteger(0)
    private var analysisJob: Job? = null

    // Lock-free ring buffer (power-of-two size for fast masking)
    private val ringLeft = FloatArray(RING_CAPACITY)
    private val ringRight = FloatArray(RING_CAPACITY)
    private val writeCursor = AtomicInteger(0)

    @Volatile
    private var currentSampleRateHz: Int = 48000

    @Volatile
    private var lastAudioFeedTimestampMs: Long = 0L

    // Pre-allocated FFT & smoothing scratch arrays (used only inside single analysis coroutine)
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val smoothedBins = FloatArray(MAX_SPECTRUM_BINS)
    private val heldPeaks = FloatArray(MAX_SPECTRUM_BINS)
    private val outMagnitudes = FloatArray(FFT_SIZE / 2)
    private val outWaveLeft = FloatArray(WAVEFORM_POINTS)
    private val outWaveRight = FloatArray(WAVEFORM_POINTS)

    private var smoothedPeakL = 0f
    private var smoothedPeakR = 0f
    private var smoothedRmsL = 0f
    private var smoothedRmsR = 0f

    init {
        preferencesStore?.let { store ->
            scope.launch {
                store.visualizerSettings.collect { loaded ->
                    _settings.value = loaded
                    syncTickerState()
                }
            }
        }
    }

    fun shouldCaptureAudio(): Boolean {
        return _settings.value.enabled && observerCount.get() > 0
    }

    fun registerUiObserver() {
        observerCount.incrementAndGet()
        syncTickerState()
    }

    fun unregisterUiObserver() {
        val next = observerCount.decrementAndGet()
        if (next <= 0) {
            observerCount.set(0)
        }
        syncTickerState()
    }

    fun updateSettings(transform: (VisualizerSettings) -> VisualizerSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        syncTickerState()
        preferencesStore?.let { store ->
            scope.launch { store.saveVisualizerSettings(updated) }
        }
    }

    fun setEnabled(enabled: Boolean) = updateSettings { it.copy(enabled = enabled) }
    fun setMode(mode: VisualizerMode) = updateSettings { it.copy(activeMode = mode) }
    fun applyThemePreset(preset: VisualizerThemePreset) = updateSettings {
        it.copy(
            themePreset = preset,
            customPrimaryArgb = preset.primaryColorArgb,
            customSecondaryArgb = preset.secondaryColorArgb,
        )
    }

    /**
     * Called directly on Media3 ExoPlayer audio sink thread.
     * Guaranteed zero allocations and returns immediately if visualizer is idle.
     */
    fun pushInterleavedSamples(
        interleavedSamples: DoubleArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int,
    ) {
        if (!shouldCaptureAudio() || frameCount <= 0 || channelCount <= 0) return
        if (sampleRateHz > 0) currentSampleRateHz = sampleRateHz

        var cursor = writeCursor.get()
        if (channelCount == 1) {
            for (f in 0 until frameCount) {
                val s = interleavedSamples[f].toFloat().coerceIn(-1f, 1f)
                val idx = cursor and RING_MASK
                ringLeft[idx] = s
                ringRight[idx] = s
                cursor++
            }
        } else {
            var base = 0
            for (f in 0 until frameCount) {
                val l = interleavedSamples[base].toFloat().coerceIn(-1f, 1f)
                val r = interleavedSamples[base + 1].toFloat().coerceIn(-1f, 1f)
                val idx = cursor and RING_MASK
                ringLeft[idx] = l
                ringRight[idx] = r
                cursor++
                base += channelCount
            }
        }
        writeCursor.lazySet(cursor)
        lastAudioFeedTimestampMs = System.currentTimeMillis()
    }

    fun clearSignal() {
        smoothedBins.fill(0f)
        heldPeaks.fill(0f)
        outMagnitudes.fill(0f)
        outWaveLeft.fill(0f)
        outWaveRight.fill(0f)
        smoothedPeakL = 0f
        smoothedPeakR = 0f
        smoothedRmsL = 0f
        smoothedRmsR = 0f
        _frame.value = VisualizerAnalysisFrame(sampleRateHz = currentSampleRateHz)
    }

    private fun syncTickerState() {
        val active = _settings.value.enabled && observerCount.get() > 0
        if (!active) {
            analysisJob?.cancel()
            analysisJob = null
            if (!_settings.value.enabled) {
                clearSignal()
            }
            return
        }
        if (analysisJob?.isActive == true) return
        analysisJob = scope.launch {
            while (isActive && _settings.value.enabled && observerCount.get() > 0) {
                val cfg = _settings.value
                val now = System.currentTimeMillis()
                val hasRecentAudio = (now - lastAudioFeedTimestampMs) <= 350L
                _frame.value = computeNextFrame(cfg, hasRecentAudio, now)
                val frameIntervalMs = (1000L / cfg.targetFps.coerceIn(15, 60)).coerceAtLeast(16L)
                delay(frameIntervalMs)
            }
        }
    }

    private fun computeNextFrame(
        cfg: VisualizerSettings,
        hasRecentAudio: Boolean,
        nowMs: Long,
    ): VisualizerAnalysisFrame {
        if (!hasRecentAudio) {
            val decay = 0.85f
            for (i in smoothedBins.indices) {
                smoothedBins[i] *= decay
                heldPeaks[i] = max(0f, heldPeaks[i] - cfg.peakFalloffSpeed)
            }
            smoothedPeakL *= decay
            smoothedPeakR *= decay
            smoothedRmsL *= decay
            smoothedRmsR *= decay
            for (i in outWaveLeft.indices) {
                outWaveLeft[i] *= decay
                outWaveRight[i] *= decay
            }
            return VisualizerAnalysisFrame(
                spectrumBins = smoothedBins.copyOf(cfg.barCount.coerceIn(16, MAX_SPECTRUM_BINS)),
                peakBins = heldPeaks.copyOf(cfg.barCount.coerceIn(16, MAX_SPECTRUM_BINS)),
                fftMagnitudes = outMagnitudes.copyOf(),
                waveformLeft = outWaveLeft.copyOf(),
                waveformRight = outWaveRight.copyOf(),
                peakLeft = smoothedPeakL,
                peakRight = smoothedPeakR,
                rmsLeft = smoothedRmsL,
                rmsRight = smoothedRmsR,
                sampleRateHz = currentSampleRateHz,
                hasLiveSignal = false,
                timestampMs = nowMs,
            )
        }

        val endCursor = writeCursor.get()
        val sr = currentSampleRateHz.coerceAtLeast(8000)

        var maxL = 0f
        var maxR = 0f
        var sumSqL = 0.0
        var sumSqR = 0.0

        val startPos = endCursor - FFT_SIZE
        for (i in 0 until FFT_SIZE) {
            val idx = (startPos + i) and RING_MASK
            val l = ringLeft[idx]
            val r = ringRight[idx]
            val absL = kotlin.math.abs(l)
            val absR = kotlin.math.abs(r)
            if (absL > maxL) maxL = absL
            if (absR > maxR) maxR = absR
            sumSqL += (l * l)
            sumSqR += (r * r)
            val mono = 0.5f * (l + r)
            fftReal[i] = mono * hannWindow[i]
            fftImag[i] = 0f
        }

        val waveStep = FFT_SIZE / WAVEFORM_POINTS
        for (i in 0 until WAVEFORM_POINTS) {
            val idx = (startPos + i * waveStep) and RING_MASK
            outWaveLeft[i] = ringLeft[idx]
            outWaveRight[i] = ringRight[idx]
        }

        val rmsL = sqrt(sumSqL / FFT_SIZE).toFloat().coerceIn(0f, 1f)
        val rmsR = sqrt(sumSqR / FFT_SIZE).toFloat().coerceIn(0f, 1f)
        val sens = cfg.sensitivity.coerceIn(0.3f, 3.0f)

        val alpha = cfg.smoothingFactor.coerceIn(0.1f, 0.92f)
        smoothedPeakL = max(maxL * sens, smoothedPeakL * alpha).coerceIn(0f, 1f)
        smoothedPeakR = max(maxR * sens, smoothedPeakR * alpha).coerceIn(0f, 1f)
        smoothedRmsL = ((smoothedRmsL * alpha) + (rmsL * sens * (1f - alpha))).coerceIn(0f, 1f)
        smoothedRmsR = ((smoothedRmsR * alpha) + (rmsR * sens * (1f - alpha))).coerceIn(0f, 1f)

        radix2Fft(fftReal, fftImag)

        val halfSize = FFT_SIZE / 2
        val normFactor = 2.0f / FFT_SIZE
        for (k in 0 until halfSize) {
            val mag = hypot(fftReal[k], fftImag[k]) * normFactor
            // Perceptual dB scale mapping [-70 dB .. 0 dB] -> [0..1]
            val db = 20.0f * kotlin.math.log10(max(mag, 1e-4f))
            val normalized = (((db + 64f) / 64f) * sens).coerceIn(0f, 1f)
            outMagnitudes[k] = normalized
        }

        val barCount = cfg.barCount.coerceIn(16, MAX_SPECTRUM_BINS)
        val minF = cfg.minFreqHz.coerceIn(20, 2000).toDouble()
        val nyquist = (sr / 2.0).coerceAtLeast(minF + 100.0)
        val maxF = min(cfg.maxFreqHz.toDouble(), nyquist).coerceAtLeast(minF + 100.0)

        for (b in 0 until barCount) {
            val t0 = b.toDouble() / barCount
            val t1 = (b + 1).toDouble() / barCount
            val fLow = minF * (maxF / minF).pow(t0)
            val fHigh = minF * (maxF / minF).pow(t1)
            val binLow = ((fLow * FFT_SIZE) / sr).toInt().coerceIn(1, halfSize - 1)
            val binHigh = ((fHigh * FFT_SIZE) / sr).toInt().coerceIn(binLow, halfSize - 1)
            var peakMag = 0f
            for (bin in binLow..binHigh) {
                if (outMagnitudes[bin] > peakMag) peakMag = outMagnitudes[bin]
            }
            val prev = smoothedBins[b]
            val nextVal = (prev * alpha) + (peakMag * (1f - alpha))
            smoothedBins[b] = nextVal.coerceIn(0f, 1f)
            heldPeaks[b] = if (nextVal >= heldPeaks[b]) {
                nextVal
            } else {
                max(nextVal, heldPeaks[b] - cfg.peakFalloffSpeed)
            }
        }

        var bassSum = 0f
        var bassCount = 0
        var midSum = 0f
        var midCount = 0
        var highSum = 0f
        var highCount = 0
        for (k in 1 until halfSize) {
            val freq = (k.toFloat() * sr) / FFT_SIZE
            when {
                freq <= 250f -> { bassSum += outMagnitudes[k]; bassCount++ }
                freq <= 4000f -> { midSum += outMagnitudes[k]; midCount++ }
                else -> { highSum += outMagnitudes[k]; highCount++ }
            }
        }

        return VisualizerAnalysisFrame(
            spectrumBins = smoothedBins.copyOf(barCount),
            peakBins = heldPeaks.copyOf(barCount),
            fftMagnitudes = outMagnitudes.copyOf(),
            waveformLeft = outWaveLeft.copyOf(),
            waveformRight = outWaveRight.copyOf(),
            peakLeft = smoothedPeakL,
            peakRight = smoothedPeakR,
            rmsLeft = smoothedRmsL,
            rmsRight = smoothedRmsR,
            bassEnergy = if (bassCount > 0) (bassSum / bassCount).coerceIn(0f, 1f) else 0f,
            midEnergy = if (midCount > 0) (midSum / midCount).coerceIn(0f, 1f) else 0f,
            highEnergy = if (highCount > 0) (highSum / highCount).coerceIn(0f, 1f) else 0f,
            sampleRateHz = sr,
            hasLiveSignal = true,
            timestampMs = nowMs,
        )
    }

    companion object {
        const val FFT_SIZE = 1024
        const val RING_CAPACITY = 4096
        private const val RING_MASK = RING_CAPACITY - 1
        private const val MAX_SPECTRUM_BINS = 96
        private const val WAVEFORM_POINTS = 256

        /**
         * In-place Cooley-Tukey Radix-2 FFT. [real] and [imag] lengths must be power of 2.
         */
        fun radix2Fft(real: FloatArray, imag: FloatArray) {
            val n = real.size
            if (n <= 1 || (n and (n - 1)) != 0) return

            // Bit-reversal permutation
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while ((j and bit) != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = real[i]
                    real[i] = real[j]
                    real[j] = tr
                    val ti = imag[i]
                    imag[i] = imag[j]
                    imag[j] = ti
                }
            }

            var len = 2
            while (len <= n) {
                val halfLen = len shr 1
                val angleStep = (-2.0 * PI / len)
                val wLenCos = cos(angleStep).toFloat()
                val wLenSin = sin(angleStep).toFloat()
                var i = 0
                while (i < n) {
                    var wCos = 1.0f
                    var wSin = 0.0f
                    for (k in 0 until halfLen) {
                        val evenIdx = i + k
                        val oddIdx = evenIdx + halfLen
                        val uR = real[evenIdx]
                        val uI = imag[evenIdx]
                        val vR = real[oddIdx] * wCos - imag[oddIdx] * wSin
                        val vI = real[oddIdx] * wSin + imag[oddIdx] * wCos
                        real[evenIdx] = uR + vR
                        imag[evenIdx] = uI + vI
                        real[oddIdx] = uR - vR
                        imag[oddIdx] = uI - vI
                        val nextCos = wCos * wLenCos - wSin * wLenSin
                        wSin = wCos * wLenSin + wSin * wLenCos
                        wCos = nextCos
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
