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

    /** The id of the shared key [device] fails to unwrap with [secret]. */
    private suspend fun stuckOn(
        device: Device,
        secret: ByteArray,
    ) = assertFailsWith<PlanningKeyMismatchException> {
        device.sync.agreeOnKey(PlanningCipher.newKey(), secret, PlanningKeyWrapping.RECOVERY_KEY)
    }.keyId

    @Test
    fun aDeviceWithoutTheRecoveryKeyStartsOverAndKeepsItsOwnRecords() =
        withDevices { server, phone, fresh ->
            val oldKey = phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            PlanningStore(phone.dao, "b", PlanningCipher(oldKey)) { phone.time }.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync.sync(PlanningCipher(oldKey))
            assertTrue(server.cells.isNotEmpty())

            val freshKey = PlanningCipher.newKey()
            val freshStore = PlanningStore(fresh.dao, "b", PlanningCipher(freshKey)) { fresh.time }
            freshStore.save(SavingsGoal("t", "Tablet", 5, "USD"))
            val stuck = stuckOn(fresh, newSecret)
            assertEquals(PlanningKeys.keyId(oldKey), stuck)

            val newKey = PlanningCipher.newKey()
            var kept: ByteArray? = null
            assertNull(fresh.sync.startOver(freshKey, newKey, newSecret, stuck, listOf(newSecret)) { kept = it })
            assertContentEquals(newKey, kept)
            assertTrue(server.cells.isEmpty())
            assertEquals(PlanningKeys.keyId(newKey), server.key?.keyId)
            assertTrue(fresh.sync.sync(PlanningCipher(newKey)).uploaded > 0)
            assertEquals(listOf("Tablet"), fresh.goalsUnder(newKey))

            assertEquals(PlanningKeys.keyId(newKey), stuckOn(phone, oldSecret))
            val adopted = phone.sync.agreeOnKey(oldKey, newSecret, PlanningKeyWrapping.RECOVERY_KEY)
            assertContentEquals(newKey, adopted)
            phone.sync.switchKey(oldKey, adopted) {}
            phone.sync.sync(PlanningCipher(adopted))
            assertEquals(listOf("Holiday", "Tablet"), phone.goalsUnder(adopted))
            fresh.sync.sync(PlanningCipher(newKey))
            assertEquals(listOf("Holiday", "Tablet"), fresh.goalsUnder(newKey))
        }

    @Test
    fun aDeviceThatFellBehindCantWipeAnotherDevicesStartOver(): Unit =
        runBlocking {
            val server = FakeServer()
            val lost = Device(server, PlanningCipher.newKey(), 1_000)
            val tablet = Device(server, PlanningCipher.newKey(), 2_000)
            val laptop = Device(server, PlanningCipher.newKey(), 3_000)
            try {
                lost.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
                val tabletStuck = stuckOn(tablet, ByteArray(32) { 7 })
                val laptopStuck = stuckOn(laptop, ByteArray(32) { 8 })

                val tabletKey = PlanningCipher.newKey()
                PlanningStore(tablet.dao, "b", PlanningCipher(tabletKey)) { tablet.time }.save(SavingsGoal("t", "Tablet", 5, "USD"))
                val newKey = PlanningCipher.newKey()
                assertNull(tablet.sync.startOver(tabletKey, newKey, newSecret, tabletStuck, emptyList()) {})
                tablet.sync.sync(PlanningCipher(newKey))
                val uploaded = server.cells.keys.toSet()
                assertTrue(uploaded.isNotEmpty())

                var kept = false
                val laptopKey = PlanningCipher.newKey()
                val refused = laptop.sync.startOver(laptopKey, PlanningCipher.newKey(), newSecret, laptopStuck, emptyList()) { kept = true }
                assertEquals(PlanningKeys.keyId(newKey), refused?.sharedKeyId)
                assertEquals(PlanningStartOverRefusal.CHANGED, refused?.reason)
                assertFalse(kept)
                assertEquals(PlanningKeys.keyId(newKey), server.key?.keyId)
                assertEquals(uploaded, server.cells.keys.toSet())
            } finally {
                listOf(lost, tablet, laptop).forEach { it.db.closeDatabase() }
            }
        }

    @Test
    fun aDeviceThatCanOpenTheSharedKeyDoesntStartOver() =
        withDevices { server, phone, fresh ->
            val oldKey = phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            val keyId = PlanningKeys.keyId(oldKey)
            val secrets = listOf(newSecret, oldSecret)
            val refused = fresh.sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret, keyId, secrets) {}
            assertEquals(PlanningStartOverRefusal.OPENS, refused?.reason)
            assertEquals(keyId, refused?.sharedKeyId)
            assertEquals(keyId, server.key?.keyId)
        }

    @Test
    fun aSecretIsCheckedAgainstTheSharedKeyAsItIsNow() =
        withDevices { _, phone, fresh ->
            assertNull(fresh.sync.opensSharedKey(oldSecret))
            phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            assertEquals(true, fresh.sync.opensSharedKey(oldSecret))
            assertEquals(false, fresh.sync.opensSharedKey(newSecret))
        }

    @Test
    fun withNoSharedKeyThereIsNothingToStartOver() =
        withDevices { server, _, fresh ->
            val refused = fresh.sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret, "gone", emptyList()) {}
            assertNull(checkNotNull(refused).sharedKeyId)
            assertEquals(PlanningStartOverRefusal.NO_KEY, refused.reason)
            assertNull(server.key)
        }

    @Test
    fun anotherDevicesKeyChangeAtTheLastMomentWins() =
        withDevices { server, phone, fresh ->
            phone.sync.agreeOnKey(PlanningCipher.newKey(), oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
            val stuck = stuckOn(fresh, newSecret)
            val race = PlanningKeys.wrap(PlanningCipher.newKey(), oldSecret, "b", PlanningKeyWrapping.RECOVERY_KEY)
            server.raceKey = race
            assertEquals(
                race.keyId,
                fresh.sync
                    .startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret, stuck, emptyList()) {
                    }?.sharedKeyId,
            )
            assertEquals(race.keyId, server.key?.keyId)
        }

    @Test
    fun aReadOnlyBudgetCantStartOver() =
        withDevices(WriteLock { ReadOnlyReason.LOCKED }) { server, _, fresh ->
            assertFailsWith<BudgetReadOnlyException> {
                fresh.sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret, "k", emptyList()) {}
            }
            assertNull(server.key)
        }

    @Test
    fun aServerTooOldToStartOverLeavesTheSharedKeyAlone() =
        runBlocking {
            val server = FakeServer()
            val inner = server.transport()
            val shared = PlanningKeys.wrap(PlanningCipher.newKey(), oldSecret, "b", PlanningKeyWrapping.RECOVERY_KEY)
            server.key = shared
            val old =
                object : PlanningTransport by inner {
                    override suspend fun resetKey(
                        key: WrappedPlanningKey,
                        expectedKeyId: String?,
                    ): PlanningStartOverRefused? = throw PlanningResetUnsupportedException()
                }
            val db = planningDatabase()
            try {
                val sync = PlanningSync(db.planningRecordDao(), "b", old) { 1L }
                assertFailsWith<PlanningResetUnsupportedException> {
                    sync.startOver(PlanningCipher.newKey(), PlanningCipher.newKey(), newSecret, shared.keyId, emptyList()) {}
                }
                assertEquals(shared, server.key)
            } finally {
                db.closeDatabase()
            }
        }

    @Test
    fun aStartOverCutShortIsSettledOnTheNextContact() =
        runBlocking {
            val folder = MemoryFolder()
            val phone = FolderDevice(folder, PlanningCipher.newKey(), 1_000)
            val fresh = FolderDevice(folder, PlanningCipher.newKey(), 2_000)
            try {
                phone.sync.agreeOnKey(phone.key, oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
                phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.sync()
                val newKey = PlanningCipher.newKey()
                val shared = FolderPlanningTransport(folder, "b", { newKey }, MemoryFolderState())
                assertTrue(
                    shared.putKey(
                        PlanningKeys.wrap(newKey, newSecret, "b", PlanningKeyWrapping.RECOVERY_KEY),
                        PlanningKeys.keyId(phone.key),
                    ),
                )
                assertTrue(folder.files.keys.any { !it.endsWith(".key") })

                assertEquals(false, fresh.sync.settleStartOver("never-taken"))
                assertTrue(folder.files.keys.any { !it.endsWith(".key") })
                assertEquals(true, fresh.sync.settleStartOver(PlanningKeys.keyId(newKey)))
                assertEquals(emptyList<String>(), folder.files.keys.filter { !it.endsWith(".key") })

                val empty = MemoryFolder()
                FolderPlanningTransport(empty, "b", { newKey }, MemoryFolderState()).dropOtherKeys()
                assertTrue(empty.files.isEmpty())
                val nothingShared = FolderDevice(empty, PlanningCipher.newKey(), 3_000)
                try {
                    assertNull(nothingShared.sync.settleStartOver(PlanningKeys.keyId(newKey)))
                } finally {
                    nothingShared.db.closeDatabase()
                }
            } finally {
                phone.db.closeDatabase()
                fresh.db.closeDatabase()
            }
        }

    @Test
    fun startingOverInAFolderDeletesEveryFileTheOldKeySealed() =
        runBlocking {
            val folder = MemoryFolder()
            val phone = FolderDevice(folder, PlanningCipher.newKey(), 1_000)
            val fresh = FolderDevice(folder, PlanningCipher.newKey(), 2_000)
            try {
                phone.sync.agreeOnKey(phone.key, oldSecret, PlanningKeyWrapping.RECOVERY_KEY)
                phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
                phone.sync()
                assertTrue(folder.files.keys.any { !it.endsWith(".key") })
                fresh.store.save(SavingsGoal("t", "Tablet", 5, "USD"))

                val newKey = PlanningCipher.newKey()
                val stuck = PlanningKeys.keyId(phone.key)
                assertNull(fresh.sync.startOver(fresh.key, newKey, newSecret, stuck, emptyList()) { fresh.key = it })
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
                val refused =
                    stale.resetKey(
                        PlanningKeys.wrap(PlanningCipher.newKey(), newSecret, "b", PlanningKeyWrapping.RECOVERY_KEY),
                        "elsewhere",
                    )
                assertEquals(PlanningKeys.keyId(newKey), refused?.sharedKeyId)
            } finally {
                phone.db.closeDatabase()
                fresh.db.closeDatabase()
            }
        }
}
