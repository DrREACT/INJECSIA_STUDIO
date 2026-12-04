package injecsia.pro.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import injecsia.pro.advanced.visualizer.AudioVisualizerAnalyzer
import injecsia.pro.audiophile.DitherProcessor
import injecsia.pro.audiophile.ResamplerManager
import injecsia.pro.core.model.DitherConfig
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import java.nio.ByteBuffer

/**
 * Real-time Media3 PCM AudioProcessor bridged directly into ExoPlayer's DefaultAudioSink.
 * Coordinates:
 * 1. Direct zero-rounding ByteBuffer pass-through when Bit-Perfect lock is active & formats match
 * 2. Real-time 64-bit Biquad DSP chain ([DspEngine])
 * 3. Polyphase Windowed Sinc / Linear resampling ([ResamplerManager])
 * 4. TPDF Dither & Noise Shaping ([DitherProcessor]) when reducing bit depth
 * 5. Read-only zero-allocation tap to [AudioVisualizerAnalyzer] when Visualizer is active
 */
@OptIn(UnstableApi::class)
class InjecsiaMedia3AudioProcessor(
    private val dspEngine: DspEngine,
    private val resamplerManager: ResamplerManager = ResamplerManager(),
    private val ditherProcessor: DitherProcessor = DitherProcessor(),
    private val visualizerAnalyzer: AudioVisualizerAnalyzer? = null,
) : BaseAudioProcessor() {

    private var activeInputEncodingKind: DspEngine.PcmEncodingKind? = null
    private var activeOutputEncodingKind: DspEngine.PcmEncodingKind = DspEngine.PcmEncodingKind.PCM_16
    private var inBytesPerSample: Int = 2
    private var outBytesPerSample: Int = 2
    private var reusableScratch = DoubleArray(8192)

    @Volatile
    private var targetSampleRateHz: Int? = null

    @Volatile
    private var resamplerMode: ResamplerMode = ResamplerMode.AUTOMATIC

    @Volatile
    private var resamplerAlgorithm: ResamplerAlgorithm = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE

    @Volatile
    private var ditherConfig: DitherConfig = DitherConfig()

    @Volatile
    private var bitPerfectLock: Boolean = false

    fun updateAudiophileOutputSettings(
        targetSampleRateHz: Int?,
        resamplerMode: ResamplerMode,
        resamplerAlgorithm: ResamplerAlgorithm,
        ditherConfig: DitherConfig,
        bitPerfectLock: Boolean,
    ) {
        this.targetSampleRateHz = targetSampleRateHz
        this.resamplerMode = resamplerMode
        this.resamplerAlgorithm = resamplerAlgorithm
        this.ditherConfig = ditherConfig
        this.bitPerfectLock = bitPerfectLock
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val inKind = toEncodingKind(inputAudioFormat.encoding)
        val sr = inputAudioFormat.sampleRate
        val ch = inputAudioFormat.channelCount

        if (inKind == null || sr <= 0 || ch <= 0 || ch > BiquadFilter.MAX_CHANNELS) {
            activeInputEncodingKind = null
            dspEngine.configureFormat(
                sampleRateHz = sr.coerceAtLeast(44100),
                channelCount = ch.coerceIn(1, 2),
                encodingLabel = "Unsupported / Non-PCM (encoding=${inputAudioFormat.encoding})",
                supported = false,
            )
            return AudioFormat.NOT_SET
        }

        activeInputEncodingKind = inKind
        inBytesPerSample = bytesPerSampleFor(inKind)

        val locked = bitPerfectLock || dspEngine.isAudiophileBitPerfectLockActive()
        val effectiveOutRate = if (locked || resamplerMode == ResamplerMode.DISABLED || resamplerMode == ResamplerMode.NATIVE_SOURCE_RATE) {
            sr
        } else {
            val req = targetSampleRateHz
            if (req != null && req > 0) req else sr
        }

        val outOpt = if (locked) OutputBitDepthOption.AUTO_FOLLOW_STREAM else ditherConfig.outputBitDepth
        val effectiveOutEncoding = when (outOpt) {
            OutputBitDepthOption.AUTO_FOLLOW_STREAM -> inputAudioFormat.encoding
            OutputBitDepthOption.PCM_16 -> C.ENCODING_PCM_16BIT
            OutputBitDepthOption.PCM_24 -> C.ENCODING_PCM_24BIT
            OutputBitDepthOption.PCM_32 -> C.ENCODING_PCM_32BIT
            OutputBitDepthOption.PCM_FLOAT -> C.ENCODING_PCM_FLOAT
        }

        activeOutputEncodingKind = toEncodingKind(effectiveOutEncoding) ?: inKind
        outBytesPerSample = bytesPerSampleFor(activeOutputEncodingKind)

        dspEngine.configureFormat(
            sampleRateHz = sr,
            channelCount = ch,
            encodingLabel = labelFor(inKind),
            supported = true,
        )
        resamplerManager.configure(
            inSampleRateHz = sr,
            outSampleRateHz = effectiveOutRate,
            channels = ch,
            algo = resamplerAlgorithm,
        )
        ditherProcessor.reset()

        return if (effectiveOutRate == sr && effectiveOutEncoding == inputAudioFormat.encoding) {
            inputAudioFormat
        } else {
            AudioFormat(effectiveOutRate, ch, effectiveOutEncoding)
        }
    }

    override fun isActive(): Boolean {
        return super.isActive() && activeInputEncodingKind != null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val inKind = activeInputEncodingKind ?: return
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        val totalInSamples = remaining / inBytesPerSample
        val inFrames = totalInSamples / ch
        val locked = bitPerfectLock || dspEngine.isAudiophileBitPerfectLockActive()
        val sameFormat = (outputAudioFormat.sampleRate == inputAudioFormat.sampleRate &&
            outputAudioFormat.encoding == inputAudioFormat.encoding &&
            outputAudioFormat.channelCount == inputAudioFormat.channelCount)

        // Direct bit-exact digital copy when Bit-Perfect lock is active & format is identical
        if (locked && sameFormat) {
            if (inFrames > 0 && visualizerAnalyzer?.shouldCaptureAudio() == true) {
                if (reusableScratch.size < totalInSamples) {
                    reusableScratch = DoubleArray(totalInSamples * 2)
                }
                decodeToNormalized(
                    input = inputBuffer.duplicate(),
                    totalSamples = totalInSamples,
                    encoding = inKind,
                    dest = reusableScratch,
                )
                visualizerAnalyzer.pushInterleavedSamples(
                    interleavedSamples = reusableScratch,
                    frameCount = inFrames,
                    channelCount = ch,
                    sampleRateHz = inputAudioFormat.sampleRate,
                )
            }
            val outputBuffer = replaceOutputBuffer(remaining)
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        if (inFrames <= 0) return

        if (reusableScratch.size < totalInSamples) {
            reusableScratch = DoubleArray(totalInSamples * 2)
        }

        decodeToNormalized(
            input = inputBuffer,
            totalSamples = totalInSamples,
            encoding = inKind,
            dest = reusableScratch,
        )

        // 1) Real-time DSP stage (automatically bypassed inside DspEngine if bypass or Bit-Perfect lock is active)
        dspEngine.processNormalizedFrames(
            interleavedSamples = reusableScratch,
            frameCount = inFrames,
            channelCount = ch,
        )

        // 2) Resampler stage (only when target rate differs and not locked)
        val (processedSamples, outFrames) = if (!locked && resamplerManager.isConversionNeeded()) {
            resamplerManager.process(reusableScratch, inFrames)
        } else {
            reusableScratch to inFrames
        }

        if (outFrames <= 0) return

        // Tap processed PCM to Visualizer ONLY when Visualizer is actively observed
        if (visualizerAnalyzer?.shouldCaptureAudio() == true) {
            visualizerAnalyzer.pushInterleavedSamples(
                interleavedSamples = processedSamples,
                frameCount = outFrames,
                channelCount = ch,
                sampleRateHz = outputAudioFormat.sampleRate.takeIf { it > 0 } ?: inputAudioFormat.sampleRate,
            )
        }

        // 3) Dither stage (only when reducing bit depth and never in Bit-Perfect lock)
        val inBits = bitDepthFor(inKind)
        val targetOpt = ditherConfig.outputBitDepth
        if (!locked && ditherProcessor.shouldApplyDither(
                config = ditherConfig,
                sourceBitDepth = inBits,
                targetBitDepthOption = targetOpt,
                bitPerfectActive = false,
            )
        ) {
            ditherProcessor.processFrames(
                interleaved = processedSamples,
                frameCount = outFrames,
                channelCount = ch,
                targetBitDepthOption = targetOpt,
                tpdf = ditherConfig.tpdfEnabled,
                noiseShaping = ditherConfig.noiseShapingEnabled,
            )
        }

        val totalOutSamples = outFrames * ch
        val outByteCount = totalOutSamples * outBytesPerSample
        val outputBuffer = replaceOutputBuffer(outByteCount)
        encodeFromNormalized(
            source = processedSamples,
            totalSamples = totalOutSamples,
            encoding = activeOutputEncodingKind,
            output = outputBuffer,
        )
        outputBuffer.flip()
    }

    override fun onFlush() {
        dspEngine.resetBuffers()
        resamplerManager.reset()
        ditherProcessor.reset()
    }

    override fun onReset() {
        activeInputEncodingKind = null
        dspEngine.resetBuffers()
        resamplerManager.reset()
        ditherProcessor.reset()
    }

    private fun decodeToNormalized(
        input: ByteBuffer,
        totalSamples: Int,
        encoding: DspEngine.PcmEncodingKind,
        dest: DoubleArray,
    ) {
        when (encoding) {
            DspEngine.PcmEncodingKind.PCM_16 -> {
                for (i in 0 until totalSamples) {
                    dest[i] = input.getShort().toDouble() / 32768.0
                }
            }
            DspEngine.PcmEncodingKind.PCM_24 -> {
                for (i in 0 until totalSamples) {
                    val b0 = input.get().toInt() and 0xFF
                    val b1 = input.get().toInt() and 0xFF
                    val b2 = input.get().toInt()
                    val int24 = (b2 shl 16) or (b1 shl 8) or b0
                    dest[i] = int24.toDouble() / 8388608.0
                }
            }
            DspEngine.PcmEncodingKind.PCM_32 -> {
                for (i in 0 until totalSamples) {
                    dest[i] = input.getInt().toDouble() / 2147483648.0
                }
            }
            DspEngine.PcmEncodingKind.PCM_FLOAT -> {
                for (i in 0 until totalSamples) {
                    dest[i] = input.getFloat().toDouble()
                }
            }
        }
    }

    private fun encodeFromNormalized(
        source: DoubleArray,
        totalSamples: Int,
        encoding: DspEngine.PcmEncodingKind,
        output: ByteBuffer,
    ) {
        when (encoding) {
            DspEngine.PcmEncodingKind.PCM_16 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (source[i] * 32767.0).toInt().coerceIn(-32768, 32767)
                    output.putShort(scaled.toShort())
                }
            }
            DspEngine.PcmEncodingKind.PCM_24 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (source[i] * 8388607.0).toInt().coerceIn(-8388608, 8388607)
                    output.put((scaled and 0xFF).toByte())
                    output.put(((scaled ushr 8) and 0xFF).toByte())
                    output.put(((scaled ushr 16) and 0xFF).toByte())
                }
            }
            DspEngine.PcmEncodingKind.PCM_32 -> {
                for (i in 0 until totalSamples) {
                    val scaled = (source[i] * 2147483647.0).toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                    output.putInt(scaled.toInt())
                }
            }
            DspEngine.PcmEncodingKind.PCM_FLOAT -> {
                for (i in 0 until totalSamples) {
                    output.putFloat(source[i].toFloat().coerceIn(-1.0f, 1.0f))
                }
            }
        }
    }

    private fun toEncodingKind(encoding: Int): DspEngine.PcmEncodingKind? = when (encoding) {
        C.ENCODING_PCM_16BIT -> DspEngine.PcmEncodingKind.PCM_16
        C.ENCODING_PCM_24BIT -> DspEngine.PcmEncodingKind.PCM_24
        C.ENCODING_PCM_32BIT -> DspEngine.PcmEncodingKind.PCM_32
        C.ENCODING_PCM_FLOAT -> DspEngine.PcmEncodingKind.PCM_FLOAT
        else -> null
    }

    private fun bytesPerSampleFor(kind: DspEngine.PcmEncodingKind): Int = when (kind) {
        DspEngine.PcmEncodingKind.PCM_16 -> 2
        DspEngine.PcmEncodingKind.PCM_24 -> 3
        DspEngine.PcmEncodingKind.PCM_32,
        DspEngine.PcmEncodingKind.PCM_FLOAT -> 4
    }

    private fun bitDepthFor(kind: DspEngine.PcmEncodingKind): Int = when (kind) {
        DspEngine.PcmEncodingKind.PCM_16 -> 16
        DspEngine.PcmEncodingKind.PCM_24 -> 24
        DspEngine.PcmEncodingKind.PCM_32,
        DspEngine.PcmEncodingKind.PCM_FLOAT -> 32
    }

    private fun labelFor(kind: DspEngine.PcmEncodingKind): String = when (kind) {
        DspEngine.PcmEncodingKind.PCM_16 -> "PCM 16-bit"
        DspEngine.PcmEncodingKind.PCM_24 -> "PCM 24-bit"
        DspEngine.PcmEncodingKind.PCM_32 -> "PCM 32-bit Int"
        DspEngine.PcmEncodingKind.PCM_FLOAT -> "PCM 32-bit Float"
    }
}
