package injecsia.pro

import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.BitPerfectCompatibilityStatus
import injecsia.pro.core.model.ChannelControlState
import injecsia.pro.core.model.CompressorState
import injecsia.pro.core.model.DedicatedFiltersState
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.FilterSlope
import injecsia.pro.core.model.FilterStageConfig
import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.LimiterState
import injecsia.pro.core.model.ParametricEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import injecsia.pro.core.model.PreampGainState
import injecsia.pro.core.model.SoftClipperState
import injecsia.pro.core.model.TonalControlState
import injecsia.pro.dsp.BiquadFilter
import injecsia.pro.dsp.DspBuiltInCatalog
import injecsia.pro.dsp.DspEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Comprehensive Phase 4 DSP Unit & Synthetic Signal Verification Suite.
 * Tests real PCM sample modification, Biquad frequency responses, all 8 PEQ types,
 * Graphic EQ 10/15/20/31 bands, Nyquist guards, Tonal, Channel M/S & Haas Mono-to-Stereo,
 * Dynamics (Compressor/Limiter/Soft Clipper), 44.1/48/96/192 kHz, Mono/Stereo,
 * PCM 16/24/32/Float byte buffers, 15 built-in presets, serialization, and CPU latency benchmarks.
 */
class AudioPhase4UnitTest {

    private fun generateSineStereo(
        freqHz: Double,
        sampleRateHz: Int,
        frameCount: Int,
        amplitude: Double = 0.25,
    ): DoubleArray {
        val out = DoubleArray(frameCount * 2)
        val omega = 2.0 * PI * freqHz / sampleRateHz.toDouble()
        for (i in 0 until frameCount) {
            val s = amplitude * sin(omega * i)
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun generateSineMono(
        freqHz: Double,
        sampleRateHz: Int,
        frameCount: Int,
        amplitude: Double = 0.25,
    ): DoubleArray {
        val out = DoubleArray(frameCount)
        val omega = 2.0 * PI * freqHz / sampleRateHz.toDouble()
        for (i in 0 until frameCount) {
            out[i] = amplitude * sin(omega * i)
        }
        return out
    }

    private fun generateLogSweepStereo(
        fStart: Double,
        fEnd: Double,
        sampleRateHz: Int,
        frameCount: Int,
        amplitude: Double = 0.25,
    ): DoubleArray {
        val out = DoubleArray(frameCount * 2)
        val duration = frameCount.toDouble() / sampleRateHz.toDouble()
        val k = ln(fEnd / fStart)
        for (i in 0 until frameCount) {
            val t = i.toDouble() / sampleRateHz.toDouble()
            val phase = 2.0 * PI * fStart * duration / k * (kotlin.math.exp(k * t / duration) - 1.0)
            val s = amplitude * sin(phase)
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun generateWhiteNoiseStereo(frameCount: Int, amplitude: Double = 0.2): DoubleArray {
        val rng = Random(42)
        return DoubleArray(frameCount * 2) { (rng.nextDouble() * 2.0 - 1.0) * amplitude }
    }

    private fun generatePinkNoiseStereo(frameCount: Int, amplitude: Double = 0.2): DoubleArray {
        // Voss-McCartney / Paul Kellet pink filter
        val rng = Random(1337)
        val out = DoubleArray(frameCount * 2)
        var b0 = 0.0
        var b1 = 0.0
        var b2 = 0.0
        var b3 = 0.0
        var b4 = 0.0
        var b5 = 0.0
        var b6 = 0.0
        for (i in 0 until frameCount) {
            val white = rng.nextDouble() * 2.0 - 1.0
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11 * amplitude
            b6 = white * 0.115926
            out[i * 2] = pink.coerceIn(-1.0, 1.0)
            out[i * 2 + 1] = out[i * 2]
        }
        return out
    }

    private fun generateImpulseStereo(frameCount: Int, impulseIndex: Int = 64, amplitude: Double = 0.8): DoubleArray {
        val out = DoubleArray(frameCount * 2)
        out[impulseIndex * 2] = amplitude
        out[impulseIndex * 2 + 1] = amplitude
        return out
    }

    private fun rmsDbChannel(
        interleaved: DoubleArray,
        channelCount: Int,
        channel: Int,
        startFrame: Int = 0,
    ): Double {
        val totalFrames = interleaved.size / channelCount
        var sumSq = 0.0
        var count = 0
        for (f in startFrame until totalFrames) {
            val s = interleaved[f * channelCount + channel]
            sumSq += s * s
            count++
        }
        val rms = sqrt(sumSq / count.coerceAtLeast(1))
        return 20.0 * log10(rms.coerceAtLeast(1e-12))
    }

    private fun newConfiguredEngine(
        config: DspConfiguration,
        sampleRateHz: Int = 48000,
        channelCount: Int = 2,
    ): DspEngine {
        return DspEngine().apply {
            updateConfiguration(config)
            configureFormat(sampleRateHz, channelCount, "PCM 32-bit float (Test)", true)
        }
    }

    @Test
    fun `digital silence remains exact zero across full DSP chain`() {
        val config = DspConfiguration(
            dspEnabled = true,
            graphicEqEnabled = true,
            graphicBands = DspConfiguration.defaultGraphicBands(
                GraphicBandCount.BAND_10,
                listOf(6f, 4f, -3f, 2f, 5f, -6f, 4f, 3f, 2f, 1f),
            ),
            parametricEqEnabled = true,
            parametricBands = listOf(
                ParametricEqBand(1L, 1000f, 6f, 1.5f, PeqFilterType.PEAKING),
            ),
            tonal = TonalControlState(enabled = true, bassBoostDb = 5f, trebleBoostDb = 4f),
            compressor = CompressorState(enabled = true),
            limiter = LimiterState(enabled = true),
        )
        val engine = newConfiguredEngine(config, 48000, 2)
        val silence = DoubleArray(4096 * 2)
        engine.processNormalizedFrames(silence, 4096, 2)
        for (s in silence) {
            assertEquals(0.0, s, 1e-12)
        }
    }

    @Test
    fun `graphic eq boosts and cuts 1kHz sine accurately across 10 15 20 and 31 bands`() {
        val sr = 48000
        val frames = 16384
        val baselineRms = rmsDbChannel(generateSineStereo(1000.0, sr, frames, 0.1), 2, 0, startFrame = 4096)

        for (bandMode in GraphicBandCount.entries) {
            val bands = DspConfiguration.defaultGraphicBands(bandMode).map { band ->
                if (abs(band.frequencyHz - 1000f) <= 130f) band.copy(gainDb = 10f) else band
            }
            val cfg = DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = true,
                graphicBandCount = bandMode,
                graphicBands = bands,
                preamp = PreampGainState(autoGainCompensation = false),
                limiter = LimiterState(enabled = false),
            )
            val engine = newConfiguredEngine(cfg, sr, 2)
            val buf = generateSineStereo(1000.0, sr, frames, 0.1)
            engine.processNormalizedFrames(buf, frames, 2)
            val boostedRms = rmsDbChannel(buf, 2, 0, startFrame = 4096)
            val deltaDb = boostedRms - baselineRms
            assertTrue("Expected significant +dB boost for $bandMode, got $deltaDb", deltaDb > 6.5)
        }

        // Negative cut check at 1kHz on 10-band
        val cutBands = DspConfiguration.defaultGraphicBands(GraphicBandCount.BAND_10).map { band ->
            if (band.frequencyHz == 1000f) band.copy(gainDb = -10f) else band
        }
        val cutEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = true,
                graphicBandCount = GraphicBandCount.BAND_10,
                graphicBands = cutBands,
                preamp = PreampGainState(autoGainCompensation = false),
            ),
            sr,
            2,
        )
        val cutBuf = generateSineStereo(1000.0, sr, frames, 0.1)
        cutEngine.processNormalizedFrames(cutBuf, frames, 2)
        val cutRms = rmsDbChannel(cutBuf, 2, 0, startFrame = 4096)
        assertTrue("Expected deep -10dB cut, got ${cutRms - baselineRms}", (cutRms - baselineRms) < -7.5)
    }

    @Test
    fun `nyquist guard skips high frequency filters safely at lower sample rates`() {
        // 32 kHz Nyquist = 16 kHz -> 16 kHz & 20 kHz graphic bands and 20.5 kHz ultrasonic must skip safely without NaN
        val bands31 = DspConfiguration.defaultGraphicBands(
            GraphicBandCount.BAND_31,
            List(31) { 6f },
        )
        val cfg = DspConfiguration(
            dspEnabled = true,
            graphicEqEnabled = true,
            graphicBandCount = GraphicBandCount.BAND_31,
            graphicBands = bands31,
            filters = DedicatedFiltersState(
                ultrasonic = FilterStageConfig(enabled = true, frequencyHz = 20500f, slope = FilterSlope.DB_24),
            ),
        )
        val engine = newConfiguredEngine(cfg, sampleRateHz = 32000, channelCount = 2)
        val sweep = generateLogSweepStereo(30.0, 14000.0, 32000, 8192, 0.2)
        engine.processNormalizedFrames(sweep, 8192, 2)

        assertTrue(sweep.all { it.isFinite() })
        val telemetry = engine.getTelemetrySnapshot()
        assertTrue("Expected skipped above Nyquist count > 0, got ${telemetry.skippedAboveNyquistCount}", telemetry.skippedAboveNyquistCount >= 2)
    }

    @Test
    fun `all 8 parametric eq filter types and channel isolation behave truthfully`() {
        val sr = 48000
        val frames = 16384
        val start = 4096

        // 1. PEAKING (+8dB at 1kHz) on LEFT ONLY — Right must stay near baseline
        val peqLeftOnly = ParametricEqBand(
            id = 1L,
            frequencyHz = 1000f,
            gainDb = 8f,
            qFactor = 2.0f,
            filterType = PeqFilterType.PEAKING,
            enabled = true,
            channelTarget = PeqChannelTarget.LEFT,
        )
        val baseBuf = generateSineStereo(1000.0, sr, frames, 0.1)
        val baseDb = rmsDbChannel(baseBuf, 2, 0, start)

        val engineLeft = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(peqLeftOnly),
                preamp = PreampGainState(autoGainCompensation = false),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val leftTest = baseBuf.copyOf()
        engineLeft.processNormalizedFrames(leftTest, frames, 2)
        val leftDb = rmsDbChannel(leftTest, 2, 0, start)
        val rightDb = rmsDbChannel(leftTest, 2, 1, start)
        assertTrue("Left PEQ peaking boost expected >+6dB, got ${leftDb - baseDb}", (leftDb - baseDb) > 6.0)
        assertEquals("Right channel should remain untouched", baseDb, rightDb, 0.15)

        // 2. NOTCH at 1kHz attenuates 1kHz deeply
        val notchEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(
                    ParametricEqBand(2L, 1000f, 0f, 4.0f, PeqFilterType.NOTCH),
                ),
            ),
            sr,
            2,
        )
        val notchBuf = baseBuf.copyOf()
        notchEngine.processNormalizedFrames(notchBuf, frames, 2)
        assertTrue((rmsDbChannel(notchBuf, 2, 0, start) - baseDb) < -18.0)

        // 3. LOW_SHELF boosts 80Hz, HIGH_SHELF boosts 10kHz, LOW_PASS cuts 10kHz, HIGH_PASS cuts 80Hz, BAND_PASS passes 1kHz
        val shelfLowEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(3L, 150f, 8f, 0.707f, PeqFilterType.LOW_SHELF)),
                preamp = PreampGainState(autoGainCompensation = false),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val lowSine = generateSineStereo(60.0, sr, frames, 0.1)
        val lowBaseDb = rmsDbChannel(lowSine, 2, 0, start)
        shelfLowEngine.processNormalizedFrames(lowSine, frames, 2)
        assertTrue((rmsDbChannel(lowSine, 2, 0, start) - lowBaseDb) > 6.0)

        val shelfHighEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(4L, 5000f, 8f, 0.707f, PeqFilterType.HIGH_SHELF)),
                preamp = PreampGainState(autoGainCompensation = false),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val highSine = generateSineStereo(12000.0, sr, frames, 0.1)
        val highBaseDb = rmsDbChannel(highSine, 2, 0, start)
        shelfHighEngine.processNormalizedFrames(highSine, frames, 2)
        assertTrue((rmsDbChannel(highSine, 2, 0, start) - highBaseDb) > 5.5)

        val lpfEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(5L, 1000f, 0f, 0.707f, PeqFilterType.LOW_PASS)),
            ),
            sr,
            2,
        )
        val lpfHigh = generateSineStereo(10000.0, sr, frames, 0.2)
        val lpfBase = rmsDbChannel(lpfHigh, 2, 0, start)
        lpfEngine.processNormalizedFrames(lpfHigh, frames, 2)
        assertTrue((rmsDbChannel(lpfHigh, 2, 0, start) - lpfBase) < -25.0)

        val hpfEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(6L, 1000f, 0f, 0.707f, PeqFilterType.HIGH_PASS)),
            ),
            sr,
            2,
        )
        val hpfLow = generateSineStereo(80.0, sr, frames, 0.2)
        val hpfBase = rmsDbChannel(hpfLow, 2, 0, start)
        hpfEngine.processNormalizedFrames(hpfLow, frames, 2)
        assertTrue((rmsDbChannel(hpfLow, 2, 0, start) - hpfBase) < -25.0)

        val bpfEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(7L, 1000f, 0f, 2.0f, PeqFilterType.BAND_PASS)),
            ),
            sr,
            2,
        )
        val bpfPass = generateSineStereo(1000.0, sr, frames, 0.2)
        val bpfStop = generateSineStereo(80.0, sr, frames, 0.2)
        bpfEngine.processNormalizedFrames(bpfPass, frames, 2)
        bpfEngine.processNormalizedFrames(bpfStop, frames, 2)
        assertTrue(rmsDbChannel(bpfPass, 2, 0, start) > rmsDbChannel(bpfStop, 2, 0, start) + 15.0)

        // 4. ALL_PASS maintains ~0dB steady-state magnitude while modifying phase/impulse shape
        val apEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                parametricEqEnabled = true,
                parametricBands = listOf(ParametricEqBand(8L, 1000f, 0f, 1.0f, PeqFilterType.ALL_PASS)),
            ),
            sr,
            2,
        )
        val apSine = baseBuf.copyOf()
        apEngine.processNormalizedFrames(apSine, frames, 2)
        assertEquals(baseDb, rmsDbChannel(apSine, 2, 0, start), 0.2)

        val impulseOrig = generateImpulseStereo(1024)
        val impulseAp = impulseOrig.copyOf()
        apEngine.resetBuffers()
        apEngine.processNormalizedFrames(impulseAp, 1024, 2)
        // Impulse peak disperses across subsequent samples -> phase shift occurred
        assertTrue(abs(impulseAp[64 * 2] - impulseOrig[64 * 2]) > 0.05)
        assertTrue(abs(impulseAp[65 * 2]) > 0.05)
    }

    @Test
    fun `tonal control dedicated filters and bypass toggle affect white and pink noise genuinely`() {
        val sr = 48000
        val frames = 16384
        val white = generateWhiteNoiseStereo(frames, 0.15)
        val pink = generatePinkNoiseStereo(frames, 0.15)

        val tonalEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                tonal = TonalControlState(enabled = true, bassBoostDb = 6f, trebleBoostDb = 6f, loudnessCompensationEnabled = true),
                preamp = PreampGainState(autoGainCompensation = false),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val bassSine = generateSineStereo(70.0, sr, frames, 0.1)
        val baseBass = rmsDbChannel(bassSine, 2, 0, 4096)
        tonalEngine.processNormalizedFrames(bassSine, frames, 2)
        assertTrue((rmsDbChannel(bassSine, 2, 0, 4096) - baseBass) > 5.0)

        // Dedicated Filters (24 dB/oct Subsonic & LPF)
        val filterEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                filters = DedicatedFiltersState(
                    subsonic = FilterStageConfig(enabled = true, frequencyHz = 45f, slope = FilterSlope.DB_24),
                    lowPass = FilterStageConfig(enabled = true, frequencyHz = 3000f, slope = FilterSlope.DB_24),
                ),
            ),
            sr,
            2,
        )
        val whiteProcessed = white.copyOf()
        val pinkProcessed = pink.copyOf()
        filterEngine.processNormalizedFrames(whiteProcessed, frames, 2)
        filterEngine.processNormalizedFrames(pinkProcessed, frames, 2)
        assertTrue(rmsDbChannel(whiteProcessed, 2, 0, 4096) < rmsDbChannel(white, 2, 0, 4096) - 3.0)
        assertTrue(rmsDbChannel(pinkProcessed, 2, 0, 4096) < rmsDbChannel(pink, 2, 0, 4096) - 1.5)

        // Instant Bypass comparison restores bit-identical signal
        filterEngine.updateConfiguration(filterEngine.getConfiguration().copy(bypassActive = true))
        val bypassBuf = white.copyOf()
        filterEngine.processNormalizedFrames(bypassBuf, frames, 2)
        assertEquals(white[1200], bypassBuf[1200], 1e-12)
        assertEquals(BitPerfectCompatibilityStatus.UNKNOWN_NOT_VERIFIED, filterEngine.getTelemetrySnapshot().bitPerfectStatus)
    }

    @Test
    fun `channel control performs real balance swap phase invert m-s width and haas mono to stereo`() {
        val sr = 48000
        val frames = 8192

        // 1. Balance -1.0 silences Right channel
        val balEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                channel = ChannelControlState(enabled = true, balance = -1.0f),
            ),
            sr,
            2,
        )
        val balBuf = generateSineStereo(440.0, sr, frames, 0.25)
        balEngine.processNormalizedFrames(balBuf, frames, 2)
        assertTrue(rmsDbChannel(balBuf, 2, 1, 2048) < -80.0)
        assertTrue(rmsDbChannel(balBuf, 2, 0, 2048) > -20.0)

        // 2. Phase Invert Left makes L = -R for identical stereo input
        val invEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                channel = ChannelControlState(enabled = true, invertLeftPhase = true),
            ),
            sr,
            2,
        )
        val invBuf = generateSineStereo(440.0, sr, frames, 0.25)
        invEngine.processNormalizedFrames(invBuf, frames, 2)
        assertEquals(-invBuf[4001], invBuf[4000], 1e-6)

        // 3. Stereo Width = 0 collapses L/R difference to Mono even with distinct L & R channels
        val widthZeroEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                channel = ChannelControlState(enabled = true, stereoWidth = 0.0f),
            ),
            sr,
            2,
        )
        val stereoDistinct = DoubleArray(frames * 2)
        for (i in 0 until frames) {
            stereoDistinct[i * 2] = 0.3 * sin(2.0 * PI * 300.0 * i / sr)
            stereoDistinct[i * 2 + 1] = 0.3 * sin(2.0 * PI * 900.0 * i / sr)
        }
        widthZeroEngine.processNormalizedFrames(stereoDistinct, frames, 2)
        assertEquals(stereoDistinct[5000], stereoDistinct[5001], 1e-6)

        // 4. Mono-to-Stereo uses real Haas + All-Pass decorrelation (L != R)
        val m2sEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                channel = ChannelControlState(enabled = true, monoToStereo = true),
            ),
            sr,
            2,
        )
        val monoInStereo = generateLogSweepStereo(200.0, 4000.0, sr, frames, 0.2)
        m2sEngine.processNormalizedFrames(monoInStereo, frames, 2)
        var diffSum = 0.0
        for (i in 2048 until frames) {
            diffSum += abs(monoInStereo[i * 2] - monoInStereo[i * 2 + 1])
        }
        assertTrue("Expected real L-R decorrelation energy > 0, got $diffSum", diffSum > 5.0)
    }

    @Test
    fun `dynamics compressor limiter and soft clipper protect headroom distinctly`() {
        val sr = 48000
        val frames = 16384

        // High amplitude sine (-1 dBFS ~ 0.891) boosted by preamp +6 dB
        val hotSine = generateSineStereo(500.0, sr, frames, 0.85)
        val limEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                preamp = PreampGainState(preampDb = 6f, autoGainCompensation = false),
                limiter = LimiterState(enabled = true, thresholdDb = -2.0f, ceilingDb = -0.5f, clippingProtectionEnabled = true),
            ),
            sr,
            2,
        )
        val limBuf = hotSine.copyOf()
        limEngine.processNormalizedFrames(limBuf, frames, 2)
        val ceilingLin = BiquadFilter.dbToLinear(-0.5)
        val maxSample = limBuf.maxOf { abs(it) }
        assertTrue("Limiter ceiling violated: $maxSample > $ceilingLin", maxSample <= ceilingLin + 1e-5)

        // Compressor reduces dynamic peak relative to un-compressed path
        val compEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                compressor = CompressorState(enabled = true, thresholdDb = -20f, ratio = 6.0f, attackMs = 2f, releaseMs = 80f, makeupGainDb = 0f),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val compBuf = generateSineStereo(500.0, sr, frames, 0.6)
        val origRms = rmsDbChannel(compBuf, 2, 0, 4096)
        compEngine.processNormalizedFrames(compBuf, frames, 2)
        val compRms = rmsDbChannel(compBuf, 2, 0, 4096)
        assertTrue("Compressor should attenuate high signal: $compRms vs $origRms", compRms < origRms - 5.0)

        // Soft Clipper behaves distinctly from linear clipping and Limiter
        val clipperEngine = newConfiguredEngine(
            DspConfiguration(
                dspEnabled = true,
                graphicEqEnabled = false,
                softClipper = SoftClipperState(enabled = true, driveDb = 8f, thresholdDb = -3f),
                limiter = LimiterState(enabled = false),
            ),
            sr,
            2,
        )
        val clipBuf = generateSineStereo(400.0, sr, 4096, 0.5)
        clipperEngine.processNormalizedFrames(clipBuf, 4096, 2)
        assertTrue(clipBuf.maxOf { abs(it) } < 1.0)
        assertEquals(BitPerfectCompatibilityStatus.DSP_ACTIVE_MODIFIED, clipperEngine.getTelemetrySnapshot().bitPerfectStatus)
    }

    @Test
    fun `pcm byte buffer processing works across 44k 48k 96k 192k mono stereo and all 4 encodings`() {
        val sampleRates = listOf(44100, 48000, 96000, 192000)
        val channelsList = listOf(1, 2)
        val encodings = listOf(
            DspEngine.PcmEncodingKind.PCM_16 to 2,
            DspEngine.PcmEncodingKind.PCM_24 to 3,
            DspEngine.PcmEncodingKind.PCM_32 to 4,
            DspEngine.PcmEncodingKind.PCM_FLOAT to 4,
        )

        val activeCfg = DspConfiguration(
            dspEnabled = true,
            graphicEqEnabled = true,
            graphicBands = DspConfiguration.defaultGraphicBands(
                GraphicBandCount.BAND_10,
                listOf(6f, 4f, 2f, 0f, -2f, 4f, 2f, 0f, 3f, 5f),
            ),
            preamp = PreampGainState(autoGainCompensation = false),
            limiter = LimiterState(enabled = false),
        )

        val frames = 1024
        for (sr in sampleRates) {
            for (ch in channelsList) {
                for ((enc, bps) in encodings) {
                    val engine = newConfiguredEngine(activeCfg, sr, ch)
                    val totalSamples = frames * ch
                    val inBuf = ByteBuffer.allocateDirect(totalSamples * bps).order(ByteOrder.LITTLE_ENDIAN)
                    val outBuf = ByteBuffer.allocateDirect(totalSamples * bps).order(ByteOrder.LITTLE_ENDIAN)

                    val inputMono = generateSineMono(1000.0, sr, frames, 0.2)
                    for (f in 0 until frames) {
                        val v = inputMono[f]
                        repeat(ch) {
                            when (enc) {
                                DspEngine.PcmEncodingKind.PCM_16 -> inBuf.putShort((v * 32767.0).toInt().toShort())
                                DspEngine.PcmEncodingKind.PCM_24 -> {
                                    val s24 = (v * 8388607.0).toInt()
                                    inBuf.put((s24 and 0xFF).toByte())
                                    inBuf.put(((s24 ushr 8) and 0xFF).toByte())
                                    inBuf.put(((s24 ushr 16) and 0xFF).toByte())
                                }
                                DspEngine.PcmEncodingKind.PCM_32 -> inBuf.putInt((v * 2147483647.0).toInt())
                                DspEngine.PcmEncodingKind.PCM_FLOAT -> inBuf.putFloat(v.toFloat())
                            }
                        }
                    }
                    inBuf.flip()

                    engine.processPcmByteBuffer(inBuf, outBuf, bps, ch, enc, DoubleArray(totalSamples))
                    outBuf.flip()
                    assertEquals(totalSamples * bps, outBuf.remaining())

                    // Compare bytes to verify real PCM transformation happened
                    inBuf.rewind()
                    var diffBytes = 0
                    while (inBuf.hasRemaining() && outBuf.hasRemaining()) {
                        if (inBuf.get() != outBuf.get()) diffBytes++
                    }
                    assertTrue("Expected DSP to modify PCM bytes for $sr Hz ${ch}ch $enc", diffBytes > 0)
                }
            }
        }
    }

    @Test
    fun `presets catalog contains 15 distinct presets and lossless config serialization`() {
        val presets = DspBuiltInCatalog.builtInPresets()
        assertEquals(15, presets.size)
        val distinctCurves = presets.map { p -> p.graphicBands.map { it.gainDb } }.distinct()
        assertEquals(15, distinctCurves.size)

        // Resample 10-band Bass Boost to 31-band retains bass boost shape
        val bassBoost = presets.first { it.name == "Bass Boost" }
        val resampled31 = DspBuiltInCatalog.resampleGraphicBands(bassBoost.graphicBands, GraphicBandCount.BAND_31)
        assertEquals(31, resampled31.size)
        assertTrue(resampled31.first().gainDb > 4.0f)

        // Round-trip encode & decode configuration
        val richCfg = DspConfiguration(
            dspEnabled = true,
            bypassActive = false,
            graphicEqEnabled = true,
            graphicBandCount = GraphicBandCount.BAND_20,
            graphicBands = DspBuiltInCatalog.resampleGraphicBands(bassBoost.graphicBands, GraphicBandCount.BAND_20),
            parametricEqEnabled = true,
            parametricBands = listOf(
                ParametricEqBand(11L, 420f, -3.5f, 2.4f, PeqFilterType.PEAKING, true, PeqChannelTarget.LEFT),
            ),
            preamp = PreampGainState(preampDb = -2.5f, eqPreampDb = -1.0f, autoGainCompensation = true),
            tonal = TonalControlState(enabled = true, bassBoostDb = 3f, presenceDb = 1.5f),
            channel = ChannelControlState(enabled = true, balance = -0.15f, stereoWidth = 1.25f),
            compressor = CompressorState(enabled = true, thresholdDb = -16f, ratio = 4f),
            limiter = LimiterState(enabled = true, ceilingDb = -0.8f),
            softClipper = SoftClipperState(enabled = true, driveDb = 3f),
            filters = DedicatedFiltersState(
                subsonic = FilterStageConfig(enabled = true, frequencyHz = 30f, slope = FilterSlope.DB_24),
            ),
            activePresetId = 2L,
            activePresetName = "Bass Boost",
            activeProfileRoute = AudioOutputRouteType.USB_DAC,
            autoProfileSwitchEnabled = false,
        )

        val encoded = DspBuiltInCatalog.encodeConfigurationPayload(richCfg)
        val decoded = DspBuiltInCatalog.decodeConfigurationPayload(encoded)
        assertNotNull(decoded)
        assertEquals(richCfg.graphicBandCount, decoded!!.graphicBandCount)
        assertEquals(20, decoded.graphicBands.size)
        assertEquals(1, decoded.parametricBands.size)
        assertEquals(PeqChannelTarget.LEFT, decoded.parametricBands.first().channelTarget)
        assertEquals(richCfg.preamp.preampDb, decoded.preamp.preampDb, 1e-4f)
        assertEquals(richCfg.channel.stereoWidth, decoded.channel.stereoWidth, 1e-4f)
        assertEquals(AudioOutputRouteType.USB_DAC, decoded.activeProfileRoute)
        assertFalse(decoded.autoProfileSwitchEnabled)
    }

    @Test
    fun `dsp engine real-time cpu and buffer latency benchmark stays within real-time budget`() {
        // Worst-case active chain: 31-band Graphic EQ + 10 PEQ bands + Tonal + Filters + Channel M/S + Compressor + Limiter
        val peq10 = (1..10).map { idx ->
            ParametricEqBand(
                id = idx.toLong(),
                frequencyHz = 60f * idx * 1.5f,
                gainDb = if (idx % 2 == 0) 2.5f else -2.0f,
                qFactor = 1.6f,
                filterType = PeqFilterType.PEAKING,
            )
        }
        val heavyConfig = DspConfiguration(
            dspEnabled = true,
            graphicEqEnabled = true,
            graphicBandCount = GraphicBandCount.BAND_31,
            graphicBands = DspConfiguration.defaultGraphicBands(GraphicBandCount.BAND_31, List(31) { 2f }),
            parametricEqEnabled = true,
            parametricBands = peq10,
            tonal = TonalControlState(enabled = true, bassBoostDb = 2f, trebleBoostDb = 2f),
            channel = ChannelControlState(enabled = true, stereoWidth = 1.2f),
            compressor = CompressorState(enabled = true),
            limiter = LimiterState(enabled = true),
            softClipper = SoftClipperState(enabled = true),
            filters = DedicatedFiltersState(
                subsonic = FilterStageConfig(enabled = true, frequencyHz = 30f, slope = FilterSlope.DB_24),
                lowPass = FilterStageConfig(enabled = true, frequencyHz = 18000f, slope = FilterSlope.DB_24),
            ),
        )

        val sr = 48000
        val engine = newConfiguredEngine(heavyConfig, sr, 2)
        val warmUp = generateSineStereo(1000.0, sr, 4096, 0.2)
        engine.processNormalizedFrames(warmUp, 4096, 2)

        // Process 1 second of 48kHz stereo audio in realistic 1024-frame buffers (47 buffers ~ 21.3 ms/buffer)
        val bufferFrames = 1024
        val buffersCount = 47
        val buf = generateSineStereo(1000.0, sr, bufferFrames, 0.2)
        val startNs = System.nanoTime()
        repeat(buffersCount) {
            engine.processNormalizedFrames(buf, bufferFrames, 2)
        }
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
        val avgPerBufferMs = elapsedMs / buffersCount
        println("BENCHMARK 31-Band+10-PEQ+FullChain @48kHz Stereo: 1s processed in $elapsedMs ms (avg $avgPerBufferMs ms per 21.3ms buffer)")

        // Must be dramatically faster than 1000ms real-time wall-clock budget (even on busy CI/JVM)
        assertTrue("Expected real-time headroom (< 600ms for 1s heavy DSP), took $elapsedMs ms", elapsedMs < 600.0)
    }
}
