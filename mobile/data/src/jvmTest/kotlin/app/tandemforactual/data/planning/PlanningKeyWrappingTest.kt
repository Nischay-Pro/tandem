package app.tandemforactual.data.planning

import app.tandemforactual.data.database.closeDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class PlanningKeyWrappingTest {
    private val key = PlanningCipher.newKey()
    private val secret = ByteArray(32) { 3 }

    @Test
    fun theSharedKeySaysWhatItIsWrappedUnder() {
        PlanningKeyWrapping.entries.forEach { wrapping ->
            val wrapped = PlanningKeys.wrap(key, secret, "b", wrapping)
            assertEquals(wrapping, wrapped.wrapping)
            assertContentEquals(key, PlanningKeys.unwrap(wrapped, secret, "b"))
            assertEquals(wrapping, assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(wrapped, key, "b") }.wrapping)
        }
    }

    @Test
    fun aSaltThatDoesNotSayLeavesItUnknown() {
        val wrapped = PlanningKeys.wrap(key, secret, "b", PlanningKeyWrapping.BUDGET_KEY)
        assertNull(wrapped.copy(wrapSalt = wrapped.wrapSalt.copyOf(16)).wrapping)
        assertNull(wrapped.copy(wrapSalt = wrapped.wrapSalt.copyOf().also { it[0] = 9 }).wrapping)
        assertNull(wrapped.copy(wrapSalt = wrapped.wrapSalt.copyOf().also { it[0] = 0 }).wrapping)
    }

    @Test
    fun changingWhatItSaysStopsItOpening() {
        val wrapped = PlanningKeys.wrap(key, secret, "b", PlanningKeyWrapping.BUDGET_KEY)
        val relabelled = wrapped.copy(wrapSalt = wrapped.wrapSalt.copyOf().also { it[0] = 2 })
        assertEquals(PlanningKeyWrapping.RECOVERY_KEY, relabelled.wrapping)
        assertFailsWith<PlanningKeyMismatchException> { PlanningKeys.unwrap(relabelled, secret, "b") }
    }

    @Test
    fun replacingOrStartingOverWrapsUnderTheRecoveryKey() =
        runBlocking {
            val server = FakeServer()
            val phone = Device(server, key, 1_000L)
            try {
                phone.sync.agreeOnKey(key, secret, PlanningKeyWrapping.BUDGET_KEY)
                assertEquals(PlanningKeyWrapping.BUDGET_KEY, server.key?.wrapping)
                val replacement = PlanningCipher.newKey()
                assertTrue(phone.sync.rotate(key, replacement, secret) {})
                assertEquals(PlanningKeyWrapping.RECOVERY_KEY, server.key?.wrapping)
            } finally {
                phone.db.closeDatabase()
            }
        }
}
