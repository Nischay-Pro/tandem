package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class YearReviewSettingTest {
    @Test
    fun turningItOffIsKeptPerBudgetUntilItIsTurnedOnAgain() =
        withStore { store, other ->
            assertFalse(store.isYearReviewOff())

            store.setYearReviewOff(true)

            assertTrue(store.isYearReviewOff())
            assertTrue(store.yearReviewOff().first())
            assertFalse(other.isYearReviewOff())
            assertEquals(listOf(YearReviewSetting.TYPE), store.backupRecords().map { it.second })

            store.setYearReviewOff(false)

            assertFalse(store.isYearReviewOff())
            assertFalse(store.yearReviewOff().first())
        }

    @Test
    fun theChoiceIsBookkeepingRatherThanAListedChange() =
        withStore { store, _ ->
            store.setYearReviewOff(true)

            assertEquals(emptyList(), store.history(10).changes)
            assertEquals(emptyList(), store.pendingChanges().first())
        }

    private fun withStore(test: suspend (PlanningStore, PlanningStore) -> Unit): Unit =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val dao = db.planningRecordDao()
                val cipher = PlanningCipher(PlanningCipher.newKey())
                test(PlanningStore(dao, "budget-1", cipher) { 1_000L }, PlanningStore(dao, "budget-2", cipher) { 1_000L })
                assertEquals(emptyList(), dao.deviceOnlyPlanningRecords())
            } finally {
                db.closeDatabase()
            }
        }
}
