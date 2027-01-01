package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.signedOutSession
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A dashboard that switches budgets shows nothing until the new budget is read, never the old budget's figures. */
@RunWith(RobolectricTestRunner::class)
class DashboardBudgetSwitchTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aSwitchedBudgetReadsAsNothingUntilItsOwnReadLands() {
        val database = newDatabase()
        try {
            runBlocking {
                val repository = LocalBudgetRepository(database) { 1_000L }
                listOf("budget-1", "budget-2").forEach { budgetId ->
                    repository.applyFullSnapshot(budgetId, "generation-1", "cursor-1", null, listOf(account(budgetId)))
                }
            }
            val session = signedOutSession(database)
            var budgetId by mutableStateOf("budget-1")
            val seen = mutableListOf<Pair<String, FormulaBudget?>>()
            compose.setContent {
                val budget by rememberDashboardBudget(budgetId, session, PAGES, ActualRelease.newest)
                val shown = budgetId to budget
                SideEffect { seen += shown }
            }
            compose.waitUntil(TIMEOUT_MS) { seen.lastOrNull()?.second != null }
            val first = checkNotNull(seen.last().second)

            compose.runOnIdle { budgetId = "budget-2" }
            compose.waitForIdle()
            compose.waitUntil(TIMEOUT_MS) { seen.last().let { it.first == "budget-2" && it.second != null } }

            val switched = seen.filter { it.first == "budget-2" }
            assertNull(switched.first().second)
            assertTrue(switched.none { it.second === first })
            assertNotSame(first, switched.last().second)
        } finally {
            database.close()
        }
    }

    private fun account(budgetId: String) =
        RemoteBudgetRecord(
            budgetId = budgetId,
            recordType = "account",
            recordId = "checking",
            revision = "r1",
            bodyJson = """{"id":"checking","name":"Checking"}""",
            generation = "generation-1",
        )

    private companion object {
        const val TIMEOUT_MS = 5_000L
        val PAGES =
            listOf(
                BudgetDashboardPage(
                    "page",
                    "Dashboard",
                    listOf(BudgetDashboardCard("card", "formula-card", "Total", null, 4L, null, null, null, null, null, null, null)),
                ),
            )
    }
}
