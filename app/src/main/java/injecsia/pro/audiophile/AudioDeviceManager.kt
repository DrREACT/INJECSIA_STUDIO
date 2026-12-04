package injecsia.pro.audiophile

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import injecsia.pro.core.model.AudiophileOutputDeviceType
import injecsia.pro.core.model.OutputDeviceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks all Android audio output devices via AudioDeviceCallback & AudioManager,
 * keeps connected USB DACs & active routed device updated in real time, and avoids raw USB bulk audio takeover.
 */
class AudioDeviceManager(
    context: Context,
    private val capabilitiesRepository: AudioCapabilitiesRepository,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _outputDevices = MutableStateFlow<List<OutputDeviceInfo>>(emptyList())
    val outputDevices: StateFlow<List<OutputDeviceInfo>> = _outputDevices.asStateFlow()

    private val _activeDevice = MutableStateFlow<OutputDeviceInfo?>(null)
    val activeDevice: StateFlow<OutputDeviceInfo?> = _activeDevice.asStateFlow()

    private val _connectedUsbDacs = MutableStateFlow<List<OutputDeviceInfo>>(emptyList())
    val connectedUsbDacs: StateFlow<List<OutputDeviceInfo>> = _connectedUsbDacs.asStateFlow()

    private var rawFrameworkDevices: List<AudioDeviceInfo> = emptyList()
    private var preferredManualDeviceKey: String? = null
    private var callbackRegistered = false
    private val routeChangeListeners = mutableListOf<(OutputDeviceInfo?) -> Unit>()

    init {
        registerCallback()
        refreshDevices()
    }

    fun addOnDeviceChangedListener(listener: (OutputDeviceInfo?) -> Unit) {
        synchronized(routeChangeListeners) {
            routeChangeListeners.add(listener)
        }
    }

    fun setManualDeviceSelection(deviceKey: String?) {
        preferredManualDeviceKey = deviceKey
        refreshDevices()
    }

    fun getRawDeviceByKey(deviceKey: String): AudioDeviceInfo? {
        val targetId = _outputDevices.value.firstOrNull { it.deviceKey == deviceKey }?.deviceId ?: return null
        return rawFrameworkDevices.firstOrNull { it.id == targetId }
    }

    fun getRawActiveDevice(): AudioDeviceInfo? {
        val active = _activeDevice.value ?: return null
        return rawFrameworkDevices.firstOrNull { it.id == active.deviceId }
    }

    fun refreshDevices() {
        val mgr = audioManager ?: return
        val raw = runCatching { mgr.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
            .getOrDefault(emptyList())
        rawFrameworkDevices = raw

        val inspected = raw.map { capabilitiesRepository.inspectOutputDevice(it) }
            // Keep meaningful output endpoints; hide internal earpiece/telephony duplicates unless nothing else
            .filter {
                it.deviceType != AudiophileOutputDeviceType.OTHER_SYSTEM_OUTPUT ||
                    raw.none { r -> r.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            }
            .ifEmpty { raw.map { capabilitiesRepository.inspectOutputDevice(it) } }

        _outputDevices.value = inspected
        _connectedUsbDacs.value = inspected.filter { it.isUsbDevice }

        val manualMatch = preferredManualDeviceKey?.let { key ->
            inspected.firstOrNull { it.deviceKey == key }
        }
        val autoChosen = selectHighestPriorityDevice(inspected)
        val resolved = manualMatch ?: autoChosen
        val changed = _activeDevice.value?.deviceKey != resolved?.deviceKey ||
            _activeDevice.value?.activeMixerAttribute != resolved?.activeMixerAttribute
        _activeDevice.value = resolved

        if (changed) {
            val snapshot = synchronized(routeChangeListeners) { routeChangeListeners.toList() }
            snapshot.forEach { it(resolved) }
        }
    }

    private fun registerCallback() {
        if (callbackRegistered) return
        val mgr = audioManager ?: return
        callbackRegistered = true
        mgr.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDevices()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDevices()
                }
            },
            null,
        )
    }

    private fun selectHighestPriorityDevice(devices: List<OutputDeviceInfo>): OutputDeviceInfo? {
        if (devices.isEmpty()) return null
        val priorityOrder = listOf(
            AudiophileOutputDeviceType.USB_AUDIO_DAC,
            AudiophileOutputDeviceType.USB_C_DAC,
            AudiophileOutputDeviceType.WIRED_HEADPHONES,
            AudiophileOutputDeviceType.HDMI_AUDIO,
            AudiophileOutputDeviceType.BLUETOOTH_HEADPHONES,
            AudiophileOutputDeviceType.BLUETOOTH_SPEAKER,
            AudiophileOutputDeviceType.BUILTIN_SPEAKER,
            AudiophileOutputDeviceType.OTHER_SYSTEM_OUTPUT,
        )
        for (type in priorityOrder) {
            val found = devices.firstOrNull { it.deviceType == type }
            if (found != null) return found
        }
        return devices.firstOrNull()
    }
}
