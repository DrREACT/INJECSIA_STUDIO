package injecsia.pro.core.model

enum class AudioCategoryTab(val route: String) {
    ALL_SONGS("audio/songs"),
    FOLDERS("audio/folders"),
    ARTISTS("audio/artists"),
    ALBUMS("audio/albums"),
    ALBUM_ARTISTS("audio/album_artists"),
    GENRES("audio/genres"),
    FAVORITES("audio/favorites"),
    RECENTLY_PLAYED("audio/recently_played"),
    MOST_PLAYED("audio/most_played"),
    LEAST_PLAYED("audio/least_played"),
    NEVER_PLAYED("audio/never_played"),
    RECENTLY_ADDED("audio/recently_added"),
    PLAYBACK_HISTORY("audio/history"),
}

data class AudioGroupItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val trackCount: Int,
    val artworkTrack: AudioTrack? = null,
    val tracks: List<AudioTrack> = emptyList(),
)
