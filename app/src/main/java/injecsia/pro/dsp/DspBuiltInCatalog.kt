package injecsia.pro.dsp

import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.ChannelControlState
import injecsia.pro.core.model.CompressorState
import injecsia.pro.core.model.DedicatedFiltersState
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspPreset
import injecsia.pro.core.model.DspProfile
import injecsia.pro.core.model.FilterSlope
import injecsia.pro.core.model.FilterStageConfig
import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.GraphicEqBand
import injecsia.pro.core.model.LimiterState
import injecsia.pro.core.model.ParametricEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import injecsia.pro.core.model.PreampGainState
import injecsia.pro.core.model.SoftClipperState
import injecsia.pro.core.model.TonalControlState

/**
 * Provides the 15 musically calibrated built-in presets, 6 device output profiles,
 * and deterministic pure-Kotlin JSON serialization for DSP presets/configurations.
 */
object DspBuiltInCatalog {

    // 10-band curve templates (31, 62, 125, 250, 500, 1k, 2k, 4k, 8k, 16k Hz)
    private val BUILTIN_CURVES: List<Triple<Long, String, List<Float>>> = listOf(
        Triple(1L, "Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        Triple(2L, "Bass Boost", listOf(5.5f, 4.8f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)),
        Triple(3L, "Deep Bass", listOf(7.0f, 6.2f, 4.0f, 1.0f, -1.0f, -0.5f, 0.5f, 1.0f, 1.5f, 1.0f)),
        Triple(4L, "Treble Boost", listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3.0f, 4.5f, 5.5f, 6.0f)),
        Triple(5L, "Vocal", listOf(-2.5f, -2.0f, -1.0f, 1.0f, 3.0f, 4.5f, 4.0f, 2.5f, 0.5f, -1.0f)),
        Triple(6L, "Acoustic", listOf(2.5f, 2.0f, 1.2f, 0.5f, 1.5f, 2.0f, 2.5f, 3.2f, 2.8f, 1.8f)),
        Triple(7L, "Classical", listOf(3.5f, 2.5f, 1.5f, 0.5f, -0.5f, 0f, 1.0f, 2.5f, 3.5f, 4.0f)),
        Triple(8L, "Jazz", listOf(3.0f, 2.2f, 1.2f, 1.8f, -1.5f, -1.2f, 0.5f, 2.0f, 3.2f, 3.5f)),
        Triple(9L, "Rock", listOf(4.2f, 3.2f, 1.5f, -1.0f, -1.8f, -0.5f, 1.8f, 3.5f, 4.5f, 4.0f)),
        Triple(10L, "Pop", listOf(-1.2f, 1.5f, 3.0f, 3.8f, 2.0f, -0.5f, -1.0f, 1.2f, 2.5f, 2.0f)),
        Triple(11L, "Electronic", listOf(5.0f, 4.2f, 1.8f, -0.5f, -1.5f, 0.8f, 2.2f, 3.2f, 4.2f, 4.8f)),
        Triple(12L, "Hip-Hop", listOf(6.0f, 5.2f, 2.8f, 0.5f, -1.2f, -1.0f, 1.2f, 2.0f, 2.8f, 3.0f)),
        Triple(13L, "R&B", listOf(4.5f, 4.0f, 2.5f, 0.5f, -1.0f, 1.2f, 2.5f, 2.0f, 1.8f, 2.2f)),
        Triple(14L, "Podcast", listOf(-6.0f, -4.0f, -1.5f, 0.5f, 2.5f, 4.0f, 4.5f, 3.0f, 0f, -3.0f)),
        Triple(15L, "Custom", listOf(1.5f, 1.0f, 0.5f, 0f, -0.5f, 0.5f, 1.2f, 1.8f, 2.2f, 1.5f)),
    )

    fun builtInPresets(nowMillis: Long = 1_700_000_000_000L): List<DspPreset> {
        return BUILTIN_CURVES.map { (id, name, gains) ->
            DspPreset(
                id = id,
                name = name,
                isBuiltIn = true,
                graphicBandCount = GraphicBandCount.BAND_10,
                graphicBands = DspConfiguration.defaultGraphicBands(GraphicBandCount.BAND_10, gains),
                parametricBands = emptyList(),
                preamp = PreampGainState(
                    preampDb = if (name == "Podcast") 1.5f else 0f,
                    autoGainCompensation = true,
                ),
                tonal = when (name) {
                    "Deep Bass" -> TonalControlState(enabled = true, bassBoostDb = 2.0f, subBassDb = 2.5f)
                    "Podcast" -> TonalControlState(enabled = true, presenceDb = 2.0f)
                    else -> TonalControlState()
                },
                channel = ChannelControlState(),
                compressor = if (name == "Podcast") {
                    CompressorState(enabled = true, thresholdDb = -20f, ratio = 3.5f, makeupGainDb = 2f)
                } else {
                    CompressorState()
                },
                limiter = LimiterState(enabled = true, thresholdDb = -1.5f, ceilingDb = -0.3f),
                softClipper = SoftClipperState(),
                filters = if (name == "Podcast") {
                    DedicatedFiltersState(subsonic = FilterStageConfig(enabled = true, frequencyHz = 55f, slope = FilterSlope.DB_24))
                } else {
                    DedicatedFiltersState()
                },
                updatedAtMillis = nowMillis,
            )
        }
    }

    fun defaultProfiles(): List<DspProfile> {
        return AudioOutputRouteType.entries.map { route ->
            val linkedId = when (route) {
                AudioOutputRouteType.BUILT_IN_SPEAKER -> 5L // Vocal clarity on tiny speakers
                AudioOutputRouteType.WIRED_HEADPHONES -> 1L // Flat reference
                AudioOutputRouteType.USB_DAC -> 1L
                AudioOutputRouteType.BLUETOOTH_HEADPHONES -> 10L // Pop
                AudioOutputRouteType.BLUETOOTH_SPEAKER -> 2L // Bass Boost
                AudioOutputRouteType.OTHER_OUTPUT -> 1L
            }
            val linkedName = BUILTIN_CURVES.firstOrNull { it.first == linkedId }?.second ?: "Flat"
            DspProfile(
                routeType = route,
                name = route.labelAz,
                autoSwitchEnabled = true,
                linkedPresetId = linkedId,
                linkedPresetName = linkedName,
            )
        }
    }

    /**
     * Resamples graphic EQ band gains smoothly onto a target band count (10/15/20/31)
     * via log-frequency linear interpolation so switching band density keeps tonal shape.
     */
    fun resampleGraphicBands(
        sourceBands: List<GraphicEqBand>,
        targetCount: GraphicBandCount,
    ): List<GraphicEqBand> {
        val targetFreqs = DspConfiguration.frequenciesFor(targetCount)
        if (sourceBands.isEmpty()) {
            return DspConfiguration.defaultGraphicBands(targetCount)
        }
        val sorted = sourceBands.sortedBy { it.frequencyHz }
        return targetFreqs.mapIndexed { idx, freq ->
            val gain = interpolateGainLog(sorted, freq)
            GraphicEqBand(
                index = idx,
                frequencyHz = freq,
                gainDb = gain.coerceIn(-12f, 12f),
                enabled = true,
            )
        }
    }

    private fun interpolateGainLog(sorted: List<GraphicEqBand>, targetFreq: Float): Float {
        if (sorted.size == 1) return sorted.first().gainDb
        if (targetFreq <= sorted.first().frequencyHz) return sorted.first().gainDb
        if (targetFreq >= sorted.last().frequencyHz) return sorted.last().gainDb

        val logTarget = kotlin.math.ln(targetFreq.toDouble())
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (targetFreq >= a.frequencyHz && targetFreq <= b.frequencyHz) {
                val la = kotlin.math.ln(a.frequencyHz.toDouble())
                val lb = kotlin.math.ln(b.frequencyHz.toDouble())
                val t = if (lb - la > 1e-6) ((logTarget - la) / (lb - la)).toFloat() else 0f
                return a.gainDb + t * (b.gainDb - a.gainDb)
            }
        }
        return 0f
    }

    fun encodeConfigurationPayload(cfg: DspConfiguration): String {
        return buildString {
            append("INJECSIA_DSP_V1\n")
            append("dspEnabled=").append(cfg.dspEnabled).append('\n')
            append("bypassActive=").append(cfg.bypassActive).append('\n')
            append("graphicEqEnabled=").append(cfg.graphicEqEnabled).append('\n')
            append("graphicBandCount=").append(cfg.graphicBandCount.name).append('\n')
            append("graphicBands=").append(
                cfg.graphicBands.joinToString(";") { "${it.index}:${it.frequencyHz}:${it.gainDb}:${it.enabled}" },
            ).append('\n')
            append("parametricEqEnabled=").append(cfg.parametricEqEnabled).append('\n')
            append("parametricBands=").append(
                cfg.parametricBands.joinToString(";") {
                    "${it.id}:${it.frequencyHz}:${it.gainDb}:${it.qFactor}:${it.filterType.name}:${it.enabled}:${it.channelTarget.name}"
                },
            ).append('\n')
            append("preamp=").append(
                "${cfg.preamp.preampDb},${cfg.preamp.eqPreampDb},${cfg.preamp.inputGainDb},${cfg.preamp.outputGainDb},${cfg.preamp.autoGainCompensation},${cfg.preamp.loudnessMatchOnBypass}",
            ).append('\n')
            append("tonal=").append(
                "${cfg.tonal.enabled},${cfg.tonal.bassBoostDb},${cfg.tonal.trebleBoostDb},${cfg.tonal.subBassDb},${cfg.tonal.midBassDb},${cfg.tonal.midrangeDb},${cfg.tonal.presenceDb},${cfg.tonal.brillianceDb},${cfg.tonal.lowShelfDb},${cfg.tonal.highShelfDb},${cfg.tonal.loudnessCompensationEnabled},${cfg.tonal.loudnessIntensityPercent}",
            ).append('\n')
            append("channel=").append(
                "${cfg.channel.enabled},${cfg.channel.balance},${cfg.channel.stereoToMono},${cfg.channel.monoToStereo},${cfg.channel.leftGainDb},${cfg.channel.rightGainDb},${cfg.channel.swapChannels},${cfg.channel.invertLeftPhase},${cfg.channel.invertRightPhase},${cfg.channel.stereoWidth}",
            ).append('\n')
            append("compressor=").append(
                "${cfg.compressor.enabled},${cfg.compressor.thresholdDb},${cfg.compressor.ratio},${cfg.compressor.attackMs},${cfg.compressor.releaseMs},${cfg.compressor.kneeDb},${cfg.compressor.makeupGainDb}",
            ).append('\n')
            append("limiter=").append(
                "${cfg.limiter.enabled},${cfg.limiter.thresholdDb},${cfg.limiter.ceilingDb},${cfg.limiter.releaseMs},${cfg.limiter.clippingProtectionEnabled}",
            ).append('\n')
            append("softClipper=").append(
                "${cfg.softClipper.enabled},${cfg.softClipper.driveDb},${cfg.softClipper.thresholdDb}",
            ).append('\n')
            append("filters=").append(
                listOf(cfg.filters.subsonic, cfg.filters.highPass, cfg.filters.lowPass, cfg.filters.ultrasonic)
                    .joinToString(";") { "${it.enabled}:${it.frequencyHz}:${it.slope.name}" },
            ).append('\n')
            append("activePresetId=").append(cfg.activePresetId ?: -1L).append('\n')
            append("activePresetName=").append(cfg.activePresetName.replace('\n', ' ')).append('\n')
            append("activeProfileRoute=").append(cfg.activeProfileRoute.name).append('\n')
            append("autoProfileSwitchEnabled=").append(cfg.autoProfileSwitchEnabled).append('\n')
        }
    }

    fun decodeConfigurationPayload(raw: String): DspConfiguration? {
        if (raw.isBlank() || !raw.contains("INJECSIA_DSP_V1")) return null
        val map = HashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val eqIdx = line.indexOf('=')
            if (eqIdx > 0) {
                map[line.substring(0, eqIdx).trim()] = line.substring(eqIdx + 1)
            }
        }
        val bandCount = map["graphicBandCount"]?.let { runCatching { GraphicBandCount.valueOf(it) }.getOrNull() }
            ?: GraphicBandCount.BAND_10

        val graphicBands = map["graphicBands"]
            ?.split(';')
            ?.filter { it.isNotBlank() }
            ?.mapNotNull { token ->
                val p = token.split(':')
                if (p.size >= 4) {
                    GraphicEqBand(
                        index = p[0].toIntOrNull() ?: 0,
                        frequencyHz = p[1].toFloatOrNull() ?: 1000f,
                        gainDb = (p[2].toFloatOrNull() ?: 0f).coerceIn(-12f, 12f),
                        enabled = p[3].toBooleanStrictOrNull() ?: true,
                    )
                } else {
                    null
                }
            }
            ?.takeIf { it.isNotEmpty() }
            ?: DspConfiguration.defaultGraphicBands(bandCount)

        val peqBands = map["parametricBands"]
            ?.split(';')
            ?.filter { it.isNotBlank() }
            ?.mapNotNull { token ->
                val p = token.split(':')
                if (p.size >= 7) {
                    ParametricEqBand(
                        id = p[0].toLongOrNull() ?: 1L,
                        frequencyHz = (p[1].toFloatOrNull() ?: 1000f).coerceIn(10f, 24000f),
                        gainDb = (p[2].toFloatOrNull() ?: 0f).coerceIn(-24f, 24f),
                        qFactor = (p[3].toFloatOrNull() ?: 1.414f).coerceIn(0.1f, 24f),
                        filterType = runCatching { PeqFilterType.valueOf(p[4]) }.getOrNull() ?: PeqFilterType.PEAKING,
                        enabled = p[5].toBooleanStrictOrNull() ?: true,
                        channelTarget = runCatching { PeqChannelTarget.valueOf(p[6]) }.getOrNull() ?: PeqChannelTarget.ALL,
                    )
                } else {
                    null
                }
            }
            .orEmpty()

        val pParts = map["preamp"]?.split(',') ?: emptyList()
        val preamp = if (pParts.size >= 6) {
            PreampGainState(
                preampDb = (pParts[0].toFloatOrNull() ?: 0f).coerceIn(-24f, 12f),
                eqPreampDb = (pParts[1].toFloatOrNull() ?: 0f).coerceIn(-24f, 12f),
                inputGainDb = (pParts[2].toFloatOrNull() ?: 0f).coerceIn(-24f, 12f),
                outputGainDb = (pParts[3].toFloatOrNull() ?: 0f).coerceIn(-24f, 12f),
                autoGainCompensation = pParts[4].toBooleanStrictOrNull() ?: true,
                loudnessMatchOnBypass = pParts[5].toBooleanStrictOrNull() ?: true,
            )
        } else {
            PreampGainState()
        }

        val tParts = map["tonal"]?.split(',') ?: emptyList()
        val tonal = if (tParts.size >= 12) {
            TonalControlState(
                enabled = tParts[0].toBooleanStrictOrNull() ?: false,
                bassBoostDb = tParts[1].toFloatOrNull() ?: 0f,
                trebleBoostDb = tParts[2].toFloatOrNull() ?: 0f,
                subBassDb = tParts[3].toFloatOrNull() ?: 0f,
                midBassDb = tParts[4].toFloatOrNull() ?: 0f,
                midrangeDb = tParts[5].toFloatOrNull() ?: 0f,
                presenceDb = tParts[6].toFloatOrNull() ?: 0f,
                brillianceDb = tParts[7].toFloatOrNull() ?: 0f,
                lowShelfDb = tParts[8].toFloatOrNull() ?: 0f,
                highShelfDb = tParts[9].toFloatOrNull() ?: 0f,
                loudnessCompensationEnabled = tParts[10].toBooleanStrictOrNull() ?: false,
                loudnessIntensityPercent = tParts[11].toFloatOrNull() ?: 50f,
            )
        } else {
            TonalControlState()
        }

        val cParts = map["channel"]?.split(',') ?: emptyList()
        val channel = if (cParts.size >= 10) {
            ChannelControlState(
                enabled = cParts[0].toBooleanStrictOrNull() ?: false,
                balance = cParts[1].toFloatOrNull() ?: 0f,
                stereoToMono = cParts[2].toBooleanStrictOrNull() ?: false,
                monoToStereo = cParts[3].toBooleanStrictOrNull() ?: false,
                leftGainDb = cParts[4].toFloatOrNull() ?: 0f,
                rightGainDb = cParts[5].toFloatOrNull() ?: 0f,
                swapChannels = cParts[6].toBooleanStrictOrNull() ?: false,
                invertLeftPhase = cParts[7].toBooleanStrictOrNull() ?: false,
                invertRightPhase = cParts[8].toBooleanStrictOrNull() ?: false,
                stereoWidth = cParts[9].toFloatOrNull() ?: 1.0f,
            )
        } else {
            ChannelControlState()
        }

        val compParts = map["compressor"]?.split(',') ?: emptyList()
        val compressor = if (compParts.size >= 7) {
            CompressorState(
                enabled = compParts[0].toBooleanStrictOrNull() ?: false,
                thresholdDb = compParts[1].toFloatOrNull() ?: -18f,
                ratio = compParts[2].toFloatOrNull() ?: 3.0f,
                attackMs = compParts[3].toFloatOrNull() ?: 12f,
                releaseMs = compParts[4].toFloatOrNull() ?: 120f,
                kneeDb = compParts[5].toFloatOrNull() ?: 6f,
                makeupGainDb = compParts[6].toFloatOrNull() ?: 0f,
            )
        } else {
            CompressorState()
        }

        val limParts = map["limiter"]?.split(',') ?: emptyList()
        val limiter = if (limParts.size >= 5) {
            LimiterState(
                enabled = limParts[0].toBooleanStrictOrNull() ?: true,
                thresholdDb = limParts[1].toFloatOrNull() ?: -1.5f,
                ceilingDb = limParts[2].toFloatOrNull() ?: -0.3f,
                releaseMs = limParts[3].toFloatOrNull() ?: 60f,
                clippingProtectionEnabled = limParts[4].toBooleanStrictOrNull() ?: true,
            )
        } else {
            LimiterState()
        }

        val scParts = map["softClipper"]?.split(',') ?: emptyList()
        val softClipper = if (scParts.size >= 3) {
            SoftClipperState(
                enabled = scParts[0].toBooleanStrictOrNull() ?: false,
                driveDb = scParts[1].toFloatOrNull() ?: 2f,
                thresholdDb = scParts[2].toFloatOrNull() ?: -1.5f,
            )
        } else {
            SoftClipperState()
        }

        val fTokens = map["filters"]?.split(';') ?: emptyList()
        fun parseFilterStage(idx: Int, defaultFreq: Float, defaultSlope: FilterSlope): FilterStageConfig {
            val p = fTokens.getOrNull(idx)?.split(':') ?: return FilterStageConfig(false, defaultFreq, defaultSlope)
            if (p.size < 3) return FilterStageConfig(false, defaultFreq, defaultSlope)
            return FilterStageConfig(
                enabled = p[0].toBooleanStrictOrNull() ?: false,
                frequencyHz = p[1].toFloatOrNull() ?: defaultFreq,
                slope = runCatching { FilterSlope.valueOf(p[2]) }.getOrNull() ?: defaultSlope,
            )
        }
        val filters = DedicatedFiltersState(
            subsonic = parseFilterStage(0, 28f, FilterSlope.DB_24),
            highPass = parseFilterStage(1, 60f, FilterSlope.DB_12),
            lowPass = parseFilterStage(2, 16000f, FilterSlope.DB_12),
            ultrasonic = parseFilterStage(3, 20500f, FilterSlope.DB_24),
        )

        val presetId = map["activePresetId"]?.toLongOrNull()?.takeIf { it > 0L }
        val route = map["activeProfileRoute"]?.let { runCatching { AudioOutputRouteType.valueOf(it) }.getOrNull() }
            ?: AudioOutputRouteType.BUILT_IN_SPEAKER

        return DspConfiguration(
            dspEnabled = map["dspEnabled"]?.toBooleanStrictOrNull() ?: true,
            bypassActive = map["bypassActive"]?.toBooleanStrictOrNull() ?: false,
            graphicEqEnabled = map["graphicEqEnabled"]?.toBooleanStrictOrNull() ?: true,
            graphicBandCount = bandCount,
            graphicBands = graphicBands,
            parametricEqEnabled = map["parametricEqEnabled"]?.toBooleanStrictOrNull() ?: false,
            parametricBands = peqBands,
            preamp = preamp,
            tonal = tonal,
            channel = channel,
            compressor = compressor,
            limiter = limiter,
            softClipper = softClipper,
            filters = filters,
            activePresetId = presetId,
            activePresetName = map["activePresetName"].orEmpty().ifBlank { "Custom" },
            activeProfileRoute = route,
            autoProfileSwitchEnabled = map["autoProfileSwitchEnabled"]?.toBooleanStrictOrNull() ?: true,
        )
    }

    fun presetToConfiguration(preset: DspPreset, current: DspConfiguration): DspConfiguration {
        return current.copy(
            graphicBandCount = preset.graphicBandCount,
            graphicBands = preset.graphicBands,
            parametricBands = preset.parametricBands,
            preamp = preset.preamp,
            tonal = preset.tonal,
            channel = preset.channel,
            compressor = preset.compressor,
            limiter = preset.limiter,
            softClipper = preset.softClipper,
            filters = preset.filters,
            activePresetId = preset.id,
            activePresetName = preset.name,
        )
    }
}
