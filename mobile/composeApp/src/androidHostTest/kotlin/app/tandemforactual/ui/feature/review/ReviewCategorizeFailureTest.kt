package app.tandemforactual.ui.feature.review

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReviewCategorizeFailureTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val month =
        LiveBudgetMonthSummary(
            0,
            0,
            0,
            0,
            listOf(LiveCategoryGroupSummary("g", "Everyday", listOf(LiveCategorySummary("food", "Groceries", 0, 0, 0)))),
        )

    private fun show(
        state: AppState,
        session: TandemMobileSession,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionReviewScreen(
                    state,
                    navigation,
                    session,
                    listOf(
                        TransactionItem("Corner Shop", "", "Nov 19", -1250L, "C", recordId = "t1"),
                        TransactionItem("Book Nook", "", "Nov 20", -2300L, "B", recordId = "t2"),
                    ),
                    month,
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun button(label: String) = composeTestRule.onNode(hasText(label) and hasClickAction())

    @Test
    fun aCategorizationThatFailsPutsTheTransactionBackAndSaysSo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        show(AppState().apply { selectedBudgetId = "b1" }, session)
        button("Categorize").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasText("Groceries") and hasClickAction() and !hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("2 to go").assertExists()
        val notice = session.transactions.undoNotice
        assertEquals(InlineMessageKind.ERROR, notice?.kind)
        assertNull(notice?.undo)
    }

    @Test
    fun readOnlyModeCantCategorize() {
        show(
            AppState().apply {
                selectedBudgetId = "b1"
                readOnlyMode = true
            },
            TandemMobileSession(TandemApiClient(), null, { 0L }),
        )
        button("Categorize").assertIsNotEnabled()
    }
}
