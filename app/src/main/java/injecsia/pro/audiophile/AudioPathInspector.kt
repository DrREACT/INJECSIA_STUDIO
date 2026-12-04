package injecsia.pro.audiophile

import injecsia.pro.core.model.AudioPathInspection
import injecsia.pro.core.model.AudioPathNode
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.BitPerfectEvaluation
import injecsia.pro.core.model.BitPerfectStatusCode
import injecsia.pro.core.model.DacDetails
import injecsia.pro.core.model.DecoderAudioDetails
import injecsia.pro.core.model.DsdFileAnalysis
import injecsia.pro.core.model.DspChainDetails
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.OutputRouteDetails
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.core.model.SourceAudioDetails

/**
 * Produces real-time, honest Audio Path Inspector diagnostics covering the 6-stage signal path:
 * SOURCE -> DECODER -> DSP -> RESAMPLER -> ANDROID AUDIO FRAMEWORK -> USB DAC / OUTPUT
 */
class AudioPathInspector {

    fun buildInspection(
        source: SourceAudioDetails,
        decoder: DecoderAudioDetails,
        dspConfig: DspConfiguration,
        dspTelemetry: DspTelemetrySnapshot,
        audiophileConfig: AudiophileConfiguration,
        outputPlan: ResolvedOutputPlan,
        activeDevice: OutputDeviceInfo?,
        bitPerfectEvaluation: BitPerfectEvaluation,
        lastMixerOutcome: MixerApplyOutcome?,
        dsdAnalysis: DsdFileAnalysis?,
        bitPerfectLockActive: Boolean,
    ): AudioPathInspection {
        val dspModified = !bitPerfectLockActive &&
            dspConfig.dspEnabled &&
            !dspConfig.bypassActive &&
            dspTelemetry.isDspActuallyProcessing

        val graphicSummary = when {
            bitPerfectLockActive -> "Bypass (Bit-Perfect kilidi)"
            !dspConfig.dspEnabled || dspConfig.bypassActive -> "Bypass"
            dspConfig.graphicEqEnabled -> "${dspConfig.graphicBandCount.label} (${dspTelemetry.graphicActiveBands} aktiv)"
            else -> "Deaktiv"
        }

        val peqSummary = when {
            bitPerfectLockActive -> "Bypass (Bit-Perfect kilidi)"
            !dspConfig.dspEnabled || dspConfig.bypassActive -> "Bypass"
            dspConfig.parametricEqEnabled -> "${dspConfig.parametricBands.count { it.enabled }} aktiv filtr"
            else -> "Deaktiv"
        }

        val preampSummary = if (bitPerfectLockActive || !dspConfig.dspEnabled || dspConfig.bypassActive) {
            "0.0 dB (Bypass)"
        } else {
            val totalDb = dspConfig.preamp.preampDb + dspConfig.preamp.eqPreampDb
            String.format("%+.1f dB (AGC: %+.1f dB)", totalDb, dspTelemetry.autoGainCompensationDb)
        }

        val resamplerSummary = when {
            bitPerfectLockActive -> "Bypass (Bit-Perfect)"
            outputPlan.resamplingWillRun ->
                "${source.sourceSampleRateHz ?: dspTelemetry.activeSampleRateHz} Hz → ${outputPlan.requestedSampleRateHz} Hz (${audiophileConfig.resamplerAlgorithm.labelAz})"
            audiophileConfig.resamplerMode == ResamplerMode.DISABLED -> "Disabled"
            else -> "Bypass (${outputPlan.requestedSampleRateHz} Hz)"
        }

        val dynamicsParts = buildList {
            if (!bitPerfectLockActive && dspConfig.dspEnabled && !dspConfig.bypassActive) {
                if (dspConfig.compressor.enabled) add("Comp")
                if (dspConfig.limiter.enabled) add("Limiter")
                if (dspConfig.softClipper.enabled) add("Clipper")
            }
        }
        val dynamicsSummary = if (dynamicsParts.isEmpty()) "Deaktiv" else dynamicsParts.joinToString(" + ")

        val ditherSummary = when {
            bitPerfectLockActive -> "Bypass (Bit-Perfect)"
            outputPlan.ditherWillRun -> {
                val tpdf = if (audiophileConfig.ditherConfig.tpdfEnabled) "TPDF" else "Quantize"
                val ns = if (audiophileConfig.ditherConfig.noiseShapingEnabled) " + Noise Shaping" else ""
                "$tpdf$ns → ${outputPlan.requestedBitDepthNumber}-bit"
            }
            audiophileConfig.ditherConfig.enabled -> "Hazır (bit dərinliyi azaldılmadıqda tətbiq edilmir)"
            else -> "Deaktiv"
        }

        val dspDetails = DspChainDetails(
            dspActive = dspModified,
            graphicEqSummary = graphicSummary,
            parametricEqSummary = peqSummary,
            preampSummary = preampSummary,
            resamplerSummary = resamplerSummary,
            dynamicsSummary = dynamicsSummary,
            ditherSummary = ditherSummary,
        )

        val prefMixerAttr = activeDevice?.activeMixerAttribute ?: lastMixerOutcome?.appliedAttribute
        val prefMixerLabel = if (prefMixerAttr != null) {
            "${prefMixerAttr.sampleRateHz} Hz • ${prefMixerAttr.encodingLabel} • ${prefMixerAttr.channelMaskLabel} (${prefMixerAttr.mixerBehavior.name})"
        } else if (lastMixerOutcome?.message?.isNotBlank() == true) {
            lastMixerOutcome.message
        } else {
            "Təyin edilməyib / Unknown"
        }

        val effectiveBehavior = prefMixerAttr?.mixerBehavior
            ?: audiophileConfig.preferredMixerBehavior

        val outputStatus = when (bitPerfectEvaluation.status) {
            BitPerfectStatusCode.FRAMEWORK_ACCEPTED ->
                "AudioManager BIT_PERFECT sorğunu qəbul etdi • Fiziki DAC: NOT VERIFIED"
            BitPerfectStatusCode.REQUESTED ->
                "Bit-Perfect tələb olunub • HAL qərarı gözlənilir"
            BitPerfectStatusCode.DSP_ACTIVE ->
                "DSP / Software emal aktivdir (Android AudioTrack PCM yolu)"
            BitPerfectStatusCode.API_NOT_AVAILABLE ->
                "Standart AudioTrack yolu (API < 34 AudioMixerAttributes yoxdur)"
            BitPerfectStatusCode.HAL_NOT_SUPPORTED ->
                "Standart Android Mixer yolu (HAL BIT_PERFECT dəstəkləmədi)"
            else ->
                if (activeDevice?.isUsbDevice == true) {
                    "USB Audio yolu (${activeDevice.deviceName})"
                } else {
                    "Standart Android Audio çıxış yolu"
                }
        }

        val channelLabel = source.sourceChannels?.let { ch ->
            when (ch) {
                1 -> "Mono (1 ch)"
                2 -> "Stereo (2 ch)"
                else -> "$ch kanal"
            }
        } ?: "Unknown"

        val outputDetails = OutputRouteDetails(
            selectedAudioDevice = activeDevice?.deviceName ?: "Unknown",
            outputDeviceType = activeDevice?.deviceType?.labelAz ?: "Unknown",
            requestedSampleRateHz = outputPlan.requestedSampleRateHz,
            requestedBitDepth = "${outputPlan.requestedBitDepthNumber}-bit (${outputPlan.requestedBitDepthOption.labelAz})",
            requestedChannelConfig = channelLabel,
            preferredMixerAttributes = prefMixerLabel,
            mixerBehavior = effectiveBehavior.labelAz,
            audioOutputStatus = outputStatus,
        )

        val dacDetails = if (activeDevice != null && activeDevice.isUsbDevice) {
            val fmts = activeDevice.supportedPcmLabels.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Unknown"
            val rates = activeDevice.supportedSampleRates.takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { "${it / 1000.0}k".removeSuffix(".0") + "Hz" }
                ?: "Unknown"
            val bpAvail = when {
                bitPerfectEvaluation.status == BitPerfectStatusCode.API_NOT_AVAILABLE ->
                    "API 34+ tələb edir (Hazırkı cihaz: API ${android.os.Build.VERSION.SDK_INT})"
                activeDevice.bitPerfectMixerSupported ->
                    "BIT_PERFECT Mixer mövcuddur (${bitPerfectEvaluation.status.labelAz} / NOT VERIFIED)"
                else -> "Audio HAL BIT_PERFECT bildirmir (${MixerBehaviorMode.DEFAULT.name})"
            }
            DacDetails(
                dacDeviceName = activeDevice.deviceName,
                manufacturer = activeDevice.manufacturer,
                productName = activeDevice.productName,
                supportedOutputFormats = fmts,
                supportedSampleRates = rates,
                bitPerfectAvailability = bpAvail,
                currentMixerConfiguration = prefMixerLabel,
            )
        } else {
            DacDetails(
                dacDeviceName = activeDevice?.deviceName ?: "USB DAC qoşulmayıb",
                manufacturer = activeDevice?.manufacturer ?: "Unknown",
                productName = activeDevice?.productName ?: "Unknown",
                supportedOutputFormats = activeDevice?.supportedPcmLabels?.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Unknown",
                supportedSampleRates = activeDevice?.supportedSampleRates?.takeIf { it.isNotEmpty() }
                    ?.joinToString(", ") { "${it} Hz" } ?: "Unknown",
                bitPerfectAvailability = if (activeDevice == null) "Cihaz aşkarlanmadı" else "USB DAC tələb olunur",
                currentMixerConfiguration = prefMixerLabel,
            )
        }

        val nodes = listOf(
            AudioPathNode(
                stageTitle = "1. SOURCE",
                summary = buildString {
                    append(source.sourceCodec)
                    source.sourceSampleRateHz?.let { append(" • ${it} Hz") }
                    source.sourceBitDepth?.let { append(" • ${it}-bit") }
                    source.sourceBitrateKbps?.let { append(" • ${it} kbps") }
                },
                isActiveOrModified = source.sourceCodec != "Unknown",
            ),
            AudioPathNode(
                stageTitle = "2. DECODER",
                summary = "${decoder.decoderName} → ${decoder.decodedPcmFormat}" +
                    (decoder.decodedSampleRateHz?.let { " (${it} Hz)" } ?: ""),
                isActiveOrModified = decoder.decodedSampleRateHz != null,
            ),
            AudioPathNode(
                stageTitle = "3. DSP",
                summary = if (dspModified) {
                    "Aktiv: EQ($graphicSummary), PEQ($peqSummary), Dyn($dynamicsSummary)"
                } else {
                    "Bypass / Deaktiv (${if (bitPerfectLockActive) "Bit-Perfect kilidi" else "Off"})"
                },
                isActiveOrModified = dspModified,
            ),
            AudioPathNode(
                stageTitle = "4. RESAMPLER & DITHER",
                summary = "$resamplerSummary • Dither: $ditherSummary",
                isActiveOrModified = outputPlan.resamplingWillRun || outputPlan.ditherWillRun,
            ),
            AudioPathNode(
                stageTitle = "5. ANDROID AUDIO FRAMEWORK",
                summary = "${outputDetails.mixerBehavior} • ${if (dspTelemetry.isOffloadDisabledForDsp) "PCM AudioTrack" else "AudioTrack"}",
                isActiveOrModified = true,
            ),
            AudioPathNode(
                stageTitle = "6. USB DAC / OUTPUT",
                summary = "${outputDetails.selectedAudioDevice} • ${bitPerfectEvaluation.status.labelAz} / NOT VERIFIED",
                isActiveOrModified = activeDevice != null,
            ),
        )

        return AudioPathInspection(
            source = source,
            decoder = decoder,
            dsp = dspDetails,
            output = outputDetails,
            dac = dacDetails,
            bitPerfectEvaluation = bitPerfectEvaluation,
            dsdAnalysis = dsdAnalysis,
            pathNodes = nodes,
        )
    }
}
