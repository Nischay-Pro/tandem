package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class PlanningTransactionIdsTest {
    private val moved = "tandem:00000000-0000-4000-8000-000000000001"
    private val trackedAgain = "tandem:00000000-0000-4000-8000-000000000002"
    private val unknown = "tandem:00000000-0000-4000-8000-000000000003"

    private fun withStore(block: suspend (PlanningStore) -> Unit) =
        runBlocking {
            val db = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                block(PlanningStore(db.planningRecordDao(), "budget", PlanningCipher(PlanningCipher.newKey())) { 1L })
            } finally {
                db.close()
            }
        }

    private fun owed(
        id: String,
        amount: Long,
    ) = Reimbursement(id, amount, from = "Alex", description = "Dinner", date = "2026-11-01", receivedOn = "2026-11-05")

    @Test
    fun asksNothingWithoutEarlierIds() =
        withStore { store ->
            store.save(owed("row", 100))
            assertFalse(store.adoptTransactionIds { error("nothing to ask about") })
            assertEquals(listOf(owed("row", 100)), store.reimbursements().first())
        }

    @Test
    fun reimbursementsMoveOnceAndKeepOneAlreadySavedUnderTheNewId() =
        withStore { store ->
            listOf(owed(moved, 100), owed(trackedAgain, 200), owed("row-2", 250), owed(unknown, 300)).forEach { store.save(it) }
            var asked = emptySet<String>()

            val changed =
                store.adoptTransactionIds {
                    asked = it
                    mapOf(moved to "row-1", trackedAgain to "row-2")
                }

            assertTrue(changed)
            assertEquals(setOf(moved, trackedAgain, unknown), asked)
            val expected = listOf(owed("row-1", 100), owed("row-2", 250), owed(unknown, 300))
            assertEquals(expected.toSet(), store.reimbursements().first().toSet())
            assertFalse(store.adoptTransactionIds { emptyMap() })
        }

    @Test
    fun paymentsMarkedAsNotAShareStayMarked() =
        withStore { store ->
            val other = SharedBill("other", "Water", "water", emptyList(), startMonth = "2026-11", notShares = listOf("row-9"))
            val bill = other.copy(id = "bill", notShares = listOf(moved, "row-1", unknown))
            store.save(bill)
            store.save(other)

            assertTrue(store.adoptTransactionIds { mapOf(moved to "row-1") })

            assertEquals(
                setOf(bill.copy(notShares = listOf("row-1", unknown)), other),
                store.sharedBills().first().toSet(),
            )
        }
}
