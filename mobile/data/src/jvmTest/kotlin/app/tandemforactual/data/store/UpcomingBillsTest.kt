package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class UpcomingBillsTest {
    @Test
    fun theWindowRunsToTheDayBeforeTheSameDateNextMonth() {
        assertEquals("2027-02-09", upcomingBillsThrough("2027-01-10"))
        assertEquals("2027-03-09", upcomingBillsThrough("2027-02-10"))
        assertEquals("2028-03-09", upcomingBillsThrough("2028-02-10"))
        assertEquals("2027-04-30", upcomingBillsThrough("2027-04-01"))
        assertEquals("2028-01-14", upcomingBillsThrough("2027-12-15"))
    }

    @Test
    fun aShorterNextMonthEndsTheWindowOnItsLastDay() {
        assertEquals("2027-02-28", upcomingBillsThrough("2027-01-31"))
        assertEquals("2028-02-29", upcomingBillsThrough("2028-01-31"))
        assertEquals("2028-03-28", upcomingBillsThrough("2028-02-29"))
    }

    @Test
    fun upcomingBillsAreTheBillsDueInsideTheWindow() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                repository.applyFullSnapshot("budget", "g", "1", null, windowSchedules("budget", "g"))
                assertEquals(listOf("Today", "Last day"), upcomingBills(repository, "budget", WINDOW_TODAY).map { it.name })
            } finally {
                database.close()
            }
        }
}

/** A day whose window ends on [WINDOW_LAST_DAY] under the one-month rule, but not under a fixed day count. */
internal const val WINDOW_TODAY = "2027-01-31"

internal const val WINDOW_LAST_DAY = "2027-02-28"

/** Bills due today, on the window's last day, the day after, and an income schedule inside the window. */
internal fun windowSchedules(
    budgetId: String,
    generation: String,
) = listOf(
    "today" to """{"name":"Today","next_date":"$WINDOW_TODAY","amount":-100}""",
    "last" to """{"name":"Last day","next_date":"$WINDOW_LAST_DAY","amount":-200}""",
    "after" to """{"name":"Day after","next_date":"2027-03-01","amount":-300}""",
    "pay" to """{"name":"Pay","next_date":"2027-02-01","amount":500}""",
).map { (id, json) -> RemoteBudgetRecord(budgetId, "schedule", id, "r-$id", json, generation) }
