package app.tandemforactual.data.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException

private const val PREFIX = "folder:b:"

class PlanningHandoverTest {
    private val from = planningDatabase()
    private val to = planningDatabase()
    private val cipher = PlanningCipher(PlanningCipher.newKey())

    private fun store(database: TandemDatabase) = PlanningStore(database.planningRecordDao(), "b", cipher) { 1_000L }

    private fun withDatabases(test: suspend () -> Unit) =
        runBlocking {
            try {
                withTimeout(60_000) { test() }
            } finally {
                from.closeDatabase()
                to.closeDatabase()
            }
        }

    @Test
    fun whetherThereIsPlanningIsSaidAgainAfterAWrite() =
        withDatabases {
            assertFalse(from.planningPresence("b").first())

            store(from).save(SavingsGoal("goal-1", "Holiday", 1_000, "EUR"))

            assertTrue(from.planningPresence("b").first())
        }

    @Test
    fun everythingIsCopiedInBatchesAndALaterWriteGoesToTheNewCopy() =
        withDatabases {
            assertFalse(from.hasPlanning("b"))
            val goals = store(from)
            repeat(120) { goals.save(SavingsGoal("goal-$it", "Holiday $it", 1_000, "EUR")) }
            AppPreferencesStore(from).putValue("${PREFIX}shared", "read-so-far")
            AppPreferencesStore(from).putValue("selectedBudgetId", "b")

            from.handOverPlanning("b", to, PREFIX) {}

            assertTrue(to.hasPlanning("b"))
            val old = from.planningRecordDao()
            val new = to.planningRecordDao()
            assertEquals(old.all("b").toSet(), new.all("b").toSet())
            assertEquals(old.allMessages("b").map { it.cell }.toSet(), new.allMessages("b").map { it.cell }.toSet())
            assertEquals(old.allHistory("b").size, new.allHistory("b").size)
            assertEquals(old.clock("b"), new.clock("b"))
            assertEquals(mapOf("${PREFIX}shared" to "read-so-far"), AppPreferencesStore(to).read())
            goals.save(SavingsGoal("late", "Car", 1_000, "EUR"))
            assertNotNull(store(to).find("late"))
            assertNull(store(from).find("late"))
        }

    @Test
    fun aKeyChangeThroughTheReplacedCopyResealsTheNewOne() =
        withDatabases {
            val old = PlanningCipher.newKey()
            val new = PlanningCipher.newKey()
            val goals = PlanningStore(from.planningRecordDao(), "b", PlanningCipher(old)) { 1_000L }
            goals.save(SavingsGoal("goal-1", "Holiday", 1_000, "EUR"))
            from.handOverPlanning("b", to, PREFIX) {}
            val sync = PlanningSync(from.planningRecordDao(), "b", FakeServer().transport()) { 1_000L }

            sync.switchKey(old, new) {}

            assertNotNull(PlanningStore(to.planningRecordDao(), "b", PlanningCipher(new)) { 1_000L }.find("goal-1"))
            assertNull(PlanningStore(from.planningRecordDao(), "b", PlanningCipher(new)) { 1_000L }.find("goal-1"))
        }

    @Test
    fun theServerKeyStaysWhenAReplacedCopyIsAskedToReplaceIt() =
        withDatabases {
            from.handOverPlanning("b", to, PREFIX) {}
            val server = FakeServer()
            val sync = PlanningSync(from.planningRecordDao(), "b", server.transport()) { 1_000L }
            var kept: ByteArray? = null

            assertFailsWith<IOException> {
                sync.rotate(PlanningCipher.newKey(), PlanningCipher.newKey(), PlanningCipher.newKey()) { kept = it }
            }

            assertNull(server.key)
            assertNull(kept)
        }

    @Test
    fun anExchangeOverAReplacedCopyStopsBeforeItAsksTheServer() =
        withDatabases {
            from.handOverPlanning("b", to, PREFIX) {}
            val server = FakeServer()
            val sync = PlanningSync(from.planningRecordDao(), "b", server.transport()) { 1_000L }

            assertFailsWith<IOException> {
                sync.agreeOnKey(PlanningCipher.newKey(), PlanningCipher.newKey(), PlanningKeyWrapping.RECOVERY_KEY)
            }

            assertNull(server.key)
        }

    @Test
    fun aFailedSwapLeavesTheCopyInUse() =
        withDatabases {
            val goals = store(from)
            goals.save(SavingsGoal("goal-1", "Holiday", 1_000, "EUR"))

            assertFailsWith<IllegalArgumentException> { from.handOverPlanning("b", to, PREFIX) { throw IllegalArgumentException() } }

            goals.save(SavingsGoal("goal-2", "Car", 1_000, "EUR"))
            assertEquals(2, from.planningRecordDao().all("b").size)
        }
}
