package injecsia.pro.dsp

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import injecsia.pro.core.model.DspConfiguration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dspPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "injecsia_dsp_prefs",
)

/**
 * Persists active DSP configuration in DataStore so restarting the app or AudioPlaybackService
 * seamlessly restores the last active EQ, PEQ, dynamics, tonal, channel, and profile state.
 */
class DspPreferencesStore(context: Context) {

    private val dataStore = context.applicationContext.dspPrefsDataStore

    val configurationFlow: Flow<DspConfiguration> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_DSP_CONFIG_PAYLOAD]
        if (raw.isNullOrBlank()) {
            DspConfiguration()
        } else {
            DspBuiltInCatalog.decodeConfigurationPayload(raw) ?: DspConfiguration()
        }
    }

    suspend fun loadConfiguration(): DspConfiguration {
        return configurationFlow.first()
    }

    suspend fun saveConfiguration(configuration: DspConfiguration) {
        val payload = DspBuiltInCatalog.encodeConfigurationPayload(configuration)
        dataStore.edit { prefs ->
            prefs[KEY_DSP_CONFIG_PAYLOAD] = payload
        }
    }

    companion object {
        private val KEY_DSP_CONFIG_PAYLOAD = stringPreferencesKey("dsp_active_config_v1")
    }
}
