package app.tandemforactual.data.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException

class PlanningPutAllTest {
    private val together = planningDatabase()
    private val oneByOne = planningDatabase()
    private val cipher = PlanningCipher(PlanningCipher.newKey())

    private fun store(database: TandemDatabase) = PlanningStore(database.planningRecordDao(), "b", cipher) { 1_000L }

    private fun goal(
        id: String,
        name: String,
    ) = Triple(id, SavingsGoal.TYPE, SavingsGoal(id, name, 1_000, "EUR").toJson())

    private val backup = listOf(goal("holiday", "Holiday"), goal("car", "Car"), goal("roof", "Roof repair"))

    private fun withDatabases(test: suspend () -> Unit) =
        runBlocking {
            try {
                withTimeout(60_000) { test() }
            } finally {
                together.closeDatabase()
                oneByOne.closeDatabase()
            }
        }

    @Test
    fun aSaveThatIsStoppedPartWayLeavesNothing() =
        withDatabases {
            assertFailsWith<IOException> {
                store(together).putAll(together, backup) { if (it == 2) throw IOException("stopped") }
            }

            val dao = together.planningRecordDao()
            assertTrue(dao.all("b").isEmpty())
            assertTrue(dao.allMessages("b").isEmpty())
            assertTrue(dao.allHistory("b").isEmpty())
        }

    @Test
    fun theResultIsTheSameAsSavingOneByOneOverWhatIsAlreadyThere() =
        withDatabases {
            val onDevice = listOf(goal("car", "A newer car"), goal("boat", "Boat"))
            listOf(together, oneByOne).forEach { database ->
                onDevice.forEach { (id, type, body) -> store(database).put(id, type, body) }
            }
            val heard = mutableListOf<Int>()

            store(together).putAll(together, backup) { heard += it }
            backup.forEach { (id, type, body) -> store(oneByOne).put(id, type, body) }

            assertEquals(listOf(1, 2, 3), heard)
            assertEquals(store(oneByOne).backupRecords(), store(together).backupRecords())
            assertEquals(4, store(together).backupRecords().size)
            assertEquals(
                oneByOne.planningRecordDao().allMessages("b").size,
                together.planningRecordDao().allMessages("b").size,
            )
        }

    @Test
    fun aReplacedCopyRefusesRatherThanWritingToTheNewOne() =
        withDatabases {
            together.handOverPlanning("b", oneByOne, "folder:b:") {}

            assertFailsWith<IOException> { store(together).putAll(together, backup) {} }

            assertTrue(oneByOne.planningRecordDao().all("b").isEmpty())
        }
}
