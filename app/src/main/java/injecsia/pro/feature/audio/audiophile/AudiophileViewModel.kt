package injecsia.pro.feature.audio.audiophile

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.audiophile.AudioOutputManager
import injecsia.pro.audiophile.MixerApplyOutcome
import injecsia.pro.audiophile.ResolvedOutputPlan
import injecsia.pro.core.model.AudioPathInspection
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.AudiophileSettingsSection
import injecsia.pro.core.model.BitPerfectEvaluation
import injecsia.pro.core.model.DsdFileAnalysis
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.OutputDeviceProfile
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.data.audio.AudioModuleProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn

class AudiophileViewModel(
    application: Application,
    private val outputManager: AudioOutputManager,
) : AndroidViewModel(application) {

    val configuration: StateFlow<AudiophileConfiguration> = outputManager.configuration
    val outputDevices: StateFlow<List<OutputDeviceInfo>> = outputManager.outputDevices
    val activeDevice: StateFlow<OutputDeviceInfo?> = outputManager.activeDevice
    val connectedUsbDacs: StateFlow<List<OutputDeviceInfo>> = outputManager.connectedUsbDacs
    val savedDeviceProfiles: StateFlow<List<OutputDeviceProfile>> = outputManager.savedDeviceProfiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val outputPlan: StateFlow<ResolvedOutputPlan> = outputManager.outputPlan
    val bitPerfectEvaluation: StateFlow<BitPerfectEvaluation> = outputManager.bitPerfectEvaluation
    val lastMixerOutcome: StateFlow<MixerApplyOutcome?> = outputManager.lastMixerOutcome
    val pathInspection: StateFlow<AudioPathInspection> = outputManager.pathInspection
    val dsdAnalysis: StateFlow<DsdFileAnalysis?> = outputManager.dsdAnalysis
    val noticeMessage: StateFlow<String?> = outputManager.diagnosticsNotice

    private val _selectedSection = MutableStateFlow(AudiophileSettingsSection.AUTOMATIC_OUTPUT)
    val selectedSection: StateFlow<AudiophileSettingsSection> = _selectedSection.asStateFlow()

    val isApi34Available: Boolean
        get() = outputManager.isApi34Available()

    fun selectSection(section: AudiophileSettingsSection) {
        _selectedSection.value = section
    }

    fun refreshDevices() {
        outputManager.refreshDevicesAndCapabilities()
    }

    fun availableSampleRatesForActiveDevice(): List<Int> =
        outputManager.availableSampleRatesForActiveDevice()

    fun availableBitDepthsForActiveDevice(): List<OutputBitDepthOption> =
        outputManager.availableBitDepthOptionsForActiveDevice()

    fun setAutomaticOutputEnabled(enabled: Boolean) =
        outputManager.setAutomaticOutputEnabled(enabled)

    fun selectOutputDeviceManually(deviceKey: String) =
        outputManager.selectOutputDeviceManually(deviceKey)

    fun setHiResMode(mode: HiResMode) =
        outputManager.setHiResMode(mode)

    fun setManualOutputSampleRate(rateHz: Int?) =
        outputManager.setManualOutputSampleRate(rateHz)

    fun setPreferredMixerBehavior(behavior: MixerBehaviorMode) =
        outputManager.setPreferredMixerBehavior(behavior)

    fun setBitPerfectEnabled(enabled: Boolean) =
        outputManager.setBitPerfectEnabled(enabled)

    fun setResamplerMode(mode: ResamplerMode) =
        outputManager.setResamplerMode(mode)

    fun setResamplerAlgorithm(algorithm: ResamplerAlgorithm) =
        outputManager.setResamplerAlgorithm(algorithm)

    fun setDitherEnabled(enabled: Boolean) =
        outputManager.setDitherEnabled(enabled)

    fun setTpdfEnabled(enabled: Boolean) =
        outputManager.setTpdfEnabled(enabled)

    fun setNoiseShapingEnabled(enabled: Boolean) =
        outputManager.setNoiseShapingEnabled(enabled)

    fun setOutputBitDepth(option: OutputBitDepthOption) =
        outputManager.setOutputBitDepth(option)

    fun setDopRequestedWhenSupported(enabled: Boolean) =
        outputManager.setDopRequestedWhenSupported(enabled)

    fun applyMixerAttributesNow() =
        outputManager.applyMixerAttributesNow()

    fun resetPreferredMixerAttributes() =
        outputManager.resetPreferredMixerAttributes()

    fun saveCurrentDeviceProfile() =
        outputManager.saveCurrentConfigAsDeviceProfile()

    fun deleteDeviceProfile(deviceKey: String) =
        outputManager.deleteDeviceProfile(deviceKey)

    fun dismissNotice() =
        outputManager.dismissNotice()

    fun inspectPickedDsdUri(uri: Uri) {
        val ctx: Context = getApplication()
        val displayName = resolveDisplayName(ctx, uri)
        outputManager.analyzeExternalDsdUri(uri.toString(), displayName)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file.dsf"
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return AudiophileViewModel(
                        application = application,
                        outputManager = deps.audioOutputManager,
                    ) as T
                }
            }
        }
    }
}
