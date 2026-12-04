package injecsia.pro.dsp

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspProfile
import injecsia.pro.data.local.DspDao
import injecsia.pro.data.local.DspProfileEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Manages DSP Output Route Profiles (Built-in Speaker, Wired Headphones, USB DAC,
 * Bluetooth Headphones, Bluetooth Speaker, Other Output) and listens to Android
 * AudioDeviceCallback route changes safely without claiming unverified codec/model specs.
 */
class DspProfileManager(
    context: Context,
    private val dspDao: DspDao,
    private val presetRepository: DspPresetRepository,
    private val preferencesStore: DspPreferencesStore,
    private val dspEngine: DspEngine,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _configuration = MutableStateFlow(DspConfiguration())
    val configuration: StateFlow<DspConfiguration> = _configuration.asStateFlow()

    val profilesFlow: Flow<List<DspProfile>> = dspDao.observeAllProfiles().map { list ->
        if (list.isEmpty()) {
            DspBuiltInCatalog.defaultProfiles()
        } else {
            AudioOutputRouteType.entries.map { route ->
                val found = list.firstOrNull { it.routeType == route.name }
                if (found != null) {
                    DspProfile(
                        routeType = route,
                        name = found.name,
                        autoSwitchEnabled = found.autoSwitchEnabled,
                        linkedPresetId = found.linkedPresetId,
                        linkedPresetName = found.linkedPresetName,
                    )
                } else {
                    DspBuiltInCatalog.defaultProfiles().first { it.routeType == route }
                }
            }
        }
    }

    private var audioDeviceCallbackRegistered = false
    private var lastDetectedRoute: AudioOutputRouteType? = null

    init {
        scope.launch {
            presetRepository.ensureBuiltInsSeeded()
            ensureDefaultProfilesSeeded()
            val restored = preferencesStore.loadConfiguration()
            _configuration.value = restored
            dspEngine.updateConfiguration(restored)
            registerAudioRouteMonitor()
        }
    }

    suspend fun ensureDefaultProfilesSeeded() = withContext(Dispatchers.IO) {
        val defaults = DspBuiltInCatalog.defaultProfiles().map {
            DspProfileEntity(
                routeType = it.routeType.name,
                name = it.name,
                autoSwitchEnabled = it.autoSwitchEnabled,
                linkedPresetId = it.linkedPresetId,
                linkedPresetName = it.linkedPresetName,
            )
        }
        dspDao.insertProfiles(defaults)
    }

    fun updateConfiguration(newConfig: DspConfiguration) {
        _configuration.value = newConfig
        dspEngine.updateConfiguration(newConfig)
        scope.launch(Dispatchers.IO) {
            preferencesStore.saveConfiguration(newConfig)
        }
    }

    suspend fun updateProfileLink(
        routeType: AudioOutputRouteType,
        linkedPresetId: Long?,
        linkedPresetName: String,
        autoSwitchEnabled: Boolean,
    ) = withContext(Dispatchers.IO) {
        dspDao.upsertProfile(
            DspProfileEntity(
                routeType = routeType.name,
                name = routeType.labelAz,
                autoSwitchEnabled = autoSwitchEnabled,
                linkedPresetId = linkedPresetId,
                linkedPresetName = linkedPresetName,
            ),
        )
    }

    fun selectManualProfile(routeType: AudioOutputRouteType) {
        scope.launch {
            applyProfileForRoute(routeType, forceApply = true)
        }
    }

    private suspend fun applyProfileForRoute(routeType: AudioOutputRouteType, forceApply: Boolean) {
        val current = _configuration.value
        if (!forceApply && !current.autoProfileSwitchEnabled) {
            updateConfiguration(current.copy(activeProfileRoute = routeType))
            return
        }
        val profile = withContext(Dispatchers.IO) { dspDao.getProfile(routeType.name) }
        val shouldSwitchPreset = forceApply || (profile?.autoSwitchEnabled != false)
        if (!shouldSwitchPreset || profile?.linkedPresetId == null) {
            updateConfiguration(current.copy(activeProfileRoute = routeType))
            return
        }
        val preset = presetRepository.getPresetById(profile.linkedPresetId)
        val nextCfg = if (preset != null) {
            DspBuiltInCatalog.presetToConfiguration(preset, current).copy(activeProfileRoute = routeType)
        } else {
            current.copy(activeProfileRoute = routeType)
        }
        updateConfiguration(nextCfg)
    }

    fun refreshDetectedAudioRoute() {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val (route, desc) = classifyOutputDevices(outputs)
        dspEngine.setDetectedAudioRoute(route, desc)
        if (lastDetectedRoute != route) {
            val previous = lastDetectedRoute
            lastDetectedRoute = route
            if (previous != null && _configuration.value.autoProfileSwitchEnabled) {
                scope.launch {
                    applyProfileForRoute(route, forceApply = false)
                }
            }
        }
    }

    private fun registerAudioRouteMonitor() {
        if (audioDeviceCallbackRegistered) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioDeviceCallbackRegistered = true
        refreshDetectedAudioRoute()
        audioManager.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDetectedAudioRoute()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshDetectedAudioRoute()
                }
            },
            null,
        )
    }

    companion object {
        fun classifyOutputDevices(devices: Array<AudioDeviceInfo>): Pair<AudioOutputRouteType, String> {
            // Priority order: USB DAC -> Wired Headphones -> Bluetooth Headphones -> Bluetooth Speaker -> Built-in Speaker -> Other
            val usb = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
            if (usb != null) {
                val label = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio cihazı"
                return AudioOutputRouteType.USB_DAC to "$label (model məlumatı OS-dən asılıdır)"
            }

            val wired = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
            }
            if (wired != null) {
                return AudioOutputRouteType.WIRED_HEADPHONES to "Simli qulaqlıq çıxışı"
            }

            val btA2dp = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
            if (btA2dp != null) {
                val name = btA2dp.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth audio"
                return AudioOutputRouteType.BLUETOOTH_HEADPHONES to "$name (codec cihazdan asılıdır)"
            }

            if (Build.VERSION.SDK_INT >= 31) {
                val bleSpeaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER }
                if (bleSpeaker != null) {
                    return AudioOutputRouteType.BLUETOOTH_SPEAKER to "BLE Dinamik"
                }
            }

            val speaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (speaker != null) {
                return AudioOutputRouteType.BUILT_IN_SPEAKER to "Daxili telefon dinamiki"
            }

            return AudioOutputRouteType.OTHER_OUTPUT to "Digər / xarici çıxış marşrutu"
        }
    }
}
