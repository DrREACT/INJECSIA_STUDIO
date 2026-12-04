package injecsia.pro.advanced

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import injecsia.pro.core.model.LyricsAppearanceConfig
import injecsia.pro.core.model.LyricsFontFamilyChoice
import injecsia.pro.core.model.VisualizerMode
import injecsia.pro.core.model.VisualizerSettings
import injecsia.pro.core.model.VisualizerThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.advancedAudioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "injecsia_advanced_audio_prefs",
)

class AdvancedAudioPreferencesStore(context: Context) {
    private val dataStore = context.applicationContext.advancedAudioDataStore

    val lyricsAppearance: Flow<LyricsAppearanceConfig> = dataStore.data.map { prefs ->
        LyricsAppearanceConfig(
            fontSizeSp = prefs[KEY_LYRICS_FONT_SIZE] ?: 18f,
            fontFamily = runCatching {
                LyricsFontFamilyChoice.valueOf(prefs[KEY_LYRICS_FONT_FAMILY] ?: LyricsFontFamilyChoice.SANS.name)
            }.getOrDefault(LyricsFontFamilyChoice.SANS),
            textColorArgb = prefs[KEY_LYRICS_TEXT_COLOR] ?: 0xFFE2E8F0L,
            activeColorArgb = prefs[KEY_LYRICS_ACTIVE_COLOR] ?: 0xFF38BDF8L,
            backgroundColorArgb = prefs[KEY_LYRICS_BG_COLOR] ?: 0xFF0F172AL,
            autoScroll = prefs[KEY_LYRICS_AUTO_SCROLL] ?: true,
            fullscreenMode = prefs[KEY_LYRICS_FULLSCREEN] ?: false,
            landscapeSplitMode = prefs[KEY_LYRICS_LANDSCAPE] ?: false,
        )
    }

    val visualizerSettings: Flow<VisualizerSettings> = dataStore.data.map { prefs ->
        VisualizerSettings(
            enabled = prefs[KEY_VIS_ENABLED] ?: false,
            activeMode = runCatching {
                VisualizerMode.valueOf(prefs[KEY_VIS_MODE] ?: VisualizerMode.SPECTRUM_ANALYZER.name)
            }.getOrDefault(VisualizerMode.SPECTRUM_ANALYZER),
            barCount = prefs[KEY_VIS_BAR_COUNT] ?: 48,
            sensitivity = prefs[KEY_VIS_SENSITIVITY] ?: 1.0f,
            smoothingFactor = prefs[KEY_VIS_SMOOTHING] ?: 0.65f,
            peakFalloffSpeed = prefs[KEY_VIS_FALLOFF] ?: 0.04f,
            targetFps = prefs[KEY_VIS_FPS] ?: 45,
            minFreqHz = prefs[KEY_VIS_MIN_FREQ] ?: 20,
            maxFreqHz = prefs[KEY_VIS_MAX_FREQ] ?: 20000,
            showGridAndLabels = prefs[KEY_VIS_GRID] ?: true,
            gradientEnabled = prefs[KEY_VIS_GRADIENT] ?: true,
            alpha = prefs[KEY_VIS_ALPHA] ?: 0.92f,
            rotationSpeed = prefs[KEY_VIS_ROTATION] ?: 0.5f,
            animSpeed = prefs[KEY_VIS_ANIM_SPEED] ?: 1.0f,
            themePreset = runCatching {
                VisualizerThemePreset.valueOf(prefs[KEY_VIS_THEME] ?: VisualizerThemePreset.NEON_BLUE.name)
            }.getOrDefault(VisualizerThemePreset.NEON_BLUE),
            customPrimaryArgb = prefs[KEY_VIS_PRIMARY_COLOR] ?: 0xFF38BDF8L,
            customSecondaryArgb = prefs[KEY_VIS_SECONDARY_COLOR] ?: 0xFF818CF8L,
            fullscreenMode = prefs[KEY_VIS_FULLSCREEN] ?: false,
        )
    }

    val radioAutoReconnect: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[KEY_RADIO_AUTO_RECONNECT] ?: true
    }

    suspend fun saveLyricsAppearance(config: LyricsAppearanceConfig) {
        dataStore.edit { prefs ->
            prefs[KEY_LYRICS_FONT_SIZE] = config.fontSizeSp
            prefs[KEY_LYRICS_FONT_FAMILY] = config.fontFamily.name
            prefs[KEY_LYRICS_TEXT_COLOR] = config.textColorArgb
            prefs[KEY_LYRICS_ACTIVE_COLOR] = config.activeColorArgb
            prefs[KEY_LYRICS_BG_COLOR] = config.backgroundColorArgb
            prefs[KEY_LYRICS_AUTO_SCROLL] = config.autoScroll
            prefs[KEY_LYRICS_FULLSCREEN] = config.fullscreenMode
            prefs[KEY_LYRICS_LANDSCAPE] = config.landscapeSplitMode
        }
    }

    suspend fun saveVisualizerSettings(settings: VisualizerSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_VIS_ENABLED] = settings.enabled
            prefs[KEY_VIS_MODE] = settings.activeMode.name
            prefs[KEY_VIS_BAR_COUNT] = settings.barCount
            prefs[KEY_VIS_SENSITIVITY] = settings.sensitivity
            prefs[KEY_VIS_SMOOTHING] = settings.smoothingFactor
            prefs[KEY_VIS_FALLOFF] = settings.peakFalloffSpeed
            prefs[KEY_VIS_FPS] = settings.targetFps
            prefs[KEY_VIS_MIN_FREQ] = settings.minFreqHz
            prefs[KEY_VIS_MAX_FREQ] = settings.maxFreqHz
            prefs[KEY_VIS_GRID] = settings.showGridAndLabels
            prefs[KEY_VIS_GRADIENT] = settings.gradientEnabled
            prefs[KEY_VIS_ALPHA] = settings.alpha
            prefs[KEY_VIS_ROTATION] = settings.rotationSpeed
            prefs[KEY_VIS_ANIM_SPEED] = settings.animSpeed
            prefs[KEY_VIS_THEME] = settings.themePreset.name
            prefs[KEY_VIS_PRIMARY_COLOR] = settings.customPrimaryArgb
            prefs[KEY_VIS_SECONDARY_COLOR] = settings.customSecondaryArgb
            prefs[KEY_VIS_FULLSCREEN] = settings.fullscreenMode
        }
    }

    suspend fun setRadioAutoReconnect(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_RADIO_AUTO_RECONNECT] = enabled
        }
    }

    companion object {
        private val KEY_LYRICS_FONT_SIZE = floatPreferencesKey("lyrics_font_size")
        private val KEY_LYRICS_FONT_FAMILY = stringPreferencesKey("lyrics_font_family")
        private val KEY_LYRICS_TEXT_COLOR = longPreferencesKey("lyrics_text_color")
        private val KEY_LYRICS_ACTIVE_COLOR = longPreferencesKey("lyrics_active_color")
        private val KEY_LYRICS_BG_COLOR = longPreferencesKey("lyrics_bg_color")
        private val KEY_LYRICS_AUTO_SCROLL = booleanPreferencesKey("lyrics_auto_scroll")
        private val KEY_LYRICS_FULLSCREEN = booleanPreferencesKey("lyrics_fullscreen")
        private val KEY_LYRICS_LANDSCAPE = booleanPreferencesKey("lyrics_landscape")

        private val KEY_VIS_ENABLED = booleanPreferencesKey("vis_enabled")
        private val KEY_VIS_MODE = stringPreferencesKey("vis_mode")
        private val KEY_VIS_BAR_COUNT = intPreferencesKey("vis_bar_count")
        private val KEY_VIS_SENSITIVITY = floatPreferencesKey("vis_sensitivity")
        private val KEY_VIS_SMOOTHING = floatPreferencesKey("vis_smoothing")
        private val KEY_VIS_FALLOFF = floatPreferencesKey("vis_falloff")
        private val KEY_VIS_FPS = intPreferencesKey("vis_fps")
        private val KEY_VIS_MIN_FREQ = intPreferencesKey("vis_min_freq")
        private val KEY_VIS_MAX_FREQ = intPreferencesKey("vis_max_freq")
        private val KEY_VIS_GRID = booleanPreferencesKey("vis_grid")
        private val KEY_VIS_GRADIENT = booleanPreferencesKey("vis_gradient")
        private val KEY_VIS_ALPHA = floatPreferencesKey("vis_alpha")
        private val KEY_VIS_ROTATION = floatPreferencesKey("vis_rotation")
        private val KEY_VIS_ANIM_SPEED = floatPreferencesKey("vis_anim_speed")
        private val KEY_VIS_THEME = stringPreferencesKey("vis_theme")
        private val KEY_VIS_PRIMARY_COLOR = longPreferencesKey("vis_primary_color")
        private val KEY_VIS_SECONDARY_COLOR = longPreferencesKey("vis_secondary_color")
        private val KEY_VIS_FULLSCREEN = booleanPreferencesKey("vis_fullscreen")

        private val KEY_RADIO_AUTO_RECONNECT = booleanPreferencesKey("radio_auto_reconnect")
    }
}
