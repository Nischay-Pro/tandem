package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WatchSettingsRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val linking = FakeWatchLinking()
    private var shown = false
    private var status = ""

    private fun show() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWatchLinking provides linking) {
                shown = watchPageShown()
                status = watchRowStatus(AppState().apply { watchSettings = WatchSettings() })
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun withNoWatchLinkedYetTheRowOffersLinkingOne() {
        show()

        assertTrue(shown)
        assertEquals("Link a watch", status)
    }

    @Test
    fun aLinkedWatchShowsInTheStatusAsSoonAsItLinks() {
        show()
        linking.linkedCount.value = 1
        composeTestRule.waitForIdle()
        assertEquals("1 watch linked · Quick add on", status)

        linking.linkedCount.value = 2
        composeTestRule.waitForIdle()
        assertEquals("2 watches linked · Quick add on", status)
    }

    @Test
    fun aDeviceWithoutBluetoothHasNoWatchPage() {
        linking.canLink = false
        show()

        assertFalse(shown)
        assertEquals("Quick add on", status)
    }
}
