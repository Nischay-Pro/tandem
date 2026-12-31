package app.tandemforactual.ui.feature.review

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.awaitWithMainLooper
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val BUDGET = "budget-1"

/** Where the review has to scroll, the card that arrives after a decision or its undo is in view. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w480dp-h360dp-land")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReviewScrollResetTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val repository = LocalBudgetRepository(database) { 100L }
    private val session by lazy { databases.track(TandemMobileSession(TandemApiClient(), database, { 100L })) }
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

    @Test
    fun theNextTransactionIsInViewAfterCategorizingAndTheUndoneOneAfterUndo() {
        show()
        scrollToFoot()
        composeTestRule.onNode(button("Categorize")).performClick()
        composeTestRule.onNode(button("Groceries") and !hasSetTextAction()).performClick()
        composeTestRule.awaitWithMainLooper { session.transactions.undoNotice != null }
        assertNotNull(session.transactions.undoNotice?.undo, session.transactionWriteMessage.toString())
        assertInView("Book Nook", "23.00")

        scrollToFoot()
        val notice = checkNotNull(session.transactions.undoNotice)
        composeTestRule.runOnIdle { CoroutineScope(Dispatchers.Main).launch { session.transactions.runUndo(notice) } }
        composeTestRule.awaitWithMainLooper { shown("2 to go") }
        assertInView("Corner Shop", "12.50")
    }

    private fun button(label: String) = hasText(label) and hasClickAction()

    private fun shown(words: String) = composeTestRule.onAllNodes(hasText(words)).fetchSemanticsNodes().isNotEmpty()

    private fun scrollToFoot() {
        composeTestRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        assertTrue(scrolled() > 0f, "The review does not scroll in this window")
    }

    private fun scrolled() =
        composeTestRule
            .onNode(hasScrollAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange]
            .value()

    private fun assertInView(
        payee: String,
        amount: String,
    ) {
        composeTestRule.waitForIdle()
        assertEquals(0f, scrolled())
        val height =
            composeTestRule
                .onNode(hasScrollAction())
                .fetchSemanticsNode()
                .size.height
        listOf(payee, amount).forEach {
            val node = composeTestRule.onNode(hasText(it, substring = true), useUnmergedTree = true).fetchSemanticsNode()
            val top = node.positionInRoot.y
            assertTrue(top >= 0 && top + node.size.height <= height, "$it from $top, ${node.size.height} high, in $height")
        }
    }

    private fun show() {
        val entries = listOf(Triple("t1", -1_250L, "Corner Shop"), Triple("t2", -2_300L, "Book Nook"))
        runBlocking {
            val records =
                entries.map { (id, amount) ->
                    record("transaction", id, """{"id":"$id","account":"checking","date":"2026-11-19","amount":$amount}""")
                } + record("account", "checking", """{"id":"checking","name":"Checking","offbudget":false}""") +
                    record("category", "food", """{"id":"food","name":"Groceries"}""")
            repository.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records)
            session.loadLocalRecords(BUDGET)
        }
        val items =
            entries.map { (id, amount, payee) ->
                TransactionItem(payee, "", "Nov 19", amount, "C", recordId = id, accountId = "checking", dateIso = "2026-11-19")
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionReviewScreen(AppState().apply { selectedBudgetId = BUDGET }, navigation, session, items, month)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun record(
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = type,
        recordId = id,
        revision = "revision-1",
        bodyJson = body,
        generation = "generation-1",
    )
}
