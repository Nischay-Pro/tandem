package app.tandemforactual.ui.core.state

import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OwedSchedulesTest {
    @get:Rule
    val databases = TestDatabases()

    private val monthly = """{"frequency":"monthly","start":"2026-01-15","interval":1,"patterns":[],"endMode":"never"}"""

    private fun schedule(
        id: String,
        dateJson: String,
    ) = LiveScheduleSummary(id, id, "2026-12-15", dateJson, "checking", "Checking", null, -1_000, null, "is", true)

    private val rent = schedule("rent", monthly)
    private val gift = schedule("gift", "\"2026-12-15\"")
    private val gym = schedule("gym", monthly)

    @Test
    fun linkedTransactionMovesThePaidScheduleOn() {
        val owed = listOf(rent, gift, gym).owedBy(mapOf("rent" to listOf("2026-12-15"), "gift" to listOf("2026-12-15")), "2026-12-16")
        assertEquals(listOf("gym" to "2026-12-15", "rent" to "2027-01-15"), owed.map { it.id to it.nextDate })
    }

    @Test
    fun aSchedulePaidTodayKeepsTheDateActualStillHolds() {
        val linked = mapOf("rent" to listOf("2026-12-15"))
        val (owedGym, paidRent) = listOf(rent, gym).owedBy(linked, "2026-12-15")

        assertEquals(null, owedGym.paidOn("2026-12-15"))
        assertEquals("2026-12-15", paidRent.paidOn("2026-12-15"))
        assertEquals("2027-01-15", paidRent.nextDate)
        assertEquals("2026-12-15", paidRent.onDateInActual.nextDate)
        assertEquals(null, paidRent.paidOn("2026-12-16"))
    }

    @Test
    fun everyPaymentOfTheNextDateCountsWhateverDayItWasMade() {
        assertEquals(2, rent.copy(dateOp = "is").paymentsIn(listOf("2026-12-14", "2026-12-15", "2026-12-16")))
        assertEquals(
            3,
            rent.copy(dateOp = "isapprox").paymentsIn(listOf("2026-12-13", "2026-12-15", "2026-12-16")),
        )
        assertEquals(0, rent.copy(nextDate = "").paymentsIn(listOf("2026-12-15")))
    }

    @Test
    fun completedAndPaidOneTimeSchedulesAreStillListed() =
        runBlocking {
            val repository = LocalBudgetRepository(databases.open()) { 1_000L }
            val payment = """{"date":"2026-12-15","schedule":"gift"}"""
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "g",
                cursor = "c",
                expectedCheckpoint = null,
                records = listOf(RemoteBudgetRecord(BUDGET, "transaction", "t1", "r", payment, "g", "2026-12-15")),
            )
            val all = listOf(rent, gift, gym.copy(completed = true))

            val today = all.settledOnly(repository, BUDGET, "2026-12-15")
            assertEquals(listOf("gift" to "2026-12-15", "gym" to null), today.map { it.id to it.paidOn("2026-12-15") })
            assertEquals(listOf("gym"), all.settledOnly(repository, BUDGET, "2026-12-16").map { it.id })
        }

    @Test
    fun readsLinkedTransactionsFromTheDevice() {
        val repository = LocalBudgetRepository(databases.open()) { 1_000L }
        runBlocking {
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "g",
                cursor = "c",
                expectedCheckpoint = null,
                records =
                    listOf(
                        RemoteBudgetRecord(
                            BUDGET,
                            "transaction",
                            "t1",
                            "r",
                            """{"date":"2026-12-15","schedule":"rent"}""",
                            "g",
                            "2026-12-15",
                        ),
                    ),
            )
            val schedules = listOf(rent, gym)
            assertEquals(schedules, schedules.owedOnly(null, BUDGET, "2026-12-16"))
            assertEquals(schedules, schedules.owedOnly(repository, "", "2026-12-16"))
            assertEquals(
                listOf("2026-12-15", "2027-01-15"),
                schedules.owedOnly(repository, BUDGET, "2026-12-16").map(LiveScheduleSummary::nextDate),
            )
        }
    }
}
