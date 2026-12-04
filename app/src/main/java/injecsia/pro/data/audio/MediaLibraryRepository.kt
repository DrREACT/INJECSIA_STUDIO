package injecsia.pro.data.audio

import android.content.Context
import android.net.Uri
import injecsia.pro.core.model.AudioGroupItem
import injecsia.pro.core.model.AudioTrack
import injecsia.pro.core.model.ScanRoot
import injecsia.pro.core.model.ScanStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

class MediaLibraryRepository(
    context: Context,
    private val persistenceStore: PlaybackPersistenceStore,
    private val mediaStoreDataSource: MediaStoreAudioDataSource = MediaStoreAudioDataSource(context),
    private val safDataSource: SafAudioDataSource = SafAudioDataSource(context),
    private val scanner: AudioScanner = AudioScanner(context, mediaStoreDataSource, safDataSource),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _allTracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val allTracks: StateFlow<List<AudioTrack>> = _allTracks.asStateFlow()

    private val _scanRoots = MutableStateFlow<List<ScanRoot>>(emptyList())
    val scanRoots: StateFlow<List<ScanRoot>> = _scanRoots.asStateFlow()

    private val _scanStatus = MutableStateFlow(ScanStatus())
    val scanStatus: StateFlow<ScanStatus> = _scanStatus.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(mediaStoreDataSource.hasAudioPermission())
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var scanJob: Job? = null

    val filteredTracks: StateFlow<List<AudioTrack>> = combine(
        _allTracks,
        _searchQuery,
    ) { tracks, query ->
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(trimmed, ignoreCase = true) ||
                    track.artist.contains(trimmed, ignoreCase = true) ||
                    track.album.contains(trimmed, ignoreCase = true)
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val folders: StateFlow<List<AudioGroupItem>> = _allTracks
        .combine(_searchQuery) { tracks, query ->
            groupTracks(filterByQuery(tracks, query), keySelector = { it.folderKey }, titleSelector = { it.folderName })
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val artists: StateFlow<List<AudioGroupItem>> = _allTracks
        .combine(_searchQuery) { tracks, query ->
            groupTracks(
                filterByQuery(tracks, query),
                keySelector = { it.artist.lowercase() },
                titleSelector = { it.artist },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val albums: StateFlow<List<AudioGroupItem>> = _allTracks
        .combine(_searchQuery) { tracks, query ->
            groupAlbums(filterByQuery(tracks, query))
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val albumArtists: StateFlow<List<AudioGroupItem>> = _allTracks
        .combine(_searchQuery) { tracks, query ->
            groupTracks(
                filterByQuery(tracks, query),
                keySelector = { it.albumArtist.lowercase() },
                titleSelector = { it.albumArtist },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val genres: StateFlow<List<AudioGroupItem>> = _allTracks
        .combine(_searchQuery) { tracks, query ->
            groupTracks(
                filterByQuery(tracks, query),
                keySelector = { it.genre.lowercase() },
                titleSelector = { it.genre },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    init {
        scope.launch {
            val savedRoots = persistenceStore.getSafTreeUris()
            _scanRoots.value = safDataSource.resolveScanRoots(savedRoots)
            if (_hasAudioPermission.value || savedRoots.isNotEmpty()) {
                rescanLibrary()
            }
        }
    }

    fun refreshPermissionState() {
        val granted = mediaStoreDataSource.hasAudioPermission()
        val changed = granted != _hasAudioPermission.value
        _hasAudioPermission.value = granted
        if (changed && granted) {
            rescanLibrary()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addSafFolder(treeUri: Uri): Boolean {
        val persisted = safDataSource.takePersistablePermission(treeUri)
        if (!persisted) return false
        scope.launch {
            persistenceStore.addSafTreeUri(treeUri.toString())
            val saved = persistenceStore.getSafTreeUris()
            _scanRoots.value = safDataSource.resolveScanRoots(saved)
            rescanLibrary()
        }
        return true
    }

    fun removeSafFolder(treeUriString: String) {
        scope.launch {
            safDataSource.releasePersistablePermission(Uri.parse(treeUriString))
            persistenceStore.removeSafTreeUri(treeUriString)
            val saved = persistenceStore.getSafTreeUris()
            _scanRoots.value = safDataSource.resolveScanRoots(saved)
            rescanLibrary()
        }
    }

    fun rescanLibrary() {
        scanJob?.cancel()
        scanJob = scope.launch {
            _hasAudioPermission.value = mediaStoreDataSource.hasAudioPermission()
            val savedRoots = persistenceStore.getSafTreeUris()
            runCatching {
                scanner.scanAll(savedRoots) { progress ->
                    _scanStatus.value = progress
                }
            }.onSuccess { outcome ->
                _allTracks.value = outcome.tracks
                _scanRoots.value = outcome.roots
                _scanStatus.value = outcome.status
            }.onFailure { error ->
                _scanStatus.value = _scanStatus.value.copy(
                    isScanning = false,
                    lastError = error.localizedMessage ?: "Skan zamanı xəta baş verdi.",
                )
            }
        }
    }

    fun updateTrackInMemory(oldUri: String, updatedTrack: AudioTrack) {
        val current = _allTracks.value.toMutableList()
        val idx = current.indexOfFirst { it.contentUri == oldUri || it.contentUri == updatedTrack.contentUri }
        if (idx >= 0) {
            current[idx] = updatedTrack
        } else {
            current.add(updatedTrack)
        }
        _allTracks.value = current.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    fun removeTracksInMemory(uris: Set<String>) {
        if (uris.isEmpty()) return
        _allTracks.value = _allTracks.value.filterNot { it.contentUri in uris }
    }

    fun getTracksForGroup(categoryKey: String, groupKey: String): List<AudioTrack> {
        return when (categoryKey) {
            "folders" -> folders.value.firstOrNull { it.key == groupKey }?.tracks.orEmpty()
            "artists" -> artists.value.firstOrNull { it.key == groupKey }?.tracks.orEmpty()
            "albums" -> albums.value.firstOrNull { it.key == groupKey }?.tracks.orEmpty()
            "album_artists" -> albumArtists.value.firstOrNull { it.key == groupKey }?.tracks.orEmpty()
            "genres" -> genres.value.firstOrNull { it.key == groupKey }?.tracks.orEmpty()
            else -> emptyList()
        }
    }

    private fun filterByQuery(tracks: List<AudioTrack>, query: String): List<AudioTrack> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return tracks
        return tracks.filter { track ->
            track.title.contains(trimmed, ignoreCase = true) ||
                track.artist.contains(trimmed, ignoreCase = true) ||
                track.album.contains(trimmed, ignoreCase = true)
        }
    }

    private fun groupTracks(
        tracks: List<AudioTrack>,
        keySelector: (AudioTrack) -> String,
        titleSelector: (AudioTrack) -> String,
    ): List<AudioGroupItem> {
        return tracks
            .groupBy(keySelector)
            .map { (key, groupTracks) ->
                val sorted = groupTracks.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                val title = titleSelector(sorted.first())
                AudioGroupItem(
                    key = key,
                    title = title,
                    subtitle = "${sorted.size} mahnı",
                    trackCount = sorted.size,
                    artworkTrack = sorted.firstOrNull(),
                    tracks = sorted,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }

    private fun groupAlbums(tracks: List<AudioTrack>): List<AudioGroupItem> {
        return tracks
            .groupBy { "${it.album.lowercase()}|${it.albumArtist.lowercase()}" }
            .map { (key, groupTracks) ->
                val sorted = groupTracks.sortedWith(
                    compareBy<AudioTrack> { it.trackNumber.takeIf { n -> n > 0 } ?: Int.MAX_VALUE }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                )
                val first = sorted.first()
                AudioGroupItem(
                    key = key,
                    title = first.album,
                    subtitle = "${first.albumArtist} • ${sorted.size} mahnı",
                    trackCount = sorted.size,
                    artworkTrack = first,
                    tracks = sorted,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }
}
