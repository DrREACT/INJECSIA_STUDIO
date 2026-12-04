package injecsia.pro.audiophile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import injecsia.pro.core.model.AudiophileMixerAttributeInfo
import injecsia.pro.core.model.MixerBehaviorMode

data class MixerApplyOutcome(
    val apiSupported: Boolean,
    val hasModifyAudioPermission: Boolean,
    val frameworkAccepted: Boolean,
    val appliedAttribute: AudiophileMixerAttributeInfo?,
    val message: String,
)

/**
 * Safely interfaces with Android 14 (API 34+) AudioMixerAttributes APIs.
 * On API 24–33, never touches API 34 framework symbols and returns clear fallback results.
 */
class MixerAttributesManager(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val musicAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    fun isApi34Available(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    fun hasModifyAudioSettingsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.MODIFY_AUDIO_SETTINGS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getSupportedMixerAttributes(device: AudioDeviceInfo): List<AudiophileMixerAttributeInfo> {
        if (!isApi34Available() || audioManager == null) return emptyList()
        return Api34Impl.getSupported(audioManager, musicAttributes, device)
    }

    fun getPreferredMixerAttributes(device: AudioDeviceInfo): AudiophileMixerAttributeInfo? {
        if (!isApi34Available() || audioManager == null) return null
        return Api34Impl.getPreferred(audioManager, musicAttributes, device)
    }

    fun applyPreferredMixerAttributes(
        device: AudioDeviceInfo,
        targetSampleRateHz: Int?,
        targetEncoding: Int?,
        preferredBehavior: MixerBehaviorMode,
    ): MixerApplyOutcome {
        if (!isApi34Available() || audioManager == null) {
            return MixerApplyOutcome(
                apiSupported = false,
                hasModifyAudioPermission = hasModifyAudioSettingsPermission(),
                frameworkAccepted = false,
                appliedAttribute = null,
                message = "API 34+ mövcud deyil (Android 24–33 standart output yolu istifadə olunur).",
            )
        }
        if (!hasModifyAudioSettingsPermission()) {
            return MixerApplyOutcome(
                apiSupported = true,
                hasModifyAudioPermission = false,
                frameworkAccepted = false,
                appliedAttribute = null,
                message = "MODIFY_AUDIO_SETTINGS icazəsi verilməyib.",
            )
        }

        val supported = Api34Impl.getSupported(audioManager, musicAttributes, device)
        if (supported.isEmpty()) {
            return MixerApplyOutcome(
                apiSupported = true,
                hasModifyAudioPermission = true,
                frameworkAccepted = false,
                appliedAttribute = null,
                message = "Bu cihaz üçün sistem tərəfindən AudioMixerAttributes siyahısı təqdim edilmədi.",
            )
        }

        val candidatesByBehavior = supported.filter { it.mixerBehavior == preferredBehavior }
        val pool = if (candidatesByBehavior.isNotEmpty()) {
            candidatesByBehavior
        } else if (preferredBehavior == MixerBehaviorMode.BIT_PERFECT) {
            return MixerApplyOutcome(
                apiSupported = true,
                hasModifyAudioPermission = true,
                frameworkAccepted = false,
                appliedAttribute = null,
                message = "Audio HAL / USB DAC BIT_PERFECT mikser davranışını dəstəkləmir.",
            )
        } else {
            supported
        }

        val chosen = pool.firstOrNull { attr ->
            val rateMatch = targetSampleRateHz == null || attr.sampleRateHz == targetSampleRateHz
            val encMatch = targetEncoding == null || attr.encoding == targetEncoding
            rateMatch && encMatch
        } ?: pool.firstOrNull { attr ->
            targetSampleRateHz == null || attr.sampleRateHz == targetSampleRateHz
        } ?: pool.first()

        return Api34Impl.setPreferred(audioManager, musicAttributes, device, chosen)
    }

    fun clearPreferredMixerAttributes(device: AudioDeviceInfo): Boolean {
        if (!isApi34Available() || audioManager == null || !hasModifyAudioSettingsPermission()) {
            return false
        }
        return Api34Impl.clearPreferred(audioManager, musicAttributes, device)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34Impl {
        fun getSupported(
            audioManager: AudioManager,
            musicAttrs: AudioAttributes,
            device: AudioDeviceInfo,
        ): List<AudiophileMixerAttributeInfo> {
            return runCatching {
                val preferred = runCatching {
                    audioManager.getPreferredMixerAttributes(musicAttrs, device)
                }.getOrNull()

                audioManager.getSupportedMixerAttributes(device).map { raw ->
                    val fmt = raw.format
                    val isPref = preferred != null &&
                        preferred.mixerBehavior == raw.mixerBehavior &&
                        preferred.format.sampleRate == fmt.sampleRate &&
                        preferred.format.encoding == fmt.encoding &&
                        preferred.format.channelMask == fmt.channelMask
                    toModel(raw, isPref)
                }
            }.getOrDefault(emptyList())
        }

        fun getPreferred(
            audioManager: AudioManager,
            musicAttrs: AudioAttributes,
            device: AudioDeviceInfo,
        ): AudiophileMixerAttributeInfo? {
            return runCatching {
                audioManager.getPreferredMixerAttributes(musicAttrs, device)?.let { toModel(it, true) }
            }.getOrNull()
        }

        fun setPreferred(
            audioManager: AudioManager,
            musicAttrs: AudioAttributes,
            device: AudioDeviceInfo,
            chosen: AudiophileMixerAttributeInfo,
        ): MixerApplyOutcome {
            return runCatching {
                val format = AudioFormat.Builder()
                    .setSampleRate(chosen.sampleRateHz)
                    .setEncoding(chosen.encoding)
                    .setChannelMask(chosen.channelMask)
                    .build()
                val behaviorInt = if (chosen.mixerBehavior == MixerBehaviorMode.BIT_PERFECT) {
                    AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
                } else {
                    AudioMixerAttributes.MIXER_BEHAVIOR_DEFAULT
                }
                val mixerAttrs = AudioMixerAttributes.Builder(format)
                    .setMixerBehavior(behaviorInt)
                    .build()
                val accepted = audioManager.setPreferredMixerAttributes(musicAttrs, device, mixerAttrs)
                val readBack = getPreferred(audioManager, musicAttrs, device)
                MixerApplyOutcome(
                    apiSupported = true,
                    hasModifyAudioPermission = true,
                    frameworkAccepted = accepted,
                    appliedAttribute = readBack ?: if (accepted) chosen.copy(isPreferred = true) else null,
                    message = if (accepted) {
                        "Framework sorğunu qəbul etdi: ${chosen.sampleRateHz} Hz • ${chosen.encodingLabel} • ${chosen.mixerBehavior.name}"
                    } else {
                        "Android AudioManager setPreferredMixerAttributes sorğunu rədd etdi."
                    },
                )
            }.getOrElse { err ->
                MixerApplyOutcome(
                    apiSupported = true,
                    hasModifyAudioPermission = true,
                    frameworkAccepted = false,
                    appliedAttribute = null,
                    message = "Mixer tətbiq xətası: ${err.message ?: "naməlum"}",
                )
            }
        }

        fun clearPreferred(
            audioManager: AudioManager,
            musicAttrs: AudioAttributes,
            device: AudioDeviceInfo,
        ): Boolean {
            return runCatching {
                audioManager.clearPreferredMixerAttributes(musicAttrs, device)
            }.getOrDefault(false)
        }

        private fun toModel(
            attr: AudioMixerAttributes,
            isPreferred: Boolean,
        ): AudiophileMixerAttributeInfo {
            val fmt = attr.format
            val behavior = if (attr.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT) {
                MixerBehaviorMode.BIT_PERFECT
            } else {
                MixerBehaviorMode.DEFAULT
            }
            return AudiophileMixerAttributeInfo(
                sampleRateHz = fmt.sampleRate,
                encoding = fmt.encoding,
                encodingLabel = AudioCapabilitiesRepository.encodingToLabel(fmt.encoding),
                channelMask = fmt.channelMask,
                channelMaskLabel = AudioCapabilitiesRepository.channelMaskToLabel(fmt.channelMask),
                mixerBehavior = behavior,
                isPreferred = isPreferred,
            )
        }
    }
}
