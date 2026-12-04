package injecsia.pro.audiophile

import android.content.Context
import android.hardware.usb.UsbManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import injecsia.pro.core.model.AudiophileOutputDeviceType
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputDeviceInfo

/**
 * Inspects real Android AudioDeviceInfo & UsbManager (read-only metadata)
 * without fabricating unsupported hardware rates, formats, or manufacturer strings.
 */
class AudioCapabilitiesRepository(
    context: Context,
    private val mixerAttributesManager: MixerAttributesManager,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    fun inspectOutputDevice(device: AudioDeviceInfo): OutputDeviceInfo {
        val type = classifyDeviceType(device)
        val isUsb = type == AudiophileOutputDeviceType.USB_C_DAC ||
            type == AudiophileOutputDeviceType.USB_AUDIO_DAC

        val rawProductName = device.productName?.toString()?.trim().orEmpty()
        var manufacturer = "Unknown"
        var productName = rawProductName.ifBlank { "Unknown" }

        if (isUsb) {
            val usbMeta = findMatchingUsbMetadata(rawProductName)
            if (usbMeta != null) {
                manufacturer = usbMeta.first.ifBlank { "Unknown" }
                if (productName == "Unknown" && usbMeta.second.isNotBlank()) {
                    productName = usbMeta.second
                }
            }
        }

        val displayName = when {
            rawProductName.isNotBlank() -> "$rawProductName (${type.labelAz})"
            productName != "Unknown" -> "$productName (${type.labelAz})"
            else -> type.labelAz
        }

        val deviceAddress = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { device.address.trim() }.getOrDefault("")
        } else {
            ""
        }

        val deviceKey = buildString {
            append(type.name)
            append(':')
            if (deviceAddress.isNotBlank()) {
                append(deviceAddress)
            } else if (productName != "Unknown") {
                append(productName)
            } else {
                append("id_").append(device.id)
            }
        }

        val sampleRates = device.sampleRates.filter { it > 0 }.distinct().sorted()
        val encodings = device.encodings.filter { it > 0 }.distinct()
        val encodingLabels = encodings.map(::encodingToLabel)
        val channelCounts = device.channelCounts.filter { it > 0 }.distinct().sorted()
        val channelMasks = device.channelMasks.toList().distinct()

        val mixerAttrs = if (mixerAttributesManager.isApi34Available()) {
            mixerAttributesManager.getSupportedMixerAttributes(device)
        } else {
            emptyList()
        }
        val activeMixer = if (mixerAttributesManager.isApi34Available()) {
            mixerAttributesManager.getPreferredMixerAttributes(device)
        } else {
            null
        }

        val isFixedVol = runCatching { audioManager?.isVolumeFixed == true }.getOrDefault(false)

        return OutputDeviceInfo(
            deviceId = device.id,
            deviceKey = deviceKey,
            deviceName = displayName,
            manufacturer = manufacturer,
            productName = productName,
            deviceType = type,
            isUsbDevice = isUsb,
            supportedSampleRates = sampleRates,
            supportedPcmEncodings = encodings,
            supportedPcmLabels = encodingLabels,
            supportedChannelCounts = channelCounts,
            supportedChannelMasks = channelMasks,
            supportedMixerAttributes = mixerAttrs,
            activeMixerAttribute = activeMixer,
            bitPerfectMixerSupported = mixerAttrs.any { it.mixerBehavior == MixerBehaviorMode.BIT_PERFECT },
            hasFixedVolumeHint = isFixedVol || isUsb,
        )
    }

    private fun findMatchingUsbMetadata(audioProductName: String): Pair<String, String>? {
        val manager = usbManager ?: return null
        val devices = runCatching { manager.deviceList.values }.getOrNull() ?: return null
        if (devices.isEmpty()) return null

        val match = devices.firstOrNull { usb ->
            val pName = usb.productName?.trim().orEmpty()
            audioProductName.isNotBlank() && pName.equals(audioProductName, ignoreCase = true)
        } ?: devices.firstOrNull { usb ->
            // Audio interface class = 1 (USB_CLASS_AUDIO)
            (0 until usb.interfaceCount).any { idx -> usb.getInterface(idx).interfaceClass == 1 }
        } ?: return null

        val mfg = match.manufacturerName?.trim().orEmpty().ifBlank { "Unknown" }
        val prod = match.productName?.trim().orEmpty().ifBlank { "Unknown" }
        return mfg to prod
    }

    companion object {
        fun classifyDeviceType(device: AudioDeviceInfo): AudiophileOutputDeviceType {
            return when (device.type) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudiophileOutputDeviceType.BUILTIN_SPEAKER
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> AudiophileOutputDeviceType.WIRED_HEADPHONES
                AudioDeviceInfo.TYPE_USB_HEADSET -> AudiophileOutputDeviceType.USB_C_DAC
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudiophileOutputDeviceType.USB_AUDIO_DAC
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudiophileOutputDeviceType.BLUETOOTH_HEADPHONES
                AudioDeviceInfo.TYPE_HDMI,
                AudioDeviceInfo.TYPE_HDMI_ARC -> AudiophileOutputDeviceType.HDMI_AUDIO
                else -> {
                    if (Build.VERSION.SDK_INT >= 31) {
                        when (device.type) {
                            AudioDeviceInfo.TYPE_BLE_HEADSET -> return AudiophileOutputDeviceType.BLUETOOTH_HEADPHONES
                            AudioDeviceInfo.TYPE_BLE_SPEAKER -> return AudiophileOutputDeviceType.BLUETOOTH_SPEAKER
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 33 && device.type == AudioDeviceInfo.TYPE_HDMI_EARC) {
                        return AudiophileOutputDeviceType.HDMI_AUDIO
                    }
                    AudiophileOutputDeviceType.OTHER_SYSTEM_OUTPUT
                }
            }
        }

        fun encodingToLabel(encoding: Int): String = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> "8-bit PCM"
            AudioFormat.ENCODING_PCM_16BIT -> "16-bit PCM"
            AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float"
            21 -> "24-bit PCM (Packed)" // AudioFormat.ENCODING_PCM_24BIT_PACKED (API 31+)
            22 -> "32-bit PCM"          // AudioFormat.ENCODING_PCM_32BIT (API 31+)
            AudioFormat.ENCODING_IEC61937 -> "IEC61937"
            AudioFormat.ENCODING_DEFAULT -> "System Default"
            else -> "Encoding #$encoding"
        }

        fun encodingToBitDepth(encoding: Int): Int = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 8
            AudioFormat.ENCODING_PCM_16BIT -> 16
            21 -> 24
            22, AudioFormat.ENCODING_PCM_FLOAT -> 32
            else -> 0
        }

        fun channelMaskToLabel(mask: Int): String = when (mask) {
            AudioFormat.CHANNEL_OUT_MONO -> "Mono (1.0)"
            AudioFormat.CHANNEL_OUT_STEREO -> "Stereo (2.0)"
            AudioFormat.CHANNEL_OUT_QUAD -> "Quad (4.0)"
            AudioFormat.CHANNEL_OUT_5POINT1 -> "5.1 Surround"
            AudioFormat.CHANNEL_OUT_7POINT1_SURROUND -> "7.1 Surround"
            else -> "Mask 0x${mask.toString(16)}"
        }
    }
}
