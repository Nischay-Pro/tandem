package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.automation.HeldEntry
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeldEntryRowsTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun aRowShowsWhatWasSavedAndAsksBeforeDiscardingIt() {
        val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))
        val reason = UiText.Plain("No such account.")
        val entry = HeldEntry("line", "entry-1", "-12.40", "Corner Café", null, "2026-11-12", retried = true, reason)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HeldEntryRows(listOf(entry), afterOtherRows = false, AppState(), session)
            }
        }
        val summary = hasText("No such account.\nTries again at the next sync.", substring = true)
        composeTestRule.onNode(summary and hasClickAction()).performClick()

        composeTestRule.onNode(hasText("Keep") and hasClickAction()).performClick()
        composeTestRule.onNode(summary and hasClickAction()).performClick()
        composeTestRule.onNode(hasText("Discard") and hasClickAction()).performClick()
        composeTestRule.onNode(hasText("Discard") and hasClickAction()).assertDoesNotExist()
    }
}
