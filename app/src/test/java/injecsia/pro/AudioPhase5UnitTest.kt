package injecsia.pro

import injecsia.pro.audiophile.DitherProcessor
import injecsia.pro.audiophile.DsdAnalyzerAndDopPacketizer
import injecsia.pro.audiophile.HiResPlaybackController
import injecsia.pro.audiophile.ResamplerManager
import injecsia.pro.core.model.AudioFormatInfo
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.AudiophileOutputDeviceType
import injecsia.pro.core.model.DitherConfig
import injecsia.pro.core.model.DsdFormatType
import injecsia.pro.core.model.DsdRateTier
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.dsp.DspEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class AudioPhase5UnitTest {

    @Test
    fun `resampler preserves 1kHz sine wave from 44100 to 48000 and 48000 to 96000`() {
        val resampler = ResamplerManager()
        resampler.configure(
            inSampleRateHz = 44100,
            outSampleRateHz = 48000,
            channels = 2,
            algo = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE,
        )

        val inFrames = 4410
        val input = DoubleArray(inFrames * 2)
        for (i in 0 until inFrames) {
            val s = 0.5 * sin(2.0 * PI * 1000.0 * i / 44100.0)
            input[i * 2] = s
            input[i * 2 + 1] = s
        }

        val (out, outFrames) = resampler.process(input, inFrames)
        assertTrue("Expected ~4800 frames, got $outFrames", outFrames in 4780..4810)

        var rms = 0.0
        for (i in 100 until outFrames - 100) {
            val v = out[i * 2]
            assertTrue("Sample NaN or out of bounds: $v", !v.isNaN() && abs(v) <= 1.0)
            rms += v * v
        }
        rms = sqrt(rms / (outFrames - 200))
        val expectedRms = 0.5 / sqrt(2.0)
        assertEquals(expectedRms, rms, 0.04)

        // Check 48k -> 96k
        resampler.configure(
            inSampleRateHz = 48000,
            outSampleRateHz = 96000,
            channels = 1,
            algo = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE,
        )
        val in48 = DoubleArray(480) { i -> 0.4 * sin(2.0 * PI * 1000.0 * i / 48000.0) }
        val (_, out96Count) = resampler.process(in48, 480)
        assertTrue("Expected ~960 frames at 96k, got $out96Count", out96Count in 950..970)
    }

    @Test
    fun `resampler downsampling anti-aliasing attenuates ultrasonic 30kHz when going 96k to 44100`() {
        val resampler = ResamplerManager()
        resampler.configure(
            inSampleRateHz = 96000,
            outSampleRateHz = 44100,
            channels = 1,
            algo = ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE,
        )

        val inFrames = 4800
        val highFreqIn = DoubleArray(inFrames) { i -> 0.8 * sin(2.0 * PI * 30000.0 * i / 96000.0) }
        val (out, outFrames) = resampler.process(highFreqIn, inFrames)

        var peakAfterWarmup = 0.0
        for (i in 80 until outFrames) {
            val a = abs(out[i])
            if (a > peakAfterWarmup) peakAfterWarmup = a
        }
        assertTrue("30 kHz ultrasonic energy should be heavily attenuated (< 0.05), got $peakAfterWarmup", peakAfterWarmup < 0.05)
    }

    @Test
    fun `resampler linear mode preserves silence and exact channels`() {
        val resampler = ResamplerManager()
        resampler.configure(
            inSampleRateHz = 44100,
            outSampleRateHz = 88200,
            channels = 2,
            algo = ResamplerAlgorithm.LINEAR_INTERPOLATION,
        )
        val silence = DoubleArray(100 * 2)
        val (out, frames) = resampler.process(silence, 100)
        assertTrue(frames in 195..205)
        for (i in 0 until frames * 2) {
            assertEquals(0.0, out[i], 1e-12)
        }
    }

    @Test
    fun `dither only runs when reducing bit depth and is bypassed in bit perfect mode`() {
        val dither = DitherProcessor()
        val cfg = DitherConfig(
            enabled = true,
            tpdfEnabled = true,
            noiseShapingEnabled = true,
            outputBitDepth = OutputBitDepthOption.PCM_16,
        )
        assertFalse(dither.shouldApplyDither(cfg, 24, OutputBitDepthOption.PCM_16, bitPerfectActive = true))
        assertTrue(dither.shouldApplyDither(cfg, 24, OutputBitDepthOption.PCM_16, bitPerfectActive = false))
        assertFalse(dither.shouldApplyDither(cfg.copy(outputBitDepth = OutputBitDepthOption.PCM_24), 16, OutputBitDepthOption.PCM_24, bitPerfectActive = false))

        val samples = DoubleArray(64) { 0.250001 }
        dither.processFrames(samples, 32, 2, OutputBitDepthOption.PCM_16, tpdf = true, noiseShaping = true)
        samples.forEach { s ->
            assertTrue(abs(s) <= 1.0 && !s.isNaN())
            assertEquals(0.25, s, 0.002)
        }
    }

    @Test
    fun `dsd analyzer accurately parses DSF and DFF headers and marks playback blocked honestly`() {
        // Construct minimal valid 80-byte DSF header (DSD64, 2ch, 2822400 Hz, 2822400 samples = 1s)
        val dsf = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN)
        dsf.put("DSD ".toByteArray(Charsets.US_ASCII))
        dsf.putLong(28L)
        dsf.putLong(1000L)
        dsf.putLong(0L)
        // offset 28: fmt chunk
        dsf.put("fmt ".toByteArray(Charsets.US_ASCII))
        dsf.putLong(52L)
        dsf.putInt(1) // formatVersion
        dsf.putInt(0) // formatId DSD raw
        dsf.putInt(2) // channelType stereo
        dsf.putInt(2) // channelNum
        dsf.putInt(2_822_400) // samplingFreq
        dsf.putInt(1) // bitsPerSample
        dsf.putLong(2_822_400L) // sampleCount

        val dsfAnalysis = DsdAnalyzerAndDopPacketizer.analyzeBytes(dsf.array(), "track.dsf")
        assertTrue(dsfAnalysis.isDsdFile)
        assertEquals(DsdFormatType.DSF, dsfAnalysis.formatType)
        assertEquals(DsdRateTier.DSD64, dsfAnalysis.rateTier)
        assertEquals(2_822_400L, dsfAnalysis.dsdSampleRateHz)
        assertEquals(2, dsfAnalysis.channelCount)
        assertEquals(1000L, dsfAnalysis.durationMillis)
        assertTrue(dsfAnalysis.nativePlaybackStatus.contains("BLOCKED"))
        assertTrue(dsfAnalysis.dsdToPcmStatus.contains("BLOCKED"))

        // Construct minimal valid DFF (FRM8 + DSD + PROP + SND + FS + CHNL)
        val propPayload = ByteBuffer.allocate(4 + 16 + 14).order(ByteOrder.BIG_ENDIAN)
        propPayload.put("SND ".toByteArray(Charsets.US_ASCII))
        propPayload.put("FS  ".toByteArray(Charsets.US_ASCII))
        propPayload.putLong(4L)
        propPayload.putInt(5_644_800) // DSD128
        propPayload.put("CHNL".toByteArray(Charsets.US_ASCII))
        propPayload.putLong(2L)
        propPayload.putShort(2)

        val dff = ByteBuffer.allocate(16 + 12 + propPayload.capacity()).order(ByteOrder.BIG_ENDIAN)
        dff.put("FRM8".toByteArray(Charsets.US_ASCII))
        dff.putLong((16 + propPayload.capacity()).toLong())
        dff.put("DSD ".toByteArray(Charsets.US_ASCII))
        dff.put("PROP".toByteArray(Charsets.US_ASCII))
        dff.putLong(propPayload.capacity().toLong())
        dff.put(propPayload.array())

        val dffAnalysis = DsdAnalyzerAndDopPacketizer.analyzeBytes(dff.array(), "track.dff")
        assertTrue(dffAnalysis.isDsdFile)
        assertEquals(DsdFormatType.DFF_DSDIFF, dffAnalysis.formatType)
        assertEquals(DsdRateTier.DSD128, dffAnalysis.rateTier)
        assertEquals(5_644_800L, dffAnalysis.dsdSampleRateHz)
        assertEquals(2, dffAnalysis.channelCount)
        assertTrue(dffAnalysis.nativePlaybackStatus.contains("BLOCKED"))
    }

    @Test
    fun `dop packetizer writes alternating 0x05 and 0xFA markers into 24-in-32 PCM words`() {
        val left = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0x11, 0x22)
        val right = byteArrayOf(0xCC.toByte(), 0xDD.toByte(), 0x33, 0x44)
        val out = IntArray(4)

        val writtenFrames = DsdAnalyzerAndDopPacketizer.packDsdBytesToDop32BitPcm(
            leftDsdBytes = left,
            rightDsdBytes = right,
            pairCount = 2,
            outPcm32Samples = out,
        )
        assertEquals(2, writtenFrames)
        assertEquals(0x05AABB00, out[0])
        assertEquals(0x05CCDD00, out[1])
        assertEquals(0xFA112200.toInt(), out[2])
        assertEquals(0xFA334400.toInt(), out[3])
    }

    @Test
    fun `hiRes controller gates sample rates strictly by verified device capabilities`() {
        val controller = HiResPlaybackController()
        val dac = OutputDeviceInfo(
            deviceId = 7,
            deviceKey = "USB_AUDIO_DAC:test",
            deviceName = "Test USB DAC",
            deviceType = AudiophileOutputDeviceType.USB_AUDIO_DAC,
            isUsbDevice = true,
            supportedSampleRates = listOf(48000, 96000, 192000),
            supportedPcmEncodings = listOf(2, 21), // 16-bit & 24-bit
        )

        val rates = controller.availableSampleRatesForDevice(dac)
        assertEquals(listOf(48000, 96000, 192000), rates)

        val dither = DitherProcessor()
        // Request unlisted 384000 Hz manually -> must NOT blindly apply unverified 384000 Hz
        val plan = controller.resolveOutputPlan(
            sourceFormat = AudioFormatInfo(sampleRateHz = 44100, bitDepth = 24, channelCount = 2),
            activeDevice = dac,
            config = AudiophileConfiguration(
                hiResMode = HiResMode.MANUAL_OUTPUT_RATE,
                manualOutputSampleRateHz = 384000,
                resamplerMode = ResamplerMode.AUTOMATIC,
            ),
            bitPerfectActive = false,
            ditherProcessor = dither,
        )
        assertEquals(48000, plan.requestedSampleRateHz)

        // When Bit-Perfect active -> zero resampling, zero dithering, original rate
        val bpPlan = controller.resolveOutputPlan(
            sourceFormat = AudioFormatInfo(sampleRateHz = 96000, bitDepth = 24, channelCount = 2),
            activeDevice = dac,
            config = AudiophileConfiguration(
                hiResMode = HiResMode.MANUAL_OUTPUT_RATE,
                manualOutputSampleRateHz = 192000,
                resamplerMode = ResamplerMode.MANUAL_SAMPLE_RATE,
                ditherConfig = DitherConfig(enabled = true, outputBitDepth = OutputBitDepthOption.PCM_16),
                bitPerfectRequested = true,
            ),
            bitPerfectActive = true,
            ditherProcessor = dither,
        )
        assertEquals(96000, bpPlan.requestedSampleRateHz)
        assertFalse(bpPlan.resamplingWillRun)
        assertFalse(bpPlan.ditherWillRun)
    }

    @Test
    fun `dspEngine bit perfect lock bypasses all DSP stages without altering saved EQ configuration`() {
        val engine = DspEngine()
        engine.configureFormat(48000, 2, "PCM 16-bit", supported = true)
        val boostedEq = DspConfiguration(
            dspEnabled = true,
            bypassActive = false,
            graphicEqEnabled = true,
            graphicBandCount = GraphicBandCount.BAND_10,
            graphicBands = DspConfiguration.defaultGraphicBands(
                GraphicBandCount.BAND_10,
                List(10) { 6.0f },
            ),
        )
        engine.updateConfiguration(boostedEq)
        engine.setAudiophileBitPerfectLock(true)
        assertTrue(engine.isAudiophileBitPerfectLockActive())

        val input = DoubleArray(256) { i -> 0.25 * sin(2.0 * PI * 1000.0 * (i / 2) / 48000.0) }
        val expected = input.copyOf()
        engine.processNormalizedFrames(input, frameCount = 128, channelCount = 2)

        for (i in input.indices) {
            assertEquals(expected[i], input[i], 1e-12)
        }
        assertFalse(engine.getTelemetrySnapshot().isDspActuallyProcessing)
        assertEquals(6.0f, engine.getConfiguration().graphicBands.first().gainDb, 1e-4f)
    }
}
