package injecsia.pro.feature.audio.audiobook

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import injecsia.pro.advanced.audiobook.AudiobookRepository
import injecsia.pro.core.model.AudiobookBookmark
import injecsia.pro.core.model.AudiobookChapter
import injecsia.pro.core.model.AudiobookItem
import injecsia.pro.core.model.MediaItemCategory
import injecsia.pro.core.model.PlaybackState
import injecsia.pro.data.audio.AudioModuleProvider
import injecsia.pro.data.audio.PlaybackRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AudiobookViewModel(
    application: Application,
    private val audiobookRepository: AudiobookRepository,
    private val playbackRepository: PlaybackRepository,
) : AndroidViewModel(application) {

    val audiobooks: StateFlow<List<AudiobookItem>> = audiobookRepository.allAudiobooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val playbackState: StateFlow<PlaybackState> = playbackRepository.playbackState

    private val _selectedBookId = MutableStateFlow<Long?>(null)
    val selectedBookId: StateFlow<Long?> = _selectedBookId.asStateFlow()

    val selectedChapters: StateFlow<List<AudiobookChapter>> = _selectedBookId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else audiobookRepository.observeChapters(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val selectedBookmarks: StateFlow<List<AudiobookBookmark>> = _selectedBookId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else audiobookRepository.observeBookmarks(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun selectBook(id: Long?) {
        _selectedBookId.value = id
    }

    fun importAudiobookFile(uri: Uri) {
        viewModelScope.launch {
            audiobookRepository.importAudiobookFile(uri)
                .onSuccess { book ->
                    _selectedBookId.value = book.id
                    _notice.value = "\"${book.title}\" audiokitab kitabxanasına əlavə edildi."
                }
                .onFailure { _notice.value = it.localizedMessage ?: "Audiokitab idxal edilə bilmədi." }
        }
    }

    fun importAudiobookFolder(treeUri: Uri) {
        viewModelScope.launch {
            audiobookRepository.importAudiobookFolder(treeUri)
                .onSuccess { book ->
                    _selectedBookId.value = book.id
                    _notice.value = "\"${book.title}\" qovluğu fəsillərlə idxal edildi."
                }
                .onFailure { _notice.value = it.localizedMessage ?: "Qovluq idxal edilə bilmədi." }
        }
    }

    fun playAudiobook(
        book: AudiobookItem,
        chapters: List<AudiobookChapter>,
        startChapterIndex: Int = book.currentChapterIndex,
        startPositionMs: Long = if (startChapterIndex == book.currentChapterIndex) book.lastPositionMs else 0L,
    ) {
        val tracks = audiobookRepository.toPlayableTracks(book, chapters)
        if (tracks.isEmpty()) return
        playbackRepository.playTracks(tracks, startChapterIndex.coerceIn(0, tracks.lastIndex), startPositionMs)
        playbackRepository.setPlaybackSpeed(book.playbackSpeed, preservePitch = true)
    }

    fun setSpeed(book: AudiobookItem, speed: Float) {
        viewModelScope.launch {
            audiobookRepository.updatePlaybackSpeed(book.id, speed)
            val current = playbackState.value.currentTrack
            if (current?.mediaCategory == MediaItemCategory.AUDIOBOOK && current.sourceEntityId == book.id) {
                playbackRepository.setPlaybackSpeed(speed, preservePitch = true)
            }
        }
    }

    fun addBookmarkAtCurrentOrBookPosition(
        book: AudiobookItem,
        chapters: List<AudiobookChapter>,
        name: String,
        note: String,
    ) {
        val state = playbackState.value
        val isPlayingThisBook = state.currentTrack?.mediaCategory == MediaItemCategory.AUDIOBOOK &&
            state.currentTrack.sourceEntityId == book.id
        val chapterIdx = if (isPlayingThisBook) (state.currentTrack?.chapterIndex ?: 0) else book.currentChapterIndex
        val posMs = if (isPlayingThisBook) state.positionMillis else book.lastPositionMs
        val chTitle = chapters.getOrNull(chapterIdx)?.title ?: "Fəsil ${chapterIdx + 1}"
        viewModelScope.launch {
            audiobookRepository.addBookmark(
                audiobookId = book.id,
                chapterIndex = chapterIdx,
                chapterTitle = chTitle,
                positionMs = posMs,
                name = name,
                note = note,
            )
            _notice.value = "Əlfəcin saxlanıldı."
        }
    }

    fun jumpToBookmark(book: AudiobookItem, chapters: List<AudiobookChapter>, bookmark: AudiobookBookmark) {
        playAudiobook(
            book = book,
            chapters = chapters,
            startChapterIndex = bookmark.chapterIndex,
            startPositionMs = bookmark.positionMs,
        )
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch { audiobookRepository.deleteBookmark(bookmarkId) }
    }

    fun updateCategoryAndDetails(book: AudiobookItem, title: String, author: String, narrator: String, category: String) {
        viewModelScope.launch {
            audiobookRepository.updateCategoryAndDetails(book, title, author, narrator, category)
            _notice.value = "Audiokitab məlumatları yeniləndi."
        }
    }

    fun addManualChapter(book: AudiobookItem, title: String, startMs: Long, endMs: Long?) {
        viewModelScope.launch {
            audiobookRepository.addChapterSplit(book, title, startMs, endMs)
            _notice.value = "Yeni fəsil əlavə edildi."
        }
    }

    fun deleteAudiobook(bookId: Long) {
        viewModelScope.launch {
            audiobookRepository.deleteAudiobook(bookId)
            if (_selectedBookId.value == bookId) _selectedBookId.value = null
            _notice.value = "Audiokitab silindi."
        }
    }

    fun clearNotice() { _notice.value = null }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val deps = AudioModuleProvider.get(application)
                return AudiobookViewModel(application, deps.audiobookRepository, deps.playbackRepository) as T
            }
        }
    }
}
