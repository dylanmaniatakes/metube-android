package cc.tngg.metube

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Renders the Compose trees headlessly so a launch-time crash is caught without a device. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = MeTubeApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class SmokeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun addScreenRenders() {
        compose.setContent { MeTubeTheme { AddScreen {} } }
        compose.onNodeWithText("Add a link").assertIsDisplayed()
        compose.onNodeWithText("Send to MeTube").assertIsDisplayed()
        compose.onNodeWithText("Music").assertIsDisplayed()
        compose.onNodeWithText("FLAC").assertIsDisplayed()
    }

    @Test
    fun videoOptionsSwapTheControlSet() {
        val st = OptionsState(Settings())
        st.type = "video"
        compose.setContent { MeTubeTheme { OptionsForm(st) } }
        compose.onNodeWithText("Quality").assertIsDisplayed()
        compose.onNodeWithText("1080p").assertIsDisplayed()
        compose.onNodeWithText("Container").assertIsDisplayed()
    }

    @Test
    fun settingsScreenRenders() {
        compose.setContent { MeTubeTheme { SettingsScreen {} } }
        compose.onNodeWithText("Server URL").assertIsDisplayed()
        compose.onNodeWithText("Skip the share sheet").assertIsDisplayed()
    }
}
