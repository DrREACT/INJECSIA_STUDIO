package injecsia.pro.audiophile

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import injecsia.pro.core.model.AudiophileConfiguration
import injecsia.pro.core.model.DitherConfig
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.HiResMode
import injecsia.pro.core.model.MixerBehaviorMode
import injecsia.pro.core.model.OutputBitDepthOption
import injecsia.pro.core.model.ResamplerAlgorithm
import injecsia.pro.core.model.ResamplerMode
import injecsia.pro.dsp.DspBuiltInCatalog
import kotlinx.coroutines.flow.first

private val Context.audiophilePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "injecsia_audiophile_prefs",
)

class AudiophilePreferencesStore(context: Context) {

    private val dataStore = context.applicationContext.audiophilePrefsDataStore

    suspend fun loadConfiguration(): AudiophileConfiguration {
        val prefs = dataStore.data.first()
        return AudiophileConfiguration(
            automaticOutputEnabled = prefs[KEY_AUTO_OUTPUT] ?: true,
            manualDeviceKey = prefs[KEY_MANUAL_DEVICE_KEY]?.takeIf { it.isNotBlank() },
            hiResMode = prefs[KEY_HIRES_MODE]?.let { runCatching { HiResMode.valueOf(it) }.getOrNull() }
                ?: HiResMode.AUTOMATIC,
            manualOutputSampleRateHz = prefs[KEY_MANUAL_SR]?.takeIf { it > 0 },
            preferredMixerBehavior = prefs[KEY_MIXER_BEHAVIOR]?.let { runCatching { MixerBehaviorMode.valueOf(it) }.getOrNull() }
                ?: MixerBehaviorMode.DEFAULT,
            bitPerfectRequested = prefs[KEY_BIT_PERFECT_REQ] ?: false,
            resamplerMode = prefs[KEY_RESAMPLER_MODE]?.let { runCatching { ResamplerMode.valueOf(it) }.getOrNull() }
                ?: ResamplerMode.AUTOMATIC,
            resamplerAlgorithm = prefs[KEY_RESAMPLER_ALGO]?.let { runCatching { ResamplerAlgorithm.valueOf(it) }.getOrNull() }
                ?: ResamplerAlgorithm.WINDOWED_SINC_POLYPHASE,
            ditherConfig = DitherConfig(
                enabled = prefs[KEY_DITHER_ENABLED] ?: false,
                tpdfEnabled = prefs[KEY_DITHER_TPDF] ?: true,
                noiseShapingEnabled = prefs[KEY_NOISE_SHAPING] ?: false,
                outputBitDepth = prefs[KEY_OUT_BIT_DEPTH]?.let { runCatching { OutputBitDepthOption.valueOf(it) }.getOrNull() }
                    ?: OutputBitDepthOption.AUTO_FOLLOW_STREAM,
            ),
            dopRequestedWhenSupported = prefs[KEY_DOP_REQUESTED] ?: false,
        )
    }

    suspend fun saveConfiguration(cfg: AudiophileConfiguration) {
        dataStore.edit { prefs ->
            prefs[KEY_AUTO_OUTPUT] = cfg.automaticOutputEnabled
            prefs[KEY_MANUAL_DEVICE_KEY] = cfg.manualDeviceKey.orEmpty()
            prefs[KEY_HIRES_MODE] = cfg.hiResMode.name
            prefs[KEY_MANUAL_SR] = cfg.manualOutputSampleRateHz ?: 0
            prefs[KEY_MIXER_BEHAVIOR] = cfg.preferredMixerBehavior.name
            prefs[KEY_BIT_PERFECT_REQ] = cfg.bitPerfectRequested
            prefs[KEY_RESAMPLER_MODE] = cfg.resamplerMode.name
            prefs[KEY_RESAMPLER_ALGO] = cfg.resamplerAlgorithm.name
            prefs[KEY_DITHER_ENABLED] = cfg.ditherConfig.enabled
            prefs[KEY_DITHER_TPDF] = cfg.ditherConfig.tpdfEnabled
            prefs[KEY_NOISE_SHAPING] = cfg.ditherConfig.noiseShapingEnabled
            prefs[KEY_OUT_BIT_DEPTH] = cfg.ditherConfig.outputBitDepth.name
            prefs[KEY_DOP_REQUESTED] = cfg.dopRequestedWhenSupported
        }
    }

    suspend fun savePreBitPerfectDspSnapshot(config: DspConfiguration?) {
        dataStore.edit { prefs ->
            if (config == null) {
                prefs.remove(KEY_PRE_BP_DSP_SNAPSHOT)
            } else {
                prefs[KEY_PRE_BP_DSP_SNAPSHOT] = DspBuiltInCatalog.encodeConfigurationPayload(config)
            }
        }
    }

    suspend fun loadPreBitPerfectDspSnapshot(): DspConfiguration? {
        val raw = dataStore.data.first()[KEY_PRE_BP_DSP_SNAPSHOT] ?: return null
        return DspBuiltInCatalog.decodeConfigurationPayload(raw)
    }

    companion object {
        private val KEY_AUTO_OUTPUT = booleanPreferencesKey("ap_auto_output")
        private val KEY_MANUAL_DEVICE_KEY = stringPreferencesKey("ap_manual_device_key")
        private val KEY_HIRES_MODE = stringPreferencesKey("ap_hires_mode")
        private val KEY_MANUAL_SR = intPreferencesKey("ap_manual_sr")
        private val KEY_MIXER_BEHAVIOR = stringPreferencesKey("ap_mixer_behavior")
        private val KEY_BIT_PERFECT_REQ = booleanPreferencesKey("ap_bit_perfect_req")
        private val KEY_RESAMPLER_MODE = stringPreferencesKey("ap_resampler_mode")
        private val KEY_RESAMPLER_ALGO = stringPreferencesKey("ap_resampler_algo")
        private val KEY_DITHER_ENABLED = booleanPreferencesKey("ap_dither_enabled")
        private val KEY_DITHER_TPDF = booleanPreferencesKey("ap_dither_tpdf")
        private val KEY_NOISE_SHAPING = booleanPreferencesKey("ap_noise_shaping")
        private val KEY_OUT_BIT_DEPTH = stringPreferencesKey("ap_out_bit_depth")
        private val KEY_DOP_REQUESTED = booleanPreferencesKey("ap_dop_requested")
        private val KEY_PRE_BP_DSP_SNAPSHOT = stringPreferencesKey("ap_pre_bp_dsp_snapshot")
    }
}
