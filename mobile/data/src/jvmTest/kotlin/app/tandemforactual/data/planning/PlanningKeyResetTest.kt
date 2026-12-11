package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class PlanningKeyResetTest {
    private val oldSecret = ByteArray(32) { 1 }
    private val newSecret = ByteArray(32) { 2 }

    private fun withDevices(
        lock: WriteLock = WriteLock { null },
        block: suspend (FakeServer, Device, Device) -> Unit,
    ) = runBlocking {
        val server = FakeServer()
        val phone = Device(server, PlanningCipher.newKey(), 1_000)
        val fresh = Device(server, PlanningCipher.newKey(), 2_000, lock)
        try {
            block(server, phone, fresh)
        } finally {
            phone.db.closeDatabase()
            fresh.db.closeDatabase()
        }
    }

    private suspend fun Device.goalsUnder(key: ByteArray) =
        PlanningStore(dao, "b", PlanningCipher(key)) { time }
            .savingsGoals()
            .first()
            .map { it.name }
            .sorted()

    @Test
    fun aDeviceWithoutTheRecoveryKeyStartsOverAndKeepsItsOwnRecords() =
        withDevices { server, phone, fresh ->
            val oldKey = phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
            PlanningStore(phone.dao, "b", PlanningCipher(oldKey)) { phone.time }.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync.sync(PlanningCipher(oldKey))
            assertTrue(server.cells.isNotEmpty())

            val freshKey = PlanningCipher.newKey()
            val freshStore = PlanningStore(fresh.dao, "b", PlanningCipher(freshKey)) { fresh.time }
            freshStore.save(SavingsGoal("t", "Tablet", 5, "USD"))
            assertFailsWith<PlanningKeyMismatchException> { fresh.sync.agreeOnKey(freshKey, newSecret) }

            val newKey = PlanningCipher.newKey()
            var kept: ByteArray? = null
            assertTrue(fresh.sync.startOver(freshKey, newKey, newSecret) { kept = it })
            assertContentEquals(newKey, kept)
            assertTrue(server.cells.isEmpty())
            assertEquals(PlanningKeys.keyId(newKey), server.key?.keyId)
            assertTrue(fresh.sync.sync(PlanningCipher(newKey)).uploaded > 0)
            assertEquals(listOf("Tablet"), fresh.goalsUnder(newKey))

            assertFailsWith<PlanningKeyMismatchException> { phone.sync.agreeOnKey(oldKey, oldSecret) }
            val adopted = phone.sync.agreeOnKey(oldKey, newSecret)
            assertContentEquals(newKey, adopted)
            phone.sync.switchKey(oldKey, adopted) {}
            phone.sync.sync(PlanningCipher(adopted))
            assertEquals(listOf("Holiday", "Tablet"), phone.goalsUnder(adopted))
            fresh.sync.sync(PlanningCipher(newKey))
            assertEquals(listOf("Holiday", "Tablet"), fresh.goalsUnder(newKey))
        }

    @Test
    fun startingOverWithNoSharedKeySharesTheNewOne() =
        withDevices { server, _, fresh ->
            val freshKey = PlanningCipher.newKey()
            val newKey = PlanningCipher.newKey()
            assertTrue(fresh.sync.startOver(freshKey, newKey, newSecret) {})
            assertContentEquals(newKey, PlanningKeys.unwrap(checkNotNull(server.key), newSecret, "b"))
        }

    @Test
    fun anotherDevicesKeyChangeWinsOverStartingOver() =
        withDevices { server, phone, fresh ->
            phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret)
            server.raceKey = PlanningKeys.wrap(PlanningCipher.newKey(), oldSecret, "b")
            var kept = false
            assertFalse(fresh.sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret) { kept = true })
            assertFalse(kept)
        }

    @Test
    fun aReadOnlyBudgetCantStartOver() =
        withDevices(WriteLock { ReadOnlyReason.LOCKED }) { server, _, fresh ->
            assertFailsWith<BudgetReadOnlyException> {
                fresh.sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret) {}
            }
            assertNull(server.key)
        }

    @Test
    fun aServerTooOldToStartOverLeavesTheKeyAlone() =
        runBlocking {
            val server = FakeServer()
            val inner = server.transport()
            val old =
                object : PlanningTransport by inner {
                    override suspend fun resetKey(
                        key: WrappedPlanningKey,
                        expectedKeyId: String?,
                    ): Boolean = throw PlanningResetUnsupportedException()
                }
            val db = planningDatabase()
            try {
                val sync = PlanningSync(db.planningRecordDao(), "b", old) { 1L }
                var kept = false
                assertFailsWith<PlanningResetUnsupportedException> {
                    sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret) { kept = true }
                }
                assertFalse(kept)
                assertNull(server.key)
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun startingOverInAFolderDeletesEveryFileTheOldKeySealed() =
        runBlocking {
            val folder = MemoryFolder()
            val phone = FolderDevice(folder, PlanningCipher.newKey(), 1_000)
            val fresh = FolderDevice(folder, PlanningCipher.newKey(), 2_000)
            try {
                phone.sync.agreeOnKey(phone.key, oldSecret)
                phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.sync()
                assertTrue(folder.files.keys.any { !it.endsWith(".key") })
                fresh.store.save(SavingsGoal("t", "Tablet", 5, "USD"))

                val newKey = PlanningCipher.newKey()
                assertTrue(fresh.sync.startOver(fresh.key, newKey, newSecret) { fresh.key = it })
                assertEquals(emptyList<String>(), folder.files.keys.filter { !it.endsWith(".key") })
                fresh.sync()
                val tags =
                    folder.files.keys
                        .filter { !it.endsWith(".key") }
                        .map { it.split('-')[3] }
                        .toSet()
                assertEquals(setOf(PlanningKeys.keyId(newKey).take(8)), tags)
                assertEquals(listOf("Tablet"), fresh.goals().map { it.name })

                val stale = FolderPlanningTransport(folder, "b", { newKey }, MemoryFolderState())
                assertFalse(stale.resetKey(PlanningKeys.wrap(PlanningCipher.newKey(), newSecret, "b"), "elsewhere"))
            } finally {
                phone.db.closeDatabase()
                fresh.db.closeDatabase()
            }
        }
}
