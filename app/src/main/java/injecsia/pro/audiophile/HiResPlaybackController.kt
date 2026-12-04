package injecsia.pro.audiophile

import android.media.AudioFormat
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.AudioFormatInfo
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.ResamplerMode
import kotlin.math.abs

data class ResolvedOutputPlan(
    val requestedSampleRateHz: Int,
    val requestedBitDepthOption: OutputBitDepthOption,
    val requestedAndroidEncoding: Int,
    val requestedBitDepthNumber: Int,
    val resamplingWillRun: Boolean,
    val ditherWillRun: Boolean,
    val explanationAz: String,
)

/**
 * Resolves the requested PCM sample rate and bit depth strictly against verified
 * active output device capabilities and mixer attributes. Never exposes unconfirmed
 * device rates or claims upsampling adds new musical information.
 */
class HiResPlaybackController {

    fun availableSampleRatesForDevice(device: OutputDeviceInfo?): List<Int> {
        if (device == null) return emptyList()
        val fromMixer = device.supportedMixerAttributes.map { it.sampleRateHz }
        return (device.supportedSampleRates + fromMixer)
            .filter { it > 0 }
            .distinct()
            .sorted()
    }

    fun availableBitDepthOptionsForDevice(device: OutputDeviceInfo?): List<OutputBitDepthOption> {
        if (device == null) return listOf(OutputBitDepthOption.AUTO_FOLLOW_STREAM)
        val encs = (device.supportedPcmEncodings + device.supportedMixerAttributes.map { it.encoding }).toSet()
        if (encs.isEmpty()) {
            // Android device didn't declare explicit discrete encodings -> only allow safe AUTO + 16-bit fallback
            return listOf(OutputBitDepthOption.AUTO_FOLLOW_STREAM, OutputBitDepthOption.PCM_16)
        }
        val list = mutableListOf(OutputBitDepthOption.AUTO_FOLLOW_STREAM)
        if (AudioFormat.ENCODING_PCM_16BIT in encs) list.add(OutputBitDepthOption.PCM_16)
        if (21 in encs) list.add(OutputBitDepthOption.PCM_24)
        if (22 in encs) list.add(OutputBitDepthOption.PCM_32)
        if (AudioFormat.ENCODING_PCM_FLOAT in encs) list.add(OutputBitDepthOption.PCM_FLOAT)
        return list.distinct()
    }

    fun resolveOutputPlan(
        sourceFormat: AudioFormatInfo,
        activeDevice: OutputDeviceInfo?,
        config: AudiophileConfiguration,
        bitPerfectActive: Boolean,
        ditherProcessor: DitherProcessor,
    ): ResolvedOutputPlan {
        val inRate = sourceFormat.sampleRateHz.takeIf { it > 0 } ?: 44100
        val inBits = sourceFormat.bitDepth.takeIf { it > 0 } ?: 16
        val supportedRates = availableSampleRatesForDevice(activeDevice)
        val supportedBitOpts = availableBitDepthOptionsForDevice(activeDevice)

        if (bitPerfectActive) {
            return ResolvedOutputPlan(
                requestedSampleRateHz = inRate,
                requestedBitDepthOption = OutputBitDepthOption.AUTO_FOLLOW_STREAM,
                requestedAndroidEncoding = encodingFromBitDepth(inBits, sourceFormat.isFloat),
                requestedBitDepthNumber = inBits,
                resamplingWillRun = false,
                ditherWillRun = false,
                explanationAz = "Bit-Perfect kilidi: mənbə tezliyi ($inRate Hz) və bit dərinliyi ($inBits-bit) dəyişdirilmədən ötürülür.",
            )
        }

        val targetRateByHiRes = when (config.hiResMode) {
            HiResMode.NATIVE_SOURCE_RATE -> inRate
            HiResMode.DEVICE_PREFERRED_RATE -> {
                activeDevice?.activeMixerAttribute?.sampleRateHz
                    ?: supportedRates.firstOrNull { it == inRate }
                    ?: supportedRates.maxOrNull()
                    ?: inRate
            }
            HiResMode.MANUAL_OUTPUT_RATE -> {
                val chosen = config.manualOutputSampleRateHz
                if (chosen != null && (supportedRates.isEmpty() || chosen in supportedRates)) {
                    chosen
                } else {
                    supportedRates.firstOrNull { it == inRate }
                        ?: supportedRates.minByOrNull { abs(it - inRate) }
                        ?: inRate
                }
            }
            HiResMode.AUTOMATIC -> {
                if (supportedRates.isEmpty() || inRate in supportedRates) {
                    inRate
                } else {
                    supportedRates.minByOrNull { abs(it - inRate) } ?: inRate
                }
            }
        }

        val effectiveTargetRate = when (config.resamplerMode) {
            ResamplerMode.DISABLED -> inRate
            ResamplerMode.NATIVE_SOURCE_RATE -> inRate
            ResamplerMode.AUTOMATIC -> {
                if (config.hiResMode == HiResMode.AUTOMATIC || config.hiResMode == HiResMode.NATIVE_SOURCE_RATE) {
                    if (supportedRates.isEmpty() || inRate in supportedRates) inRate else targetRateByHiRes
                } else {
                    targetRateByHiRes
                }
            }
            ResamplerMode.MANUAL_SAMPLE_RATE,
            ResamplerMode.HIGH_QUALITY,
            ResamplerMode.HIGH_PERFORMANCE -> {
                ResamplerManager.resolveTargetSampleRate(
                    mode = config.resamplerMode,
                    sourceRateHz = inRate,
                    deviceSupportedRates = supportedRates,
                    manualRateHz = config.manualOutputSampleRateHz ?: targetRateByHiRes,
                )
            }
        }

        val requestedOpt = config.ditherConfig.outputBitDepth.let { chosen ->
            if (chosen in supportedBitOpts) chosen else OutputBitDepthOption.AUTO_FOLLOW_STREAM
        }
        val outBits = if (requestedOpt == OutputBitDepthOption.AUTO_FOLLOW_STREAM) inBits else requestedOpt.bits
        val outEnc = when (requestedOpt) {
            OutputBitDepthOption.AUTO_FOLLOW_STREAM -> encodingFromBitDepth(inBits, sourceFormat.isFloat)
            OutputBitDepthOption.PCM_16 -> AudioFormat.ENCODING_PCM_16BIT
            OutputBitDepthOption.PCM_24 -> 21
            OutputBitDepthOption.PCM_32 -> 22
            OutputBitDepthOption.PCM_FLOAT -> AudioFormat.ENCODING_PCM_FLOAT
        }

        val resamplerRuns = config.resamplerMode != ResamplerMode.DISABLED && effectiveTargetRate != inRate
        val ditherRuns = ditherProcessor.shouldApplyDither(
            config = config.ditherConfig,
            sourceBitDepth = inBits,
            targetBitDepthOption = requestedOpt,
            bitPerfectActive = false,
        )

        val note = if (resamplerRuns) {
            "Sample rate $inRate Hz → $effectiveTargetRate Hz çevrilir (Upsampling yeni musiqi məlumatı yaratmır)."
        } else {
            "Orijinal $inRate Hz tezliyi lazımsız SRC olmadan qorunur."
        }

        return ResolvedOutputPlan(
            requestedSampleRateHz = effectiveTargetRate,
            requestedBitDepthOption = requestedOpt,
            requestedAndroidEncoding = outEnc,
            requestedBitDepthNumber = outBits,
            resamplingWillRun = resamplerRuns,
            ditherWillRun = ditherRuns,
            explanationAz = note,
        )
    }

    private fun encodingFromBitDepth(bits: Int, isFloat: Boolean): Int {
        return when {
            isFloat -> AudioFormat.ENCODING_PCM_FLOAT
            bits == 24 -> 21
            bits == 32 -> 22
            else -> AudioFormat.ENCODING_PCM_16BIT
        }
    }
}
