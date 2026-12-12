package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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

    @Test
    fun aDeviceTellsWhetherItHoldsTheSharedKeyWithoutOpeningIt() =
        devices(1) { server, (phone) ->
            server.key = PlanningKeys.wrap(phone.cipher.key, recovery, "b")
            assertFalse(phone.sync.opensAgreedKey(recovery))
            assertFalse(phone.sync.holdsAgreedKey(phone.cipher.key))

            assertFailsWith<PlanningKeyMismatchException> { phone.sync.agreeOnKey(phone.cipher.key, actualKey) }
            assertTrue(phone.sync.holdsAgreedKey(phone.cipher.key))
            assertFalse(phone.sync.holdsAgreedKey(PlanningCipher.newKey()))
            assertFalse(phone.sync.opensAgreedKey(actualKey))
            assertTrue(phone.sync.opensAgreedKey(recovery))
        }

    @Test
    fun turningEncryptionOnAndOffMovesTheWrapAndKeepsEverything() =
        devices(2) { server, (phone, tablet) ->
            phone.sync.agreeOnKey(phone.cipher.key, recovery)
            phone.store.save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            phone.sync()
            val cells = server.cells.keys.toList()

            assertTrue(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
            assertContentEquals(phone.cipher.key, opens(server, actualKey))
            assertEquals(null, opens(server, recovery))
            assertEquals(cells, server.cells.keys.toList())
            val wrapped = server.key
            assertTrue(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
            assertSame(wrapped, server.key)

            val newcomer = Device(server, PlanningCipher.newKey(), 5_000)
            try {
                assertContentEquals(phone.cipher.key, newcomer.sync.agreeOnKey(newcomer.cipher.key, actualKey))
            } finally {
                newcomer.db.closeDatabase()
            }

            val derived = PlanningKeys.recoveryKeyFor(phone.cipher.key, "b")
            assertContentEquals(derived, PlanningKeys.recoveryKeyFor(tablet.cipher.key, "b"))
            assertFalse(derived.contentEquals(PlanningKeys.recoveryKeyFor(phone.cipher.key, "c")))
            assertFalse(derived.contentEquals(PlanningKeys.recoveryKeyFor(PlanningCipher.newKey(), "b")))
            assertTrue(tablet.sync.rewrapSharedKey(tablet.cipher.key, derived))
            assertContentEquals(phone.cipher.key, opens(server, derived))
            assertEquals(cells, server.cells.keys.toList())
            tablet.sync()
            assertEquals(listOf("Holiday"), tablet.goals().map { it.name })
        }

    @Test
    fun devicesRewrappingAtOnceBothLeaveTheSameKey() =
        devices(2) { server, (phone, tablet) ->
            phone.sync.agreeOnKey(phone.cipher.key, recovery)
            tablet.sync.agreeOnKey(tablet.cipher.key, recovery)

            assertTrue(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
            assertTrue(tablet.sync.rewrapSharedKey(tablet.cipher.key, actualKey))
            assertContentEquals(phone.cipher.key, opens(server, actualKey))
        }

    @Test
    fun readOnlyHoldsTheRewrapUntilItIsOff() =
        runBlocking {
            var reason: ReadOnlyReason? = ReadOnlyReason.LOCKED
            val server = FakeServer()
            val phone = Device(server, PlanningCipher.newKey(), 1_000, WriteLock { reason })
            try {
                server.key = PlanningKeys.wrap(phone.cipher.key, recovery, "b")
                val before = server.key
                assertFalse(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
                assertSame(before, server.key)
                reason = null
                assertTrue(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
                assertContentEquals(phone.cipher.key, opens(server, actualKey))
            } finally {
                phone.db.closeDatabase()
            }
        }

    @Test
    fun nothingGoesUpWithoutTheSharedKey() =
        devices(1) { server, (phone) ->
            assertFalse(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))

            val shared = PlanningCipher.newKey()
            server.key = PlanningKeys.wrap(shared, recovery, "b")
            val before = server.key
            assertFailsWith<PlanningKeyMismatchException> { phone.sync.agreeOnKey(phone.cipher.key, actualKey) }
            assertFalse(phone.sync.rewrapSharedKey(phone.cipher.key, actualKey))
            assertSame(before, server.key)

            server.raceKey = PlanningKeys.wrap(PlanningCipher.newKey(), recovery, "b")
            assertFalse(phone.sync.rewrapSharedKey(shared, actualKey))
            assertContentEquals(null, opens(server, actualKey))
        }
}
