package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class HiddenPurchasesTest {
    @Test
    fun aPurchaseStaysHiddenPerBudgetUntilItIsShownAgain() =
        withStore { store, other ->
            store.hidePurchase("repair")
            store.hidePurchase("laptop")

            assertEquals(setOf("repair", "laptop"), store.hiddenPurchases().first())
            assertEquals(emptySet(), other.hiddenPurchases().first())

            store.showPurchases(listOf("repair"))

            assertEquals(setOf("laptop"), store.hiddenPurchases().first())

            store.hidePurchase("repair")

            assertEquals(setOf("repair", "laptop"), store.hiddenPurchases().first())
        }

    @Test
    fun onlyTheTransactionsIdIsKeptAndBackedUp() =
        withStore { store, _ ->
            store.hidePurchase("repair")

            val records = store.backupRecords()

            assertEquals(listOf(HiddenPurchase.TYPE), records.map { it.second })
            assertEquals("""{"transactionId":"repair"}""", records.single().third.toString())
        }

    @Test
    fun hidingIsBookkeepingRatherThanAListedChange() =
        withStore { store, _ ->
            store.hidePurchase("repair")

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
