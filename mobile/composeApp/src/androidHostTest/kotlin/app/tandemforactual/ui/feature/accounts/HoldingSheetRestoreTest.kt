package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.SheetRestore
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class HoldingSheetRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var read by mutableStateOf(true)

    private fun show(restoration: StateRestorationTester) {
        restoration.setContent {
            val restore = SheetRestore("household-budget", 1, read, false, true, {}, {})
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HoldingSheet(true, null, "brokerage", "USD", AppState(), "2026-12-23", restore, onDismiss = {}, onSave = { true })
            }
        }
    }

    @Test
    fun aTypedHoldingComesBackAfterTheSystemEndsTheApp() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.onNodeWithContentDescription("Ticker or name").performTextInput("VTI")

        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("VTI").assertExists()
    }

    @Test
    fun savingWaitsForTheRecordsToBeRead() {
        read = false
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.onNodeWithText("Save").assertIsNotEnabled()

        read = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Save").assertIsEnabled()
    }
}
