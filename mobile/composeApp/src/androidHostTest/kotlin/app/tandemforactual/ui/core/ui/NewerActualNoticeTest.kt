package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.session.NewerActual
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w800dp-h1200dp")
class NewerActualNoticeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aDismissedNoticeStaysAwayForThatVersionOnly() {
        val state = AppState()
        val newer = NewerActual("27.1.0", "26.12")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                state.undismissed(newer)?.let { NewerActualNotice(it, state) }
            }
        }
        val text =
            "Your server runs Actual 27.1.0, which is newer than the version Tandem was checked with (26.12). " +
                "Some things may differ from Actual."
        composeTestRule.onNodeWithText(text).assertExists()
        composeTestRule.onNodeWithContentDescription("Dismiss message").performClick()
        composeTestRule.onNodeWithText(text).assertDoesNotExist()

        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }
        assertNull(restored.undismissed(newer))
        assertNull(restored.undismissed(null))
        val next = NewerActual("27.2.0", "26.12")
        assertEquals(next, restored.undismissed(next))
    }
}
