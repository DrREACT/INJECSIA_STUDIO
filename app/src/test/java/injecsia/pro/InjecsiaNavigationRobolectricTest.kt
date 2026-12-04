package injecsia.pro

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import injecsia.pro.navigation.SettingsDestination
import injecsia.pro.navigation.TopLevelDestination
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h1200dp")
class InjecsiaNavigationRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name resource and package match INJECSIA PRO`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("INJECSIA PRO", context.getString(R.string.app_name))
        assertEquals("injecsia.pro", context.packageName)
    }

    @Test
    fun `bottom navigation switches across all four main screens`() {
        composeRule.onNodeWithTag("audio_home_screen").assertIsDisplayed()

        composeRule.onNodeWithTag(TopLevelDestination.VIDEO.testTag).performClick()
        composeRule.onNodeWithTag("video_home_screen").assertIsDisplayed()

        composeRule.onNodeWithTag(TopLevelDestination.EDITOR.testTag).performClick()
        composeRule.onNodeWithTag("editor_home_screen").assertIsDisplayed()

        composeRule.onNodeWithTag(TopLevelDestination.SETTINGS.testTag).performClick()
        composeRule.onNodeWithTag("settings_home_screen").assertIsDisplayed()
    }

    @Test
    fun `all seven settings subsections open dedicated screens and navigate back`() {
        composeRule.onNodeWithTag(TopLevelDestination.SETTINGS.testTag).performClick()
        composeRule.onNodeWithTag("settings_home_screen").assertIsDisplayed()

        val expectedScreenTags = mapOf(
            SettingsDestination.GENERAL to "settings_general_screen",
            SettingsDestination.AUDIO to "settings_audio_screen",
            SettingsDestination.VIDEO to "settings_video_screen",
            SettingsDestination.EDITOR to "settings_editor_screen",
            SettingsDestination.ABOUT to "settings_about_screen",
            SettingsDestination.AUTHOR to "settings_author_screen",
            SettingsDestination.LICENSE to "settings_license_screen",
        )

        val expectedBackTags = mapOf(
            SettingsDestination.GENERAL to "settings_general_screen_back",
            SettingsDestination.AUDIO to "settings_audio_screen_back",
            SettingsDestination.VIDEO to "settings_video_screen_back",
            SettingsDestination.EDITOR to "settings_editor_screen_back",
            SettingsDestination.ABOUT to "settings_about_back",
            SettingsDestination.AUTHOR to "settings_author_back",
            SettingsDestination.LICENSE to "settings_license_back",
        )

        SettingsDestination.entries.forEach { destination ->
            composeRule.onNodeWithTag(destination.testTag).performClick()
            composeRule.onNodeWithTag(expectedScreenTags.getValue(destination)).assertIsDisplayed()
            composeRule.onNodeWithTag(expectedBackTags.getValue(destination)).performClick()
            composeRule.onNodeWithTag("settings_home_screen").assertIsDisplayed()
        }
    }

    @Test
    fun `system back button pops settings detail and returns from tab to audio`() {
        composeRule.onNodeWithTag(TopLevelDestination.SETTINGS.testTag).performClick()
        composeRule.onNodeWithTag(SettingsDestination.LICENSE.testTag).performClick()
        composeRule.onNodeWithTag("settings_license_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_license_empty_container").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_screen").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_home_screen").assertIsDisplayed()
    }
}
