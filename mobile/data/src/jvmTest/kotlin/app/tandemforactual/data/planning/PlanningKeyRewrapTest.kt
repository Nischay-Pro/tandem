package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class PlanningKeyRewrapTest {
    private val recovery = ByteArray(32) { 1 }
    private val actualKey = ByteArray(32) { 2 }

    private fun opens(
        server: FakeServer,
        secret: ByteArray,
    ) = runCatching { PlanningKeys.unwrap(checkNotNull(server.key), secret, "b") }.getOrNull()

    /** Devices sharing one planning key, which [block] gets too, since a cipher doesn't hand its key back. */
    private fun withDevices(
        count: Int,
        block: suspend (FakeServer, ByteArray, List<Device>) -> Unit,
    ) = runBlocking {
        val server = FakeServer()
        val key = PlanningCipher.newKey()
        val devices = (1..count).map { Device(server, key, it * 1_000L) }
        try {
            block(server, key, devices)
        } finally {
            devices.forEach { it.db.closeDatabase() }
        }
    }

    @Test
    fun aDeviceTellsWhetherItHoldsTheSharedKeyWithoutOpeningIt() =
        withDevices(1) { server, key, (phone) ->
            server.key = PlanningKeys.wrap(key, recovery, "b")
            assertFalse(phone.sync.opensAgreedKey(recovery))
            assertFalse(phone.sync.holdsAgreedKey(key))

            assertFailsWith<PlanningKeyMismatchException> { phone.sync.agreeOnKey(key, actualKey) }
            assertTrue(phone.sync.holdsAgreedKey(key))
            assertFalse(phone.sync.holdsAgreedKey(PlanningCipher.newKey()))
            assertFalse(phone.sync.opensAgreedKey(actualKey))
            assertTrue(phone.sync.opensAgreedKey(recovery))
        }

    @Test
    fun turningEncryptionOnAndOffMovesTheWrapAndKeepsEverything() =
        withDevices(2) { server, key, (phone, tablet) ->
            phone.sync.agreeOnKey(key, recovery)
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            val cells = server.cells.keys.toList()

            assertTrue(phone.sync.rewrapSharedKey(key, actualKey))
            assertContentEquals(key, opens(server, actualKey))
            assertNull(opens(server, recovery))
            assertEquals(cells, server.cells.keys.toList())
            val wrapped = server.key
            assertTrue(phone.sync.rewrapSharedKey(key, actualKey))
            assertSame(wrapped, server.key)

            val newcomerKey = PlanningCipher.newKey()
            val newcomer = Device(server, newcomerKey, 5_000)
            try {
                assertContentEquals(key, newcomer.sync.agreeOnKey(newcomerKey, actualKey))
            } finally {
                newcomer.db.closeDatabase()
            }

            val derived = PlanningKeys.recoveryKeyFor(key, "b")
            assertContentEquals(derived, PlanningKeys.recoveryKeyFor(key.copyOf(), "b"))
            assertFalse(derived.contentEquals(PlanningKeys.recoveryKeyFor(key, "c")))
            assertFalse(derived.contentEquals(PlanningKeys.recoveryKeyFor(PlanningCipher.newKey(), "b")))
            assertTrue(tablet.sync.rewrapSharedKey(key, derived))
            assertContentEquals(key, opens(server, derived))
            assertEquals(cells, server.cells.keys.toList())
            tablet.sync()
            assertEquals(listOf("Holiday"), tablet.goals().map { it.name })
        }

    @Test
    fun devicesRewrappingAtOnceBothLeaveTheSameKey() =
        withDevices(2) { server, key, (phone, tablet) ->
            phone.sync.agreeOnKey(key, recovery)
            tablet.sync.agreeOnKey(key, recovery)

            assertTrue(phone.sync.rewrapSharedKey(key, actualKey))
            assertTrue(tablet.sync.rewrapSharedKey(key, actualKey))
            assertContentEquals(key, opens(server, actualKey))
        }

    @Test
    fun readOnlyHoldsTheRewrapUntilItIsOff() =
        runBlocking {
            var reason: ReadOnlyReason? = ReadOnlyReason.LOCKED
            val server = FakeServer()
            val key = PlanningCipher.newKey()
            val phone = Device(server, key, 1_000, WriteLock { reason })
            try {
                server.key = PlanningKeys.wrap(key, recovery, "b")
                val before = server.key
                assertFalse(phone.sync.rewrapSharedKey(key, actualKey))
                assertSame(before, server.key)
                reason = null
                assertTrue(phone.sync.rewrapSharedKey(key, actualKey))
                assertContentEquals(key, opens(server, actualKey))
            } finally {
                phone.db.closeDatabase()
            }
        }

    @Test
    fun nothingGoesUpWithoutTheSharedKey() =
        withDevices(1) { server, key, (phone) ->
            assertFalse(phone.sync.rewrapSharedKey(key, actualKey))

            val shared = PlanningCipher.newKey()
            server.key = PlanningKeys.wrap(shared, recovery, "b")
            val before = server.key
            assertFailsWith<PlanningKeyMismatchException> { phone.sync.agreeOnKey(key, actualKey) }
            assertFalse(phone.sync.rewrapSharedKey(key, actualKey))
            assertSame(before, server.key)

            server.raceKey = PlanningKeys.wrap(PlanningCipher.newKey(), recovery, "b")
            assertFalse(phone.sync.rewrapSharedKey(shared, actualKey))
            assertNull(opens(server, actualKey))
        }
}
