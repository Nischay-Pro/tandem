package app.tandemforactual.ui.feature.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.app.shell.BudgetChangeEffect
import app.tandemforactual.ui.app.shell.LiveActivityTransactionsEffect
import app.tandemforactual.ui.app.shell.rememberAppShellState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.observeLocalRecords
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeBudgetSwitchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()

    @After
    fun closeDatabase() = database.close()

    @Test
    fun homeShowsOnlyTheOpenBudgetsActivityAfterEverySwitch() {
        runBlocking {
            seed("household", "Household Cafe")
            seed("private", "Private Bakery")
        }
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val state = AppState().apply { selectedBudgetId = "household" }
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val shell = rememberAppShellState()
                BudgetChangeEffect(state, session)
                LaunchedEffect(state.selectedBudgetId) { session.observeLocalRecords(state.selectedBudgetId) }
                LiveActivityTransactionsEffect(shell, session, state.selectedBudgetId, session.accountRecords, emptyMap())
                HomeScreen(state, session, navigation, emptyList(), null, null, emptyList(), shell.liveActivityTransactions)
            }
        }

        for ((from, to) in listOf("household" to "private", "private" to "household", "household" to "private", "private" to "household")) {
            awaitText(name(from))
            composeTestRule.runOnUiThread {
                state.selectedBudgetId = to
                assertTrue(session.accountRecords.isEmpty())
                assertTrue(session.transactionRecords.isEmpty())
                assertTrue(session.activity.activityTransactionRecords.isEmpty())
            }
            awaitText(name(to))
            composeTestRule.onAllNodesWithText(name(from)).assertCountEquals(0)
            runBlocking { session.loadLocalRecords(from) }
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodesWithText(name(from)).assertCountEquals(0)
        }
    }

    private fun name(budgetId: String) = if (budgetId == "household") "Household Cafe" else "Private Bakery"

    private fun awaitText(text: String) =
        composeTestRule.waitUntil(10_000) { composeTestRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private suspend fun seed(
        budgetId: String,
        payee: String,
    ) {
        LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot(
            budgetId = budgetId,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    record(budgetId, "account", "$budgetId-account", """{"id":"$budgetId-account","name":"$budgetId checking"}"""),
                    record(budgetId, "payee", "$budgetId-payee", """{"id":"$budgetId-payee","name":"$payee"}"""),
                    RemoteBudgetRecord(
                        budgetId,
                        "transaction",
                        "$budgetId-txn",
                        "revision-1",
                        """{"id":"$budgetId-txn","amount":-777,"account":"$budgetId-account","payee":"$budgetId-payee","date":20261201}""",
                        "generation-1",
                        recordDate = "2026-12-01",
                        accountId = "$budgetId-account",
                        payeeId = "$budgetId-payee",
                        amountMinor = -777L,
                    ),
                ),
        )
    }

    private fun record(
        budgetId: String,
        type: String,
        id: String,
        body: String,
    ) = RemoteBudgetRecord(budgetId, type, id, "revision-1", body, "generation-1")
}
