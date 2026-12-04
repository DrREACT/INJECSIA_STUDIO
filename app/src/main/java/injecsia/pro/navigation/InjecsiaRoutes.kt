package injecsia.pro.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.ui.graphics.vector.ImageVector
import injecsia.pro.R

enum class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    AUDIO(
        route = "audio",
        labelRes = R.string.nav_audio,
        selectedIcon = Icons.Filled.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_tab_audio",
    ),
    VIDEO(
        route = "video",
        labelRes = R.string.nav_video,
        selectedIcon = Icons.Filled.Movie,
        unselectedIcon = Icons.Outlined.Movie,
        testTag = "nav_tab_video",
    ),
    EDITOR(
        route = "editor",
        labelRes = R.string.nav_editor,
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_editor",
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
}

enum class SettingsDestination(
    val orderNumber: Int,
    val route: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    val icon: ImageVector,
    val testTag: String,
    val isExperimental: Boolean = false,
) {
    GENERAL(
        orderNumber = 1,
        route = "settings/general",
        titleRes = R.string.settings_general_title,
        descriptionRes = R.string.settings_general_desc,
        icon = Icons.Outlined.Tune,
        testTag = "settings_item_general",
    ),
    AUDIO(
        orderNumber = 2,
        route = "settings/audio",
        titleRes = R.string.settings_audio_title,
        descriptionRes = R.string.settings_audio_desc,
        icon = Icons.Outlined.GraphicEq,
        testTag = "settings_item_audio",
    ),
    VIDEO(
        orderNumber = 3,
        route = "settings/video",
        titleRes = R.string.settings_video_title,
        descriptionRes = R.string.settings_video_desc,
        icon = Icons.Outlined.VideoSettings,
        testTag = "settings_item_video",
    ),
    EDITOR(
        orderNumber = 4,
        route = "settings/editor",
        titleRes = R.string.settings_editor_title,
        descriptionRes = R.string.settings_editor_desc,
        icon = Icons.Outlined.AutoFixHigh,
        testTag = "settings_item_editor",
    ),
    ABOUT(
        orderNumber = 5,
        route = "settings/about",
        titleRes = R.string.settings_about_title,
        descriptionRes = R.string.settings_about_desc,
        icon = Icons.Outlined.Info,
        testTag = "settings_item_about",
    ),
    AUTHOR(
        orderNumber = 6,
        route = "settings/author",
        titleRes = R.string.settings_author_title,
        descriptionRes = R.string.settings_author_desc,
        icon = Icons.Outlined.Person,
        testTag = "settings_item_author",
    ),
    LICENSE(
        orderNumber = 7,
        route = "settings/license",
        titleRes = R.string.settings_license_title,
        descriptionRes = R.string.settings_license_desc,
        icon = Icons.Outlined.VerifiedUser,
        testTag = "settings_item_license",
        isExperimental = true,
    ),
}

const val SETTINGS_HOME_ROUTE = "settings/home"

const val AUDIO_LIBRARY_ROUTE = "audio/library"
const val AUDIO_QUEUE_ROUTE = "audio/queue"
const val AUDIO_NOW_PLAYING_ROUTE = "audio/now_playing"
const val AUDIO_SEARCH_ROUTE = "audio/search"
const val AUDIO_PLAYLISTS_ROUTE = "audio/playlists"
const val AUDIO_PLAYLIST_ID_ARG = "playlistId"
const val AUDIO_PLAYLIST_DETAIL_ROUTE = "audio/playlist/{$AUDIO_PLAYLIST_ID_ARG}"
const val AUDIO_SMART_PLAYLIST_ID_ARG = "smartPlaylistId"
const val AUDIO_SMART_PLAYLIST_DETAIL_ROUTE = "audio/smart_playlist/{$AUDIO_SMART_PLAYLIST_ID_ARG}"
const val AUDIO_GROUP_CATEGORY_ARG = "categoryKey"
const val AUDIO_GROUP_KEY_ARG = "groupKey"
const val AUDIO_GROUP_DETAIL_ROUTE =
    "audio/group/{$AUDIO_GROUP_CATEGORY_ARG}?$AUDIO_GROUP_KEY_ARG={$AUDIO_GROUP_KEY_ARG}"

const val AUDIO_TRACK_URI_ARG = "trackUri"
const val AUDIO_BATCH_URIS_ARG = "trackUris"
const val AUDIO_TAG_EDITOR_ROUTE = "audio/tag_editor?$AUDIO_TRACK_URI_ARG={$AUDIO_TRACK_URI_ARG}"
const val AUDIO_BATCH_TAG_EDITOR_ROUTE = "audio/batch_tag_editor?$AUDIO_BATCH_URIS_ARG={$AUDIO_BATCH_URIS_ARG}"
const val AUDIO_FILE_INFO_ROUTE = "audio/file_info?$AUDIO_TRACK_URI_ARG={$AUDIO_TRACK_URI_ARG}"
const val AUDIO_FILE_MANAGER_ROUTE = "audio/file_manager?$AUDIO_TRACK_URI_ARG={$AUDIO_TRACK_URI_ARG}"
const val AUDIO_TAG_AUDIT_ROUTE = "audio/tag_audit"
const val AUDIO_DSP_ROUTE = "audio/dsp"
const val AUDIO_AUDIOPHILE_ROUTE = "audio/audiophile"
const val AUDIO_PATH_INSPECTOR_ROUTE = "audio/path_inspector"
const val AUDIO_LYRICS_ROUTE = "audio/lyrics"
const val AUDIO_KARAOKE_ROUTE = "audio/karaoke"
const val AUDIO_CUE_ROUTE = "audio/cue"
const val AUDIO_AUDIOBOOKS_ROUTE = "audio/audiobooks"
const val AUDIO_PODCASTS_ROUTE = "audio/podcasts"
const val AUDIO_RADIO_ROUTE = "audio/radio"
const val AUDIO_VISUALIZER_ROUTE = "audio/visualizer"

fun audioGroupDetailRoute(categoryKey: String, groupKey: String): String {
    return "audio/group/${Uri.encode(categoryKey)}?$AUDIO_GROUP_KEY_ARG=${Uri.encode(groupKey)}"
}

fun audioPlaylistDetailRoute(playlistId: Long): String {
    return "audio/playlist/$playlistId"
}

fun audioSmartPlaylistDetailRoute(smartPlaylistId: Long): String {
    return "audio/smart_playlist/$smartPlaylistId"
}

fun audioTagEditorRoute(trackUri: String): String {
    return "audio/tag_editor?$AUDIO_TRACK_URI_ARG=${Uri.encode(trackUri)}"
}

fun audioBatchTagEditorRoute(trackUris: List<String>): String {
    val joined = trackUris.joinToString("\n")
    return "audio/batch_tag_editor?$AUDIO_BATCH_URIS_ARG=${Uri.encode(joined)}"
}

fun audioFileInfoRoute(trackUri: String): String {
    return "audio/file_info?$AUDIO_TRACK_URI_ARG=${Uri.encode(trackUri)}"
}

fun audioFileManagerRoute(trackUri: String? = null): String {
    return if (trackUri.isNullOrBlank()) {
        "audio/file_manager"
    } else {
        "audio/file_manager?$AUDIO_TRACK_URI_ARG=${Uri.encode(trackUri)}"
    }
}
