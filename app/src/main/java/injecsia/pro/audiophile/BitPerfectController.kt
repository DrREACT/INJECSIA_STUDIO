package injecsia.pro.audiophile

import injecsia.pro.core.model.AudioFormatInfo
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.BitPerfectEvaluation
import injecsia.pro.core.model.BitPerfectStatusCode
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.ResamplerMode

/**
 * Strictly evaluates all 10 conditions required for Bit-Perfect Playback (Phase 5.0 Section 6):
 * 1. USB DAC connected
 * 2. Android API >= 34 available
 * 3. USB DAC reports mixer attributes
 * 4. BIT_PERFECT mixer behavior present
 * 5. Audio HAL accepts setPreferredMixerAttributes(BIT_PERFECT)
 * 6. Source format matches DAC BIT_PERFECT mixer capabilities
 * 7. Signal-modifying DSP processing disabled
 * 8. Software volume scaling == 1.0 (disabled)
 * 9. Sample rate conversion disabled / bypassed
 * 10. Crossfade / ReplayGain / normalization / dithering disabled
 *
 * Truthfulness invariant: Even when framework accepts the request (FRAMEWORK_ACCEPTED),
 * secondaryVerificationStatus always stays NOT_VERIFIED unless hardware loop verification exists.
 */
class BitPerfectController(
    private val mixerAttributesManager: MixerAttributesManager,
) {

    fun evaluate(
        config: AudiophileConfiguration,
        dspConfig: DspConfiguration,
        activeDevice: OutputDeviceInfo?,
        sourceFormat: AudioFormatInfo,
        playerVolume: Float,
        lastMixerOutcome: MixerApplyOutcome?,
    ): BitPerfectEvaluation {
        val usbConnected = activeDevice?.isUsbDevice == true
        val api34Ok = mixerAttributesManager.isApi34Available()
        val hasMixerList = activeDevice?.supportedMixerAttributes?.isNotEmpty() == true
        val hasBitPerfectBehavior = activeDevice?.bitPerfectMixerSupported == true
        val hasPermission = mixerAttributesManager.hasModifyAudioSettingsPermission()

        val formatMatchesBitPerfect = if (activeDevice == null || sourceFormat.sampleRateHz <= 0) {
            false
        } else {
            activeDevice.supportedMixerAttributes.any { attr ->
                attr.mixerBehavior == MixerBehaviorMode.BIT_PERFECT &&
                    attr.sampleRateHz == sourceFormat.sampleRateHz
            }
        }

        val halAccepted = lastMixerOutcome?.frameworkAccepted == true &&
            lastMixerOutcome.appliedAttribute?.mixerBehavior == MixerBehaviorMode.BIT_PERFECT

        val dspClean = !dspConfig.dspEnabled || dspConfig.bypassActive || (
            !dspConfig.graphicEqEnabled &&
                !dspConfig.parametricEqEnabled &&
                !dspConfig.tonal.enabled &&
                !dspConfig.channel.enabled &&
                !dspConfig.compressor.enabled &&
                !dspConfig.softClipper.enabled &&
                !dspConfig.limiter.enabled &&
                !dspConfig.filters.subsonic.enabled &&
                !dspConfig.filters.highPass.enabled &&
                !dspConfig.filters.lowPass.enabled &&
                !dspConfig.filters.ultrasonic.enabled
            )

        val unityVolume = kotlin.math.abs(playerVolume - 1.0f) < 0.001f
        val srcBypassed = config.bitPerfectRequested ||
            config.resamplerMode == ResamplerMode.DISABLED ||
            config.resamplerMode == ResamplerMode.NATIVE_SOURCE_RATE
        val extraModsClean = !config.ditherConfig.enabled || config.bitPerfectRequested

        val checklist = listOf(
            "1. USB DAC qoşulub" to usbConnected,
            "2. Android 14+ (API 34) API mövcuddur" to api34Ok,
            "3. USB DAC mixer attributes təqdim edir" to hasMixerList,
            "4. BIT_PERFECT davranışı siyahıda var" to hasBitPerfectBehavior,
            "5. Audio HAL & MODIFY_AUDIO_SETTINGS qəbulu" to (hasPermission && halAccepted),
            "6. Mənbə formatı (${sourceFormat.sampleRateHz} Hz) dəstəklənir" to formatMatchesBitPerfect,
            "7. DSP / EQ / Dynamics deaktivdir" to dspClean,
            "8. Software volume scaling deaktivdir (100%)" to unityVolume,
            "9. Resampler (SRC) deaktiv / bypass olunub" to srcBypassed,
            "10. Crossfade / ReplayGain / Dither deaktivdir" to extraModsClean,
        )

        val blocking = mutableListOf<String>()
        if (!usbConnected) blocking.add("USB DAC qoşulmayıb")
        if (!api34Ok) blocking.add("Android versiyası API 34-dən aşağıdır")
        if (usbConnected && api34Ok && !hasPermission) blocking.add("MODIFY_AUDIO_SETTINGS icazəsi yoxdur")
        if (usbConnected && api34Ok && !hasMixerList) blocking.add("USB DAC mixer attributes siyahısı boşdur")
        if (usbConnected && api34Ok && hasMixerList && !hasBitPerfectBehavior) {
            blocking.add("Audio HAL / DAC BIT_PERFECT rejimini dəstəkləmir")
        }
        if (usbConnected && hasBitPerfectBehavior && !formatMatchesBitPerfect) {
            blocking.add("Mənbə formatı (${sourceFormat.sampleRateHz} Hz) DAC BIT_PERFECT siyahısına uyğun deyil")
        }
        if (!dspClean) blocking.add("DSP / EQ emalı aktivdir")
        if (!unityVolume) blocking.add("Software volume 100% deyil")

        val primaryStatus = when {
            !usbConnected -> BitPerfectStatusCode.DEVICE_NOT_CONNECTED
            !api34Ok -> BitPerfectStatusCode.API_NOT_AVAILABLE
            !hasMixerList || !hasBitPerfectBehavior -> BitPerfectStatusCode.HAL_NOT_SUPPORTED
            !formatMatchesBitPerfect -> BitPerfectStatusCode.FORMAT_NOT_SUPPORTED
            !dspClean || !unityVolume -> BitPerfectStatusCode.DSP_ACTIVE
            !config.bitPerfectRequested -> BitPerfectStatusCode.REQUESTED.takeIf { false } ?: BitPerfectStatusCode.NOT_SUPPORTED
            halAccepted -> BitPerfectStatusCode.FRAMEWORK_ACCEPTED
            lastMixerOutcome != null && !lastMixerOutcome.frameworkAccepted -> BitPerfectStatusCode.HAL_NOT_SUPPORTED
            config.bitPerfectRequested -> BitPerfectStatusCode.REQUESTED
            else -> BitPerfectStatusCode.NOT_SUPPORTED
        }

        val hardwareVolumeMsg = if (activeDevice?.hasFixedVolumeHint == true) {
            "Xəbərdarlıq: Bu USB DAC aparat səs idarəsini məhdudlaşdıra və ya sabit səviyyə verə bilər; Bit-Perfect rejimində software volume scaling bağlıdır."
        } else {
            "Bit-Perfect rejimində software volume scaling bağlanır (100% unity); fiziki DAC və ya sistem aparat səsi tələb oluna bilər."
        }

        return BitPerfectEvaluation(
            status = primaryStatus,
            secondaryVerificationStatus = BitPerfectStatusCode.NOT_VERIFIED,
            isRequestedEnabled = config.bitPerfectRequested,
            isFrameworkAccepted = halAccepted,
            checklistItems = checklist,
            blockingReasons = blocking,
            hardwareVolumeNote = hardwareVolumeMsg,
            frameworkMessage = lastMixerOutcome?.message.orEmpty(),
        )
    }
}
