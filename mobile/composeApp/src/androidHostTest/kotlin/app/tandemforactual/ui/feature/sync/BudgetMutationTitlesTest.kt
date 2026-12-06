package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetMutationTitlesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun mutation(
        kind: BudgetReorderKind,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget-1", "scope", kind, "item-1", null, emptyList(), null, payloadJson = payload)

    @Test
    fun theMonthJoinsTheTitleThroughATranslatableTemplate() {
        var titles = emptyList<String>()
        composeTestRule.setContent {
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            titles =
                listOf(
                    budgetMutationChangeTitle(mutation(BudgetReorderKind.RESET_BUDGET_HOLD), "Rent", AppState(), session),
                    budgetMutationChangeTitle(
                        mutation(BudgetReorderKind.RESET_BUDGET_HOLD, """{"month":"2026-03"}"""),
                        "Rent",
                        AppState(),
                        session,
                    ),
                )
        }
        composeTestRule.waitForIdle()

        assertEquals("Release money held for next month", titles[0])
        assertTrue(titles[1].startsWith("Release money held for next month · "), titles[1])
        assertTrue(titles[1].length > titles[0].length + 3, titles[1])
    }

    @Test
    fun anImportIsNamedByItsTransactionCountInTheAppLanguage() {
        var titles = emptyList<String>()
        composeTestRule.setContent {
            val session = TandemMobileSession(TandemApiClient(), null, { 100L })
            titles =
                listOf(
                    """{"transactions":[{}]}""",
                    """{"transactions":[{},{},{}]}""",
                ).map { payload ->
                    val import = mutation(BudgetReorderKind.IMPORT_STATEMENT, payload)
                    budgetMutationChangeTitle(import, budgetMutationItemName(import, null, session), AppState(), session)
                }
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf("Import 1 transaction", "Import 3 transactions"), titles)
    }
}
