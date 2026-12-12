package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.database.closeDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class PlanningWriteHistoryTest {
    @Test
    fun oneSaveIsOneChangeEvenWhenTheClockTicksBetweenFields() =
        runBlocking {
            val db = planningDatabase()
            var time = 1_000L
            try {
                val store = PlanningStore(db.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { time++ }
                store.save(SavingsGoal("g", "House", 1_000_000, "EUR"))
                store.save(SavingsGoal("g", "Home", 1_000_000, "EUR"))

                val (rename, created) = store.history(50).changes
                assertEquals(listOf("name"), columns(rename))
                val fields = columns(created)
                assertEquals(listOf(true, true, true), listOf("name", "targetMinor", TOMBSTONE).map { it in fields })
            } finally {
                db.closeDatabase()
            }
        }

    private fun columns(set: ChangeSet): List<String> = set.rows.flatMap { row -> row.fields.map { it.column } }
}
