package cc.tngg.metube

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A fresh install has no server, so the app must open on setup — never on a
 * downloads screen pointed at somebody else's instance.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = MeTubeApp::class, qualifiers = "w411dp-h891dp-xxhdpi")
class FirstRunTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun blankServerOpensSetupInsteadOfTheApp() {
        compose.onNodeWithText("Connect to MeTube").assertIsDisplayed()
        compose.onNodeWithText("Server address").assertIsDisplayed()
    }
}
