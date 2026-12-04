package injecsia.pro.advanced.radio

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import injecsia.pro.advanced.AdvancedAudioPreferencesStore
import injecsia.pro.core.model.AudioSourceType
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.RadioLiveStatus
import injecsia.pro.core.model.RadioStation
import injecsia.pro.core.model.RadioStreamFormat
import injecsia.pro.data.local.RadioDao
import injecsia.pro.data.local.RadioHistoryEntity
import injecsia.pro.data.local.RadioStationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class RadioRepository(
    context: Context,
    private val radioDao: RadioDao,
    private val preferencesStore: AdvancedAudioPreferencesStore,
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    val allStations: Flow<List<RadioStation>> = radioDao.observeAllStations().map { list ->
        list.map { it.toDomain() }
    }

    val favoriteStations: Flow<List<RadioStation>> = radioDao.observeFavoriteStations().map { list ->
        list.map { it.toDomain() }
    }

    val recentStations: Flow<List<RadioStation>> = radioDao.observeRecentStations().map { list ->
        list.map { it.toDomain() }
    }

    val radioHistory: Flow<List<RadioHistoryEntity>> = radioDao.observeRadioHistory()

    val autoReconnectEnabled: Flow<Boolean> = preferencesStore.radioAutoReconnect

    private val _liveStatus = MutableStateFlow(RadioLiveStatus(isNetworkOnline = queryIsOnline()))
    val liveStatus: StateFlow<RadioLiveStatus> = _liveStatus.asStateFlow()

    init {
        registerNetworkMonitor()
    }

    suspend fun saveStation(
        id: Long = 0L,
        name: String,
        streamUrl: String,
        category: String = "Ümumi",
        country: String = "",
        bitrateKbps: Int? = null,
        codecHint: RadioStreamFormat = RadioStreamFormat.AUTO,
        homepageUrl: String = "",
    ): Result<RadioStation> = runCatching {
        val cleanUrl = streamUrl.trim()
        require(cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
            "Radio axın URL-i http:// və ya https:// ilə başlamalıdır."
        }
        val cleanName = name.trim().ifBlank { cleanUrl.substringAfter("://").substringBefore('/') }
        val existingByUrl = if (id == 0L) radioDao.getStationByUrl(cleanUrl) else radioDao.getStationById(id)
        val entity = RadioStationEntity(
            id = existingByUrl?.id ?: id,
            name = cleanName,
            streamUrl = cleanUrl,
            category = category.trim().ifBlank { "Ümumi" },
            country = country.trim(),
            bitrateKbps = bitrateKbps,
            codecHint = codecHint.name,
            homepageUrl = homepageUrl.trim(),
            isFavorite = existingByUrl?.isFavorite ?: false,
            lastPlayedAtMillis = existingByUrl?.lastPlayedAtMillis,
            playCount = existingByUrl?.playCount ?: 0,
        )
        val savedId = radioDao.upsertStation(entity).let { inserted ->
            if (entity.id > 0L) entity.id else inserted
        }
        radioDao.getStationById(savedId)!!.toDomain()
    }

    suspend fun deleteStation(stationId: Long) {
        radioDao.deleteStation(stationId)
        if (_liveStatus.value.activeStation?.id == stationId) {
            clearLivePlayback()
        }
    }

    suspend fun toggleFavorite(station: RadioStation) {
        radioDao.setFavorite(station.id, !station.isFavorite)
    }

    suspend fun recordStationPlay(station: RadioStation) {
        val now = System.currentTimeMillis()
        radioDao.recordStationPlay(station.id, now)
        radioDao.insertRadioHistory(
            RadioHistoryEntity(
                stationId = station.id,
                stationName = station.name,
                streamUrl = station.streamUrl,
                streamMetadataTitle = "",
                playedAtMillis = now,
            ),
        )
        _liveStatus.value = _liveStatus.value.copy(
            activeStation = station.copy(lastPlayedAtMillis = now, playCount = station.playCount + 1),
            isBuffering = true,
            isStreaming = false,
            isReconnecting = false,
            reconnectAttempt = 0,
            streamTitle = null,
            streamArtist = null,
            hasStreamMetadata = false,
            errorMessage = if (!_liveStatus.value.isNetworkOnline) {
                "İnternet bağlantısı yoxdur. Canlı radio üçün şəbəkə tələb olunur."
            } else {
                null
            },
        )
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        preferencesStore.setRadioAutoReconnect(enabled)
    }

    fun reportStreamState(
        isPlaying: Boolean,
        isBuffering: Boolean,
        errorMessage: String? = null,
    ) {
        if (_liveStatus.value.activeStation == null) return
        _liveStatus.value = _liveStatus.value.copy(
            isStreaming = isPlaying,
            isBuffering = isBuffering,
            isReconnecting = false,
            errorMessage = errorMessage,
        )
    }

    fun reportReconnecting(attempt: Int, reason: String) {
        if (_liveStatus.value.activeStation == null) return
        _liveStatus.value = _liveStatus.value.copy(
            isStreaming = false,
            isBuffering = true,
            isReconnecting = true,
            reconnectAttempt = attempt,
            errorMessage = reason,
        )
    }

    /**
     * Strictly accepts live metadata extracted from Icecast / Shoutcast / ID3 stream headers.
     * Never falls back to stale local track metadata.
     */
    fun reportStreamMetadata(streamTitle: String?, streamArtist: String?) {
        val active = _liveStatus.value.activeStation ?: return
        val cleanTitle = streamTitle?.trim()?.takeIf { it.isNotBlank() && it != active.name }
        val cleanArtist = streamArtist?.trim()?.takeIf { it.isNotBlank() }
        val hasRealMeta = cleanTitle != null || cleanArtist != null
        _liveStatus.value = _liveStatus.value.copy(
            streamTitle = cleanTitle,
            streamArtist = cleanArtist,
            hasStreamMetadata = hasRealMeta,
        )
    }

    fun clearLivePlayback() {
        _liveStatus.value = RadioLiveStatus(isNetworkOnline = queryIsOnline())
    }

    fun toPlayableTrack(station: RadioStation): AudioTrack {
        val mime = when (station.codecHint) {
            RadioStreamFormat.MP3 -> "audio/mpeg"
            RadioStreamFormat.AAC -> "audio/aac"
            RadioStreamFormat.OGG -> "audio/ogg"
            RadioStreamFormat.FLAC -> "audio/flac"
            RadioStreamFormat.AUTO -> "audio/*"
        }
        return AudioTrack(
            id = "radio://${station.id}",
            contentUri = station.streamUrl,
            title = station.name,
            artist = station.category,
            album = "Canlı İnternet Radio",
            albumArtist = station.country,
            genre = station.category,
            durationMillis = 0L,
            fileSizeBytes = 0L,
            mimeType = mime,
            displayName = station.name,
            dateAddedSeconds = System.currentTimeMillis() / 1000L,
            trackNumber = 1,
            folderName = "İnternet Radio",
            folderKey = "radio_${station.category}",
            sourceType = AudioSourceType.SAF,
            mediaCategory = MediaItemCategory.RADIO,
            sourceEntityId = station.id,
        )
    }

    private fun queryIsOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkMonitor() {
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        _liveStatus.value = _liveStatus.value.copy(isNetworkOnline = true)
                    }

                    override fun onLost(network: Network) {
                        _liveStatus.value = _liveStatus.value.copy(
                            isNetworkOnline = queryIsOnline(),
                            errorMessage = if (!queryIsOnline() && _liveStatus.value.activeStation != null) {
                                "Şəbəkə bağlantısı kəsildi. Offline dinləmə dəstəklənmir."
                            } else {
                                _liveStatus.value.errorMessage
                            },
                        )
                    }
                },
            )
        }
    }

    private fun RadioStationEntity.toDomain() = RadioStation(
        id = id,
        name = name,
        streamUrl = streamUrl,
        category = category,
        country = country,
        bitrateKbps = bitrateKbps,
        codecHint = runCatching { RadioStreamFormat.valueOf(codecHint) }.getOrDefault(RadioStreamFormat.AUTO),
        homepageUrl = homepageUrl,
        isFavorite = isFavorite,
        lastPlayedAtMillis = lastPlayedAtMillis,
        playCount = playCount,
    )
}
