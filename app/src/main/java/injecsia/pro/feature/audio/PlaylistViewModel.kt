package injecsia.pro.feature.audio

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.core.model.AudioFilterCriteria
import injecsia.pro.core.model.AudioSortOption
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.core.model.PlaylistImportReport
import injecsia.pro.core.model.PlaylistTrackEntry
import injecsia.pro.core.model.SmartPlaylistDefinition
import injecsia.pro.core.model.TrackStatInfo
import injecsia.pro.core.model.UserPlaylist
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.AudioSearchEngine
import injecsia.pro.data.audio.AudioSortFilterEngine
import injecsia.pro.data.audio.MediaLibraryRepository
import injecsia.pro.data.audio.MusicCollectionRepository
import injecsia.pro.data.audio.PlaybackRepository
import injecsia.pro.data.audio.PlaylistRepository
import injecsia.pro.core.model.SearchConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlaylistViewModel(
    application: Application,
    private val playlistRepository: PlaylistRepository,
    private val mediaLibraryRepository: MediaLibraryRepository,
    private val collectionRepository: MusicCollectionRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val playlists: StateFlow<List<UserPlaylist>> = playlistRepository.playlists
    val smartPlaylists: StateFlow<List<SmartPlaylistDefinition>> = playlistRepository.smartPlaylists
    val allLibraryTracks: StateFlow<List<AudioTrack>> = mediaLibraryRepository.allTracks
    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState
    val favoriteUris: StateFlow<Set<String>> = collectionRepository.favoriteUris
    val ratingsByUri: StateFlow<Map<String, Int>> = collectionRepository.ratingsByUri
    val trackStatsByUri: StateFlow<Map<String, TrackStatInfo>> = collectionRepository.trackStatsByUri

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _importReport = MutableStateFlow<PlaylistImportReport?>(null)
    val importReport: StateFlow<PlaylistImportReport?> = _importReport.asStateFlow()

    fun observePlaylist(playlistId: Long): Flow<UserPlaylist?> =
        playlistRepository.observePlaylist(playlistId)

    fun observePlaylistEntries(playlistId: Long): Flow<List<PlaylistTrackEntry>> =
        playlistRepository.observePlaylistEntries(playlistId)

    fun observeSmartPlaylist(smartPlaylistId: Long): Flow<SmartPlaylistDefinition?> =
        playlistRepository.observeSmartPlaylist(smartPlaylistId)

    fun observeSmartPlaylistTracks(smartPlaylistId: Long): Flow<List<AudioTrack>> =
        playlistRepository.observeSmartPlaylistTracks(smartPlaylistId)

    fun filterAndSortPlaylistEntries(
        entries: List<PlaylistTrackEntry>,
        query: String,
        sortOption: AudioSortOption,
        filterCriteria: AudioFilterCriteria,
        isCustomOrder: Boolean,
    ): List<PlaylistTrackEntry> {
        val searchTrimmed = query.trim()
        val searched = if (searchTrimmed.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                val t = entry.track
                if (t != null) {
                    AudioSearchEngine.search(
                        listOf(t),
                        SearchConfig(query = searchTrimmed),
                    ).tracks.isNotEmpty()
                } else {
                    entry.titleSnapshot.contains(searchTrimmed, ignoreCase = true) ||
                        entry.artistSnapshot.contains(searchTrimmed, ignoreCase = true) ||
                        entry.albumSnapshot.contains(searchTrimmed, ignoreCase = true)
                }
            }
        }

        val filtered = if (!filterCriteria.isActive) {
            searched
        } else {
            val availableTracks = searched.mapNotNull { it.track }
            val allowedUris = AudioSortFilterEngine.filterTracks(
                tracks = availableTracks,
                filter = filterCriteria,
                favorites = favoriteUris.value,
                statsMap = trackStatsByUri.value,
            ).mapTo(HashSet()) { it.contentUri }
            searched.filter { it.track != null && it.track.contentUri in allowedUris }
        }

        if (isCustomOrder) return filtered

        val availableTracks = filtered.mapNotNull { it.track }
        val sortedUris = AudioSortFilterEngine.sortTracks(
            tracks = availableTracks,
            sort = sortOption,
            statsMap = trackStatsByUri.value,
            ratingsMap = ratingsByUri.value,
        ).mapIndexed { index, track -> track.contentUri to index }.toMap()

        return filtered.sortedBy { entry ->
            sortedUris[entry.track?.contentUri] ?: Int.MAX_VALUE
        }
    }

    fun createPlaylist(
        name: String,
        description: String,
        allowDuplicates: Boolean,
        initialTracks: List<AudioTrack> = emptyList(),
    ) {
        viewModelScope.launch {
            val id = playlistRepository.createPlaylist(name, description, allowDuplicates, initialTracks)
            if (id > 0L) {
                _statusMessage.value = "\"${name.trim()}\" playlisti yaradıldı."
            }
        }
    }

    fun updatePlaylistDetails(
        playlistId: Long,
        name: String,
        description: String,
        allowDuplicates: Boolean,
    ) {
        playlistRepository.updatePlaylistDetails(playlistId, name, description, allowDuplicates)
        _statusMessage.value = "Playlist məlumatları yeniləndi."
    }

    fun setPlaylistCover(playlistId: Long, coverUri: String?) {
        playlistRepository.setPlaylistCover(playlistId, coverUri)
    }

    fun deletePlaylist(playlistId: Long) {
        playlistRepository.deletePlaylist(playlistId)
        _statusMessage.value = "Playlist silindi (audio fayllar qorundu)."
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<AudioTrack>) {
        viewModelScope.launch {
            val added = playlistRepository.addTracksToPlaylist(playlistId, tracks)
            _statusMessage.value = "$added mahnı playlistə əlavə edildi."
        }
    }

    fun removeEntry(playlistId: Long, entryId: Long) {
        playlistRepository.removeEntryFromPlaylist(playlistId, entryId)
    }

    fun reorderEntry(playlistId: Long, fromIndex: Int, toIndex: Int) {
        playlistRepository.reorderPlaylistTrack(playlistId, fromIndex, toIndex)
    }

    fun relinkPlaylist(playlistId: Long) {
        viewModelScope.launch {
            val relinked = playlistRepository.relinkUnavailableEntries(playlistId)
            _statusMessage.value = if (relinked > 0) {
                "$relinked əlçatmaz mahnı yenidən əlaqələndirildi."
            } else {
                "Yenidən əlaqələndiriləcək uyğun fayl tapılmadı."
            }
        }
    }

    fun exportPlaylist(playlistId: Long, destinationUri: Uri) {
        viewModelScope.launch {
            playlistRepository.exportPlaylistToUri(playlistId, destinationUri)
                .onSuccess { count ->
                    _statusMessage.value = "Playlist export edildi ($count mahnı)."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Export xətası."
                }
        }
    }

    fun importPlaylist(sourceUri: Uri) {
        viewModelScope.launch {
            val report = playlistRepository.importPlaylistFromUri(sourceUri)
            _importReport.value = report
        }
    }

    fun backupAllPlaylists(treeUri: Uri) {
        viewModelScope.launch {
            playlistRepository.backupAllPlaylistsToFolder(treeUri)
                .onSuccess { count ->
                    _statusMessage.value = "$count playlist seçilmiş qovluğa yedəkləndi (.m3u8)."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Yedəkləmə xətası."
                }
        }
    }

    fun saveSmartPlaylist(definition: SmartPlaylistDefinition) {
        viewModelScope.launch {
            playlistRepository.saveSmartPlaylist(definition)
            _statusMessage.value = "Ağıllı playlist saxlanıldı."
        }
    }

    fun deleteSmartPlaylist(id: Long) {
        playlistRepository.deleteSmartPlaylist(id)
        _statusMessage.value = "Ağıllı playlist silindi."
    }

    fun playTracksNow(tracks: List<AudioTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        playbackRepository.playTracks(tracks, startIndex)
    }

    fun playTrackNext(track: AudioTrack) {
        playbackRepository.playTrackNext(track)
        _statusMessage.value = "\"${track.title}\" növbəti mahnı kimi əlavə edildi."
    }

    fun togglePlayPause() = playbackRepository.togglePlayPause()

    fun seekToNext() = playbackRepository.seekToNext()

    fun addTracksToQueue(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        playbackRepository.addTracksToQueue(tracks)
        _statusMessage.value = "${tracks.size} mahnı növbəyə əlavə edildi."
    }

    fun replaceQueueWithTracks(tracks: List<AudioTrack>) {
        if (tracks.isEmpty()) return
        playbackRepository.playTracks(tracks, 0)
        _statusMessage.value = "Növbə playlistlə əvəz olundu."
    }

    fun toggleFavorite(uri: String) = collectionRepository.toggleFavorite(uri)
    fun setRating(uri: String, rating: Int) = collectionRepository.setRating(uri, rating)

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissImportReport() {
        _importReport.value = null
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val deps = AudioModuleProvider.get(application)
                    return PlaylistViewModel(
                        application = application,
                        playlistRepository = deps.playlistRepository,
                        mediaLibraryRepository = deps.mediaLibraryRepository,
                        collectionRepository = deps.collectionRepository,
                        playbackRepository = deps.playbackRepository,
                    ) as T
                }
            }
        }
    }
}
