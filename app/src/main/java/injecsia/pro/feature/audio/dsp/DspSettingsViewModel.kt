package injecsia.pro.feature.audio.dsp

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.core.model.AudioOutputRouteType
import injecsia.pro.core.model.ChannelControlState
import injecsia.pro.core.model.CompressorState
import injecsia.pro.core.model.DedicatedFiltersState
import injecsia.pro.core.model.DspConfiguration
import injecsia.pro.core.model.DspPreset
import injecsia.pro.core.model.DspProfile
import injecsia.pro.core.model.DspSettingsTab
import injecsia.pro.core.model.DspTelemetrySnapshot
import injecsia.pro.core.model.GraphicBandCount
import injecsia.pro.core.model.LimiterState
import injecsia.pro.core.model.ParametricEqBand
import injecsia.pro.core.model.PeqChannelTarget
import injecsia.pro.core.model.PeqFilterType
import injecsia.pro.core.model.PreampGainState
import injecsia.pro.core.model.SoftClipperState
import injecsia.pro.core.model.TonalControlState
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.dsp.DspBuiltInCatalog
import injecsia.pro.dsp.DspEngine
import injecsia.pro.dsp.DspPresetRepository
import injecsia.pro.dsp.DspProfileManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class DspSettingsViewModel(
    application: Application,
    private val dspEngine: DspEngine,
    private val presetRepository: DspPresetRepository,
    private val profileManager: DspProfileManager,
) : AndroidViewModel(application) {

    val configuration: StateFlow<DspConfiguration> = profileManager.configuration
    val presets: StateFlow<List<DspPreset>> = presetRepository.presetsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val profiles: StateFlow<List<DspProfile>> = profileManager.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _selectedTab = MutableStateFlow(DspSettingsTab.EQUALIZER)
    val selectedTab: StateFlow<DspSettingsTab> = _selectedTab.asStateFlow()

    private val _telemetry = MutableStateFlow(dspEngine.getTelemetrySnapshot())
    val telemetry: StateFlow<DspTelemetrySnapshot> = _telemetry.asStateFlow()

    private val _curveFrequencies = MutableStateFlow(DEFAULT_CURVE_FREQS)
    private val _compositeCurveDb = MutableStateFlow(List(DEFAULT_CURVE_FREQS.size) { 0f })
    val compositeCurveDb: StateFlow<List<Float>> = _compositeCurveDb.asStateFlow()
    val curveFrequenciesHz: List<Double> get() = _curveFrequencies.value

    private val _selectedPeqBandId = MutableStateFlow<Long?>(null)
    val selectedPeqBandId: StateFlow<Long?> = _selectedPeqBandId.asStateFlow()

    private val _noticeMessage = MutableStateFlow<String?>(null)
    val noticeMessage: StateFlow<String?> = _noticeMessage.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = dspEngine.getTelemetrySnapshot()
                delay(120L)
            }
        }
        viewModelScope.launch {
            configuration.collect {
                recomputeCurve()
            }
        }
    }

    fun selectTab(tab: DspSettingsTab) {
        _selectedTab.value = tab
    }

    fun clearNotice() {
        _noticeMessage.value = null
    }

    fun refreshRoute() {
        profileManager.refreshDetectedAudioRoute()
        _telemetry.value = dspEngine.getTelemetrySnapshot()
    }

    fun toggleDspEnabled(enabled: Boolean) {
        updateConfig(configuration.value.copy(dspEnabled = enabled))
    }

    fun toggleBypass(bypass: Boolean) {
        updateConfig(configuration.value.copy(bypassActive = bypass))
    }

    fun toggleGraphicEqEnabled(enabled: Boolean) {
        updateConfig(configuration.value.copy(graphicEqEnabled = enabled))
    }

    fun setGraphicBandCount(target: GraphicBandCount) {
        val current = configuration.value
        if (current.graphicBandCount == target) return
        val resampled = DspBuiltInCatalog.resampleGraphicBands(current.graphicBands, target)
        updateConfig(
            current.copy(
                graphicBandCount = target,
                graphicBands = resampled,
                activePresetName = "${current.activePresetName} *",
            ),
        )
    }

    fun updateGraphicBandGain(index: Int, gainDb: Float) {
        val current = configuration.value
        val updated = current.graphicBands.map { band ->
            if (band.index == index) band.copy(gainDb = gainDb.coerceIn(-12f, 12f)) else band
        }
        updateConfig(current.copy(graphicBands = updated, activePresetId = null, activePresetName = "Custom"))
    }

    fun toggleGraphicBandEnabled(index: Int) {
        val current = configuration.value
        val updated = current.graphicBands.map { band ->
            if (band.index == index) band.copy(enabled = !band.enabled) else band
        }
        updateConfig(current.copy(graphicBands = updated, activePresetId = null, activePresetName = "Custom"))
    }

    fun resetGraphicEqToFlat() {
        val current = configuration.value
        updateConfig(
            current.copy(
                graphicBands = DspConfiguration.defaultGraphicBands(current.graphicBandCount),
                activePresetId = 1L,
                activePresetName = "Flat",
            ),
        )
    }

    fun toggleParametricEqEnabled(enabled: Boolean) {
        updateConfig(configuration.value.copy(parametricEqEnabled = enabled))
    }

    fun selectPeqBand(bandId: Long?) {
        _selectedPeqBandId.value = bandId
    }

    fun addParametricBand() {
        val current = configuration.value
        if (current.parametricBands.size >= DspConfiguration.USER_MAX_PEQ_BANDS) {
            _noticeMessage.value = "Maksimum ${DspConfiguration.USER_MAX_PEQ_BANDS} parametrik band əlavə edilə bilər."
            return
        }
        val nextId = (current.parametricBands.maxOfOrNull { it.id } ?: 0L) + 1L
        val defaultFreqs = listOf(120f, 500f, 1000f, 3200f, 8500f, 60f, 250f, 2000f, 6000f, 12000f)
        val freq = defaultFreqs.getOrElse(current.parametricBands.size) { 1000f }
        val newBand = ParametricEqBand(
            id = nextId,
            frequencyHz = freq,
            gainDb = 0f,
            qFactor = 1.414f,
            filterType = PeqFilterType.PEAKING,
            enabled = true,
            channelTarget = PeqChannelTarget.ALL,
        )
        _selectedPeqBandId.value = nextId
        updateConfig(
            current.copy(
                parametricEqEnabled = true,
                parametricBands = current.parametricBands + newBand,
            ),
        )
    }

    fun removeParametricBand(bandId: Long) {
        val current = configuration.value
        val nextList = current.parametricBands.filterNot { it.id == bandId }
        if (_selectedPeqBandId.value == bandId) {
            _selectedPeqBandId.value = nextList.firstOrNull()?.id
        }
        updateConfig(current.copy(parametricBands = nextList))
    }

    fun updateParametricBand(updatedBand: ParametricEqBand) {
        val current = configuration.value
        val safeBand = updatedBand.copy(
            frequencyHz = updatedBand.frequencyHz.coerceIn(10f, 24000f),
            gainDb = updatedBand.gainDb.coerceIn(-24f, 24f),
            qFactor = updatedBand.qFactor.coerceIn(0.1f, 24f),
        )
        val nextList = current.parametricBands.map { if (it.id == safeBand.id) safeBand else it }
        updateConfig(current.copy(parametricBands = nextList))
    }

    fun updatePreamp(preamp: PreampGainState) {
        val safe = preamp.copy(
            preampDb = preamp.preampDb.coerceIn(-24f, 12f),
            eqPreampDb = preamp.eqPreampDb.coerceIn(-24f, 12f),
            inputGainDb = preamp.inputGainDb.coerceIn(-24f, 12f),
            outputGainDb = preamp.outputGainDb.coerceIn(-24f, 12f),
        )
        updateConfig(configuration.value.copy(preamp = safe))
    }

    fun updateTonal(tonal: TonalControlState) {
        updateConfig(configuration.value.copy(tonal = tonal))
    }

    fun updateChannel(channel: ChannelControlState) {
        updateConfig(configuration.value.copy(channel = channel))
    }

    fun updateCompressor(compressor: CompressorState) {
        updateConfig(configuration.value.copy(compressor = compressor))
    }

    fun updateLimiter(limiter: LimiterState) {
        updateConfig(configuration.value.copy(limiter = limiter))
    }

    fun updateSoftClipper(softClipper: SoftClipperState) {
        updateConfig(configuration.value.copy(softClipper = softClipper))
    }

    fun updateFilters(filters: DedicatedFiltersState) {
        updateConfig(configuration.value.copy(filters = filters))
    }

    fun applyPreset(preset: DspPreset) {
        val next = DspBuiltInCatalog.presetToConfiguration(preset, configuration.value)
        updateConfig(next)
        _noticeMessage.value = "\"${preset.name}\" preseti tətbiq edildi."
    }

    fun saveCurrentAsPreset(name: String) {
        viewModelScope.launch {
            val id = presetRepository.saveUserPreset(name, configuration.value)
            updateConfig(configuration.value.copy(activePresetId = id, activePresetName = name.trim().ifBlank { "Custom Preset" }))
            _noticeMessage.value = "Preset saxlanıldı."
        }
    }

    fun renamePreset(id: Long, newName: String) {
        viewModelScope.launch {
            if (presetRepository.renamePreset(id, newName)) {
                _noticeMessage.value = "Preset adı dəyişdirildi."
            }
        }
    }

    fun duplicatePreset(preset: DspPreset) {
        viewModelScope.launch {
            presetRepository.duplicatePreset(preset)
            _noticeMessage.value = "Preset kopyalandı."
        }
    }

    fun deleteCustomPreset(id: Long) {
        viewModelScope.launch {
            presetRepository.deleteCustomPreset(id)
            _noticeMessage.value = "İstifadəçi preseti silindi."
        }
    }

    fun resetBuiltInPreset(id: Long) {
        viewModelScope.launch {
            presetRepository.resetBuiltInPreset(id)
            presetRepository.getPresetById(id)?.let { applyPreset(it) }
            _noticeMessage.value = "Preset zavod dəyərlərinə sıfırlandı."
        }
    }

    fun exportCurrentPreset(uri: Uri, name: String) {
        viewModelScope.launch {
            val res = presetRepository.exportPresetToUri(uri, name, configuration.value)
            _noticeMessage.value = if (res.isSuccess) {
                "Preset ixrac edildi."
            } else {
                res.exceptionOrNull()?.message ?: "İxrac uğursuz oldu."
            }
        }
    }

    fun importPreset(uri: Uri) {
        viewModelScope.launch {
            val res = presetRepository.importPresetFromUri(uri, "İdxal Preset")
            res.onSuccess { imported ->
                applyPreset(imported)
                _noticeMessage.value = "\"${imported.name}\" idxal və tətbiq edildi."
            }.onFailure { err ->
                _noticeMessage.value = err.message ?: "İdxal uğursuz oldu."
            }
        }
    }

    fun setAutoProfileSwitching(enabled: Boolean) {
        updateConfig(configuration.value.copy(autoProfileSwitchEnabled = enabled))
    }

    fun selectManualProfile(routeType: AudioOutputRouteType) {
        profileManager.selectManualProfile(routeType)
        _noticeMessage.value = "${routeType.labelAz} profili seçildi."
    }

    fun updateProfilePresetLink(
        routeType: AudioOutputRouteType,
        preset: DspPreset,
        autoSwitch: Boolean,
    ) {
        viewModelScope.launch {
            profileManager.updateProfileLink(routeType, preset.id, preset.name, autoSwitch)
            _noticeMessage.value = "${routeType.labelAz} -> ${preset.name} əlaqələndirildi."
        }
    }

    private fun updateConfig(newConfig: DspConfiguration) {
        profileManager.updateConfiguration(newConfig)
        recomputeCurve()
        _telemetry.value = dspEngine.getTelemetrySnapshot()
    }

    private fun recomputeCurve() {
        _compositeCurveDb.value = dspEngine.computeFrequencyResponseCurveDb(_curveFrequencies.value)
    }

    companion object {
        val DEFAULT_CURVE_FREQS: List<Double> = List(72) { idx ->
            val minLog = kotlin.math.ln(20.0)
            val maxLog = kotlin.math.ln(20_000.0)
            kotlin.math.exp(minLog + (idx.toDouble() / 71.0) * (maxLog - minLog))
        }

        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return DspSettingsViewModel(
                        application = application,
                        dspEngine = deps.dspEngine,
                        presetRepository = deps.dspPresetRepository,
                        profileManager = deps.dspProfileManager,
                    ) as T
                }
            }
        }
    }
}
