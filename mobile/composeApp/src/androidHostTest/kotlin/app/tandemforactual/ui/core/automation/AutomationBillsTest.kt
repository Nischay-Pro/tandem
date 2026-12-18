package app.tandemforactual.ui.core.automation

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.upcomingBills
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.NOW
import app.tandemforactual.ui.TODAY
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class AutomationBillsTest {
    @Test
    fun theAssistantUsesTheSharedBillWindow() =
        withBills(bill("edge", "Edge", "2026-12-25", -100), bill("after", "After", "2026-12-26", -100)) { database ->
            val repository = LocalBudgetRepository(database) { NOW }
            assertEquals(listOf("Edge"), upcomingBills(repository, BUDGET, TODAY).map { it.name })
            val answer = ask(database)
            assertTrue(answer.startsWith("Edge for ") && answer.endsWith(" is due in the next month."), answer)
            assertFalse("After" in answer, answer)
        }

    @Test
    fun twoOrThreeBillsAreAllNamed() =
        withBills(bill("rent", "Rent", "2026-11-27", -100), bill("water", "Water", "2026-12-02", null)) { database ->
            val answer = ask(database)
            assertTrue(answer.startsWith("Rent for ") && answer.contains(" and Water on "), answer)
            assertTrue(answer.endsWith(" are due in the next month."), answer)
        }

    @Test
    fun theNearestFewAreNamedAndTheRestCounted() =
        withBills(
            bill("a", "Rent", "2026-11-27", -100),
            bill("b", "Water", "2026-11-28", null),
            bill("c", "Phone", "2026-12-01", -300),
            bill("d", "Gym", "2026-12-05", -400),
            bill("e", "Insurance", "2026-12-20", -500),
        ) { database ->
            val answer = ask(database)
            assertTrue(answer.startsWith("Rent for ") && answer.contains(", Water on ") && answer.contains(", Phone for "), answer)
            assertTrue(answer.endsWith(" and 2 more are due in the next month."), answer)
            assertFalse("Gym" in answer || "Insurance" in answer, answer)
        }

    private suspend fun ask(database: TandemDatabase) =
        answerAutomationQuestion(database, BUDGET, AutomationQuestion("bills"), TODAY, PLAN).sentence

    private fun withBills(
        vararg bills: RemoteBudgetRecord,
        block: suspend (TandemDatabase) -> Unit,
    ) = runBlocking {
        val database =
            Room
                .inMemoryDatabaseBuilder<TandemDatabase>()
                .setDriver(AndroidSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        try {
            LocalBudgetRepository(database) { NOW }.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, bills.toList())
            block(database)
        } finally {
            database.close()
        }
    }

    private fun bill(
        id: String,
        name: String,
        date: String,
        amount: Long?,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "schedule",
        recordId = id,
        revision = "revision-1",
        bodyJson = """{"id":"$id","name":"$name","next_date":"$date"${amount?.let { ""","amount":$it""" }.orEmpty()}}""",
        generation = "generation-1",
    )
}

private val PLAN = CountingPlan.actual(MonthStart(1, false), "USD")
