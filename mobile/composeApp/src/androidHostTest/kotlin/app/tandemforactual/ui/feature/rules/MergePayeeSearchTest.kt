package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class MergePayeeSearchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var target: () -> String? = { null }

    private fun show(count: Int) {
        val payees = (1..count).map { "p$it" to "Shop $it" } + ("keep" to "Corner Bakery")
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val payee = rememberManagePayeeState("budget")
                target = { payee.mergeTargetId }
                if (payee.selectedPayeeId == null) {
                    payee.selectedPayeeId = "p1"
                    payee.mode = MERGE_ACTION
                    payee.sheetVisible = true
                }
                ManagePayeeSheet(payee, payees.first(), payees, "", "", AppState(), navigation, session, rememberCoroutineScope()) {}
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aLongListOfPayeesToMergeIntoCanBeSearched() {
        show(20)

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("bak")
        composeTestRule.onNodeWithText("Shop 2").assertDoesNotExist()
        composeTestRule.onNodeWithText("Corner Bakery").performClick()
        assertEquals("keep", target())
    }

    @Test
    fun aSearchWithNoMatchSaysSo() {
        show(20)

        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("zzz")
        composeTestRule.onNodeWithText("No matching payees").assertExists()
    }

    @Test
    fun aShortListNeedsNoSearch() {
        show(3)

        composeTestRule.onNode(hasSetTextAction()).assertDoesNotExist()
        composeTestRule.onNodeWithText("Corner Bakery").assertExists()
    }
}
