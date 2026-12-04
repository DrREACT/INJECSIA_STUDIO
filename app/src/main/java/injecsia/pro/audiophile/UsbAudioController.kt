package injecsia.pro.audiophile

import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.AudiophileOutputDeviceType
import injecsia.pro.core.model.DitherConfig
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.OutputDeviceInfo
import injecsia.pro.core.model.OutputDeviceProfile
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.data.local.AudiophileDao
import injecsia.pro.data.local.OutputDeviceProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Manages per-USB-DAC and per-output-device persistent profiles.
 * Guarantees strict deviceKey isolation: a profile created for DAC A is NEVER applied to DAC B.
 */
class UsbAudioController(
    private val audiophileDao: AudiophileDao,
) {

    val allDeviceProfilesFlow: Flow<List<OutputDeviceProfile>> =
        audiophileDao.observeAllDeviceProfiles().map { list -> list.map(::entityToModel) }

    suspend fun getOrCreateProfileForDevice(device: OutputDeviceInfo): OutputDeviceProfile =
        withContext(Dispatchers.IO) {
            val existing = audiophileDao.getProfileByDeviceKey(device.deviceKey)
            if (existing != null) {
                entityToModel(existing)
            } else {
                OutputDeviceProfile(
                    deviceKey = device.deviceKey,
                    deviceName = device.deviceName,
                    deviceType = device.deviceType,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            }
        }

    suspend fun saveProfileForDevice(
        device: OutputDeviceInfo,
        config: AudiophileConfiguration,
        activeSampleRateHz: Int?,
        activeFormatLabel: String,
    ) = withContext(Dispatchers.IO) {
        val entity = OutputDeviceProfileEntity(
            deviceKey = device.deviceKey,
            deviceName = device.deviceName,
            deviceType = device.deviceType.name,
            sampleRatePreferenceHz = config.manualOutputSampleRateHz,
            outputBitDepth = config.ditherConfig.outputBitDepth.name,
            preferredMixerBehavior = config.preferredMixerBehavior.name,
            hiResMode = config.hiResMode.name,
            bitPerfectRequested = config.bitPerfectRequested,
            resamplerMode = config.resamplerMode.name,
            ditherEnabled = config.ditherConfig.enabled,
            tpdfEnabled = config.ditherConfig.tpdfEnabled,
            noiseShapingEnabled = config.ditherConfig.noiseShapingEnabled,
            lastUsedSampleRateHz = activeSampleRateHz,
            lastUsedFormatLabel = activeFormatLabel,
            updatedAtMillis = System.currentTimeMillis(),
        )
        audiophileDao.upsertDeviceProfile(entity)
    }

    suspend fun deleteProfile(deviceKey: String) = withContext(Dispatchers.IO) {
        audiophileDao.deleteDeviceProfile(deviceKey)
    }

    fun applyProfileOntoConfig(
        profile: OutputDeviceProfile,
        current: AudiophileConfiguration,
    ): AudiophileConfiguration {
        return current.copy(
            manualOutputSampleRateHz = profile.sampleRatePreferenceHz,
            preferredMixerBehavior = profile.preferredMixerBehavior,
            hiResMode = profile.hiResMode,
            bitPerfectRequested = profile.bitPerfectRequested,
            resamplerMode = profile.resamplerMode,
            ditherConfig = profile.ditherConfig,
        )
    }

    private fun entityToModel(entity: OutputDeviceProfileEntity): OutputDeviceProfile {
        val type = runCatching { AudiophileOutputDeviceType.valueOf(entity.deviceType) }
            .getOrDefault(AudiophileOutputDeviceType.OTHER_SYSTEM_OUTPUT)
        val outBits = runCatching { OutputBitDepthOption.valueOf(entity.outputBitDepth) }
            .getOrDefault(OutputBitDepthOption.AUTO_FOLLOW_STREAM)
        val mixer = runCatching { MixerBehaviorMode.valueOf(entity.preferredMixerBehavior) }
            .getOrDefault(MixerBehaviorMode.DEFAULT)
        val hiRes = runCatching { HiResMode.valueOf(entity.hiResMode) }
            .getOrDefault(HiResMode.AUTOMATIC)
        val resampler = runCatching { ResamplerMode.valueOf(entity.resamplerMode) }
            .getOrDefault(ResamplerMode.AUTOMATIC)

        return OutputDeviceProfile(
            deviceKey = entity.deviceKey,
            deviceName = entity.deviceName,
            deviceType = type,
            sampleRatePreferenceHz = entity.sampleRatePreferenceHz,
            outputBitDepth = outBits,
            preferredMixerBehavior = mixer,
            hiResMode = hiRes,
            bitPerfectRequested = entity.bitPerfectRequested,
            resamplerMode = resampler,
            ditherConfig = DitherConfig(
                enabled = entity.ditherEnabled,
                tpdfEnabled = entity.tpdfEnabled,
                noiseShapingEnabled = entity.noiseShapingEnabled,
                outputBitDepth = outBits,
            ),
            lastUsedSampleRateHz = entity.lastUsedSampleRateHz,
            lastUsedFormatLabel = entity.lastUsedFormatLabel,
            updatedAtMillis = entity.updatedAtMillis,
        )
    }
}
