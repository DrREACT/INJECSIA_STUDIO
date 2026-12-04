package injecsia.pro

import androidx.compose.ui.unit.dp
import injecsia.pro.core.model.AudioCategoryTab
import injecsia.pro.core.ui.WindowWidthClass
import injecsia.pro.core.ui.calculateWindowWidthClass
import injecsia.pro.data.AppMetadataRepository
import injecsia.pro.domain.GetAppMetadataUseCase
import injecsia.pro.navigation.AUDIO_AUDIOBOOKS_ROUTE
import injecsia.pro.navigation.AUDIO_AUDIOPHILE_ROUTE
import injecsia.pro.navigation.AUDIO_CUE_ROUTE
import injecsia.pro.navigation.AUDIO_DSP_ROUTE
import injecsia.pro.navigation.AUDIO_GROUP_DETAIL_ROUTE
import injecsia.pro.navigation.AUDIO_KARAOKE_ROUTE
import injecsia.pro.navigation.AUDIO_LIBRARY_ROUTE
import injecsia.pro.navigation.AUDIO_LYRICS_ROUTE
import injecsia.pro.navigation.AUDIO_NOW_PLAYING_ROUTE
import injecsia.pro.navigation.AUDIO_PATH_INSPECTOR_ROUTE
import injecsia.pro.navigation.AUDIO_PLAYLISTS_ROUTE
import injecsia.pro.navigation.AUDIO_PLAYLIST_DETAIL_ROUTE
import injecsia.pro.navigation.AUDIO_PODCASTS_ROUTE
import injecsia.pro.navigation.AUDIO_QUEUE_ROUTE
import injecsia.pro.navigation.AUDIO_RADIO_ROUTE
import injecsia.pro.navigation.AUDIO_SEARCH_ROUTE
import injecsia.pro.navigation.AUDIO_SMART_PLAYLIST_DETAIL_ROUTE
import injecsia.pro.navigation.AUDIO_VISUALIZER_ROUTE
import injecsia.pro.navigation.SETTINGS_HOME_ROUTE
import injecsia.pro.navigation.SettingsDestination
import injecsia.pro.navigation.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InjecsiaStructureUnitTest {

    @Test
    fun `top level navigation has exact four sections in fixed order`() {
        assertEquals(
            listOf(
                TopLevelDestination.AUDIO,
                TopLevelDestination.VIDEO,
                TopLevelDestination.EDITOR,
                TopLevelDestination.SETTINGS,
            ),
            TopLevelDestination.entries,
        )
        assertEquals(4, TopLevelDestination.entries.size)
    }

    @Test
    fun `settings has exact seven subsections in fixed order`() {
        assertEquals(
            listOf(
                SettingsDestination.GENERAL,
                SettingsDestination.AUDIO,
                SettingsDestination.VIDEO,
                SettingsDestination.EDITOR,
                SettingsDestination.ABOUT,
                SettingsDestination.AUTHOR,
                SettingsDestination.LICENSE,
            ),
            SettingsDestination.entries,
        )
        assertEquals(7, SettingsDestination.entries.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), SettingsDestination.entries.map { it.orderNumber })
        assertTrue(SettingsDestination.LICENSE.isExperimental)
        SettingsDestination.entries
            .filter { it != SettingsDestination.LICENSE }
            .forEach { assertFalse(it.isExperimental) }
    }

    @Test
    fun `all navigation routes and test tags are unique`() {
        val allRoutes = TopLevelDestination.entries.map { it.route } +
            SettingsDestination.entries.map { it.route } +
            SETTINGS_HOME_ROUTE +
            AUDIO_LIBRARY_ROUTE +
            AUDIO_QUEUE_ROUTE +
            AUDIO_NOW_PLAYING_ROUTE +
            AUDIO_SEARCH_ROUTE +
            AUDIO_PLAYLISTS_ROUTE +
            AUDIO_PLAYLIST_DETAIL_ROUTE +
            AUDIO_SMART_PLAYLIST_DETAIL_ROUTE +
            AUDIO_GROUP_DETAIL_ROUTE +
            AUDIO_DSP_ROUTE +
            AUDIO_AUDIOPHILE_ROUTE +
            AUDIO_PATH_INSPECTOR_ROUTE +
            AUDIO_LYRICS_ROUTE +
            AUDIO_KARAOKE_ROUTE +
            AUDIO_CUE_ROUTE +
            AUDIO_AUDIOBOOKS_ROUTE +
            AUDIO_PODCASTS_ROUTE +
            AUDIO_RADIO_ROUTE +
            AUDIO_VISUALIZER_ROUTE +
            AudioCategoryTab.entries.map { it.route }
        assertEquals(allRoutes.size, allRoutes.distinct().size)
        assertEquals(13, AudioCategoryTab.entries.size)

        val allTestTags = TopLevelDestination.entries.map { it.testTag } +
            SettingsDestination.entries.map { it.testTag }
        assertEquals(allTestTags.size, allTestTags.distinct().size)
    }

    @Test
    fun `app metadata matches INJECSIA PRO and INFECSIA`() {
        val metadata = GetAppMetadataUseCase(AppMetadataRepository()).invoke()
        assertEquals("INJECSIA PRO", metadata.appName)
        assertEquals("injecsia.pro", metadata.packageName)
        assertEquals("INFECSIA", metadata.author)
        assertTrue(metadata.versionName.isNotBlank())
    }

    @Test
    fun `adaptive layout breakpoints map correctly`() {
        assertEquals(WindowWidthClass.Compact, calculateWindowWidthClass(360.dp))
        assertEquals(WindowWidthClass.Compact, calculateWindowWidthClass(599.dp))
        assertEquals(WindowWidthClass.Medium, calculateWindowWidthClass(600.dp))
        assertEquals(WindowWidthClass.Medium, calculateWindowWidthClass(839.dp))
        assertEquals(WindowWidthClass.Expanded, calculateWindowWidthClass(840.dp))
    }
}
