package injecsia.pro.feature.audio.radio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.radio.RadioRepository
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.RadioLiveStatus
import injecsia.pro.core.model.RadioStation
import injecsia.pro.core.model.RadioStreamFormat
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import injecsia.pro.data.local.RadioHistoryEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RadioViewModel(
    application: Application,
    private val radioRepository: RadioRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val allStations: StateFlow<List<RadioStation>> = radioRepository.allStations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val recentStations: StateFlow<List<RadioStation>> = radioRepository.recentStations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val radioHistory: StateFlow<List<RadioHistoryEntity>> = radioRepository.radioHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val liveStatus: StateFlow<RadioLiveStatus> = radioRepository.liveStatus
    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    val autoReconnect: StateFlow<Boolean> = radioRepository.autoReconnectEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), true)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("Hamısı")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    val filteredStations: StateFlow<List<RadioStation>> = combine(
        allStations,
        _searchQuery,
        _selectedCategory,
        _favoritesOnly,
    ) { stations, query, cat, favOnly ->
        val q = query.trim().lowercase()
        stations.filter { station ->
            val catOk = cat == "Hamısı" || station.category.equals(cat, ignoreCase = true)
            val favOk = !favOnly || station.isFavorite
            val queryOk = q.isEmpty() ||
                station.name.lowercase().contains(q) ||
                station.category.lowercase().contains(q) ||
                station.country.lowercase().contains(q)
            catOk && favOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun updateSearchQuery(q: String) { _searchQuery.value = q }
    fun selectCategory(cat: String) { _selectedCategory.value = cat }
    fun toggleFavoritesOnly() { _favoritesOnly.value = !_favoritesOnly.value }

    fun saveStation(
        id: Long = 0L,
        name: String,
        streamUrl: String,
        category: String,
        country: String,
        bitrateKbps: Int?,
        codecHint: RadioStreamFormat,
    ) {
        viewModelScope.launch {
            radioRepository.saveStation(
                id = id,
                name = name,
                streamUrl = streamUrl,
                category = category,
                country = country,
                bitrateKbps = bitrateKbps,
                codecHint = codecHint,
            ).onSuccess {
                _notice.value = "\"${it.name}\" stansiyası saxlanıldı."
            }.onFailure {
                _notice.value = it.localizedMessage ?: "Stansiya saxlanılmadı."
            }
        }
    }

    fun playStation(station: RadioStation) {
        viewModelScope.launch {
            radioRepository.recordStationPlay(station)
            playbackRepository.playTracks(listOf(radioRepository.toPlayableTrack(station)), 0, 0L)
        }
    }

    fun stopRadio() {
        playbackRepository.stopPlayback()
        radioRepository.clearLivePlayback()
    }

    fun toggleFavorite(station: RadioStation) {
        viewModelScope.launch { radioRepository.toggleFavorite(station) }
    }

    fun deleteStation(station: RadioStation) {
        viewModelScope.launch {
            radioRepository.deleteStation(station.id)
            _notice.value = "Radio stansiyası silindi."
        }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { radioRepository.setAutoReconnect(enabled) }
    }

    fun clearNotice() { _notice.value = null }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return RadioViewModel(application, deps.radioRepository, deps.playbackRepository) as T
            }
        }
    }
}
