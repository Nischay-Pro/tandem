package app.tandemforactual.ui.core.automation

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.NOW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class AutomationMonthStartTest {
    @Test
    fun beforeTheStartDayThisMonthIsThePeriodThatBeganLastMonth() =
        withBudget { database ->
            val numbers = readAutomationBudget(database, BUDGET, AutomationReadInput(), "2026-12-10", PAYDAY)
            assertEquals(4_000L to 60_000L, numbers.spentMinor to numbers.budgetedMinor)
            assertTrue(ask(database, AutomationQuestion("spent"), "2026-12-10").endsWith("40.00 this month."))
            assertTrue(ask(database, AutomationQuestion("budgeted"), "2026-12-10").endsWith("600.00 is budgeted this month."))
            assertTrue(ask(database, AutomationQuestion("spent", period = "last"), "2026-12-10").endsWith("15.00 in October 2026."))
            val calendar = readAutomationBudget(database, BUDGET, AutomationReadInput(), "2026-12-10", CALENDAR)
            assertEquals(3_000L, calendar.spentMinor)
        }

    @Test
    fun fromTheStartDayThisMonthIsTheNewPeriod() =
        withBudget { database ->
            assertEquals(2_000L, readAutomationBudget(database, BUDGET, AutomationReadInput(), "2026-12-26", PAYDAY).spentMinor)
            assertTrue(ask(database, AutomationQuestion("spent", period = "last"), "2026-12-26").endsWith("40.00 in November 2026."))
            val november = readAutomationBudget(database, BUDGET, AutomationReadInput(month = "2026-11"), "2026-12-26", PAYDAY)
            assertEquals(4_000L to 50_000L, november.spentMinor to november.budgetedMinor)
        }

    @Test
    fun periodAnswersCountThePeriodHoldingToday() =
        withBudget { database ->
            val spending = automationPeriodSpending(database, BUDGET, null, null, "2026-12-10", PAYDAY)
            assertEquals(4_000L to 60_000L, spending.total.spentMinor to spending.total.budgetedMinor)
            val average = automationAverage(database, BUDGET, null, "this", 1, "2026-12-10", PAYDAY)
            assertEquals(4_000L to 1_500L, average.comparison.spentMinor to average.comparison.averageMinor)
            assertTrue(average.answer.sentence.contains("40.00 this month, "), average.answer.sentence)
            val recent = automationPeriodSpending(database, BUDGET, null, "last-2", "2026-12-10", PAYDAY)
            assertEquals(5_500L to 100_000L, recent.total.spentMinor to recent.total.budgetedMinor)
        }

    @Test
    fun overBudgetAnswersAgreeOnWhichBudgetGoesWithTheRunningPeriod() =
        withBudget { database ->
            assertEquals("Food is over budget this month.", ask(database, AutomationQuestion("overspent"), "2026-12-10"))
            assertEquals(
                "Food went over budget in the last 2 months.",
                ask(database, AutomationQuestion("overspent", period = "last-2"), "2026-12-10"),
            )
        }

    private suspend fun ask(
        database: TandemDatabase,
        question: AutomationQuestion,
        today: String,
    ) = answerAutomationQuestion(database, BUDGET, question, today, PAYDAY).sentence

    private fun withBudget(block: suspend (TandemDatabase) -> Unit) =
        runBlocking {
            val database =
                Room
                    .inMemoryDatabaseBuilder<TandemDatabase>()
                    .setDriver(AndroidSQLiteDriver())
                    .setQueryCoroutineContext(Dispatchers.IO)
                    .build()
            try {
                LocalBudgetRepository(database) { NOW }.applyFullSnapshot(BUDGET, "generation-1", "cursor-1", null, records())
                block(database)
            } finally {
                database.close()
            }
        }

    private fun records() =
        listOf(
            record("account", "checking", """{"id":"checking","name":"Checking","offbudget":false,"closed":false}"""),
            record("category", "food", """{"id":"food","name":"Food","hidden":false}"""),
            spend("october", "2026-11-01", -1_000),
            spend("before-payday", "2026-11-24", -500),
            spend("after-payday", "2026-11-28", -1_000),
            spend("this-month", "2026-12-03", -3_000),
            spend("new-period", "2026-12-25", -2_000),
            month("2026-10", 40_000),
            month("2026-11", 50_000),
            month("2026-12", 60_000, balance = -500),
        )

    private fun month(
        id: String,
        budgeted: Long,
        balance: Long = budgeted,
    ) = record(
        "budget-month",
        id,
        """{"month":"$id","toBudget":0,"totalBudgeted":$budgeted,"totalSpent":0,"totalBalance":$balance,""" +
            """"categoryGroups":[{"id":"living","name":"Living","categories":[""" +
            """{"id":"food","name":"Food","budgeted":$budgeted,"spent":0,"balance":$balance}]}]}""",
    )

    private fun spend(
        id: String,
        date: String,
        amount: Long,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        revision = "revision-1",
        bodyJson = """{"id":"$id","account":"checking","category":"food","amount":$amount,"date":"$date"}""",
        generation = "generation-1",
        recordDate = date,
        accountId = "checking",
        categoryId = "food",
        amountMinor = amount,
        budgetMonth = date.take(7),
    )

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

private val PAYDAY = CountingPlan.actual(MonthStart(25, false), "USD")
private val CALENDAR = CountingPlan.actual(MonthStart(1, false), "USD")
