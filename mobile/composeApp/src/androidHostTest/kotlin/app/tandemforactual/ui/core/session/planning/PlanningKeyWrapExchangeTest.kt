package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ServerBudgetEncryption
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningKeyWrapping
import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.data.planning.PlanningMessagePage
import app.tandemforactual.data.planning.PlanningStartOverRefused
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningKeyWrapExchangeTest {
    @get:Rule
    val databases = TestDatabases()

    private var sharedKey: WrappedPlanningKey? = null
    private var readOnly: ReadOnlyReason? = null
    private val actualKey = ByteArray(32) { 7 }

    private val transport =
        object : PlanningTransport {
            override suspend fun key() = sharedKey

            override suspend fun putKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): Boolean = (sharedKey?.keyId == expectedKeyId).also { if (it) sharedKey = key }

            override suspend fun resetKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): PlanningStartOverRefused? {
                check(sharedKey?.keyId == expectedKeyId)
                sharedKey = key
                return null
            }

            override suspend fun dropOtherKeys() = Unit

            override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

            override suspend fun send(messages: List<SealedPlanningMessage>) = Unit
        }

    private val phone = PlanningKeyring(null)

    private fun exchange(
        keyring: PlanningKeyring,
        budgetSecret: ByteArray?,
        server: ServerBudgetEncryption? = if (budgetSecret == null) ServerBudgetEncryption.OFF else ServerBudgetEncryption.THIS_KEY,
    ) = runBlocking {
        val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport, WriteLock { readOnly }) { 1_000L }
        exchangePlanning(keyring, sync, BUDGET, budgetSecret) { server }
    }

    private fun wrappedUnder(secret: ByteArray) = runCatching { PlanningKeys.unwrap(checkNotNull(sharedKey), secret, BUDGET) }.getOrNull()

    @Test
    fun onceActualEncryptsTheBudgetTheSharedKeyMovesUnderItsKey() {
        exchange(phone, null)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(phone.recoveryKey(BUDGET)))

        exchange(phone, actualKey)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        assertNull(wrappedUnder(phone.recoveryKey(BUDGET)))

        val tablet = PlanningKeyring(null)
        exchange(tablet, actualKey)
        assertContentEquals(phone.key(BUDGET), tablet.key(BUDGET))
    }

    @Test
    fun onceActualStopsEncryptingItMovesUnderARecoveryKeyToSave() {
        exchange(phone, actualKey)
        phone.markRecoveryKeySaved(BUDGET)
        val tablet = PlanningKeyring(null).apply { replaceKey(BUDGET, phone.key(BUDGET)) }
        val derived = PlanningKeys.recoveryKeyFor(phone.key(BUDGET), BUDGET)

        exchange(phone, null)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(derived))
        assertContentEquals(derived, phone.recoveryKey(BUDGET))
        assertFalse(phone.recoveryKeySaved(BUDGET))
        assertTrue(phone.takeRecoveryKeyPrompt(BUDGET))

        val wrapped = sharedKey
        exchange(tablet, null)
        assertContentEquals(derived, tablet.recoveryKey(BUDGET))
        assertTrue(wrapped === sharedKey)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(derived))
    }

    @Test
    fun aBudgetNotKnownToBeUnencryptedKeepsItsWrapAndAsksForTheKey() {
        exchange(phone, actualKey)
        val recovery = phone.recoveryKey(BUDGET)

        val mismatch = assertFailsWith<PlanningKeyMismatchException> { exchange(phone, null, ServerBudgetEncryption.OTHER_KEY) }
        assertEquals(PlanningKeyWrapping.BUDGET_KEY, mismatch.wrapping)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        assertContentEquals(recovery, phone.recoveryKey(BUDGET))
    }

    @Test
    fun anotherActualKeyDoesNotLetADeviceHoldingThePlanningKeyIn() {
        exchange(phone, actualKey)

        assertFailsWith<PlanningKeyMismatchException> { exchange(phone, ByteArray(32) { 8 }, ServerBudgetEncryption.OTHER_KEY) }
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
    }

    @Test
    fun readOnlyHoldsTheRewrapUntilItIsOff() {
        exchange(phone, null)
        readOnly = ReadOnlyReason.LOCKED

        exchange(phone, actualKey)
        assertNull(wrappedUnder(actualKey))

        readOnly = null
        exchange(phone, actualKey)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
    }

    @Test
    fun aNewDeviceOnAnEncryptedBudgetStillTakesTheRecoveryKeyUntilTheRewrap() {
        exchange(phone, null)
        val tablet = PlanningKeyring(null)

        assertFailsWith<PlanningKeyMismatchException> { exchange(tablet, actualKey) }
        tablet.setRecoveryKey(BUDGET, phone.recoveryKey(BUDGET))
        exchange(tablet, actualKey)
        assertContentEquals(phone.key(BUDGET), tablet.key(BUDGET))
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        exchange(phone, actualKey)
    }

    @Test
    fun aDeviceWhoseCopyIsStillUnencryptedLeavesTheKeyUnderTheActualKey() {
        exchange(phone, null)
        val tablet = PlanningKeyring(null).apply { replaceKey(BUDGET, phone.key(BUDGET)) }
        exchange(phone, actualKey)

        val mismatch = assertFailsWith<PlanningKeyMismatchException> { exchange(tablet, null, ServerBudgetEncryption.OTHER_KEY) }
        assertEquals(PlanningKeyWrapping.BUDGET_KEY, mismatch.wrapping)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        assertEquals(PlanningKeyWrapping.BUDGET_KEY, sharedKey?.wrapping)
        exchange(phone, actualKey)
    }

    @Test
    fun aDeviceWhoseCopyIsStillEncryptedLeavesTheKeyUnderTheRecoveryKey() {
        exchange(phone, actualKey)
        val tablet = PlanningKeyring(null).apply { replaceKey(BUDGET, phone.key(BUDGET)) }
        val derived = PlanningKeys.recoveryKeyFor(phone.key(BUDGET), BUDGET)
        exchange(phone, null)
        val wrapped = sharedKey

        exchange(tablet, actualKey, ServerBudgetEncryption.OFF)
        assertTrue(wrapped === sharedKey)
        assertNull(wrappedUnder(actualKey))
        assertContentEquals(derived, tablet.recoveryKey(BUDGET))
        exchange(phone, null)
        assertTrue(wrapped === sharedKey)
    }

    @Test
    fun anEncryptedDeviceTakesTheDerivedRecoveryKeyAndMovesTheKeyBackUnderTheActualKey() {
        exchange(phone, actualKey)
        val tablet = PlanningKeyring(null).apply { replaceKey(BUDGET, phone.key(BUDGET)) }
        exchange(phone, null)

        exchange(tablet, actualKey)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        assertEquals(PlanningKeyWrapping.BUDGET_KEY, sharedKey?.wrapping)
    }

    @Test
    fun anUnknownServerAnswerMovesNothing() {
        exchange(phone, null)
        exchange(phone, actualKey, server = null)
        assertNull(wrappedUnder(actualKey))
        assertContentEquals(phone.key(BUDGET), wrappedUnder(phone.recoveryKey(BUDGET)))
    }

    @Test
    fun afterAPasswordChangeADeviceHoldingThePlanningKeyMovesItUnderTheNewKey() {
        exchange(phone, actualKey)
        val newKey = ByteArray(32) { 9 }
        val newcomer = PlanningKeyring(null)

        assertFailsWith<OlderBudgetKeyException> { exchange(newcomer, newKey) }
        exchange(phone, newKey)
        assertContentEquals(phone.key(BUDGET), wrappedUnder(newKey))

        val stale =
            assertFailsWith<PlanningKeyMismatchException> { exchange(PlanningKeyring(null), actualKey, ServerBudgetEncryption.OTHER_KEY) }
        assertEquals(PlanningKeyWrapping.BUDGET_KEY, stale.wrapping)
        exchange(newcomer, newKey)
        assertContentEquals(phone.key(BUDGET), newcomer.key(BUDGET))
    }

    @Test
    fun withNoDeviceLeftHoldingThePlanningKeyAPasswordChangeEndsInAWorkingStartOver() {
        exchange(phone, actualKey)
        val newKey = ByteArray(32) { 9 }
        val newcomer = PlanningKeyring(null)
        val status = PlanningKeyStatus()

        val stuck = assertFailsWith<OlderBudgetKeyException> { exchange(newcomer, newKey) }
        status.couldNotUnwrap(BUDGET, stuck.keyId)
        assertTrue(status.canStartOver(BUDGET, newcomer))
        assertNull(startOverRefusal(ServerBudgetEncryption.THIS_KEY, openWithBudgetKey = true))

        runBlocking {
            val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport, WriteLock { readOnly }) { 1_000L }
            assertEquals(PlanningStartOver.DONE, replaceKeysToStartOver(newcomer, sync, BUDGET, checkNotNull(status.stuckOn(BUDGET))))
        }
        exchange(newcomer, newKey)
        assertContentEquals(newcomer.key(BUDGET), wrappedUnder(newKey))

        val another = PlanningKeyring(null)
        exchange(another, newKey)
        assertContentEquals(newcomer.key(BUDGET), another.key(BUDGET))
    }

    @Test
    fun startingOverWaitsForTheServerAndNeverRunsUnderAnotherActualKey() {
        assertEquals(PlanningStartOver.NEEDS_SERVER, startOverRefusal(null, openWithBudgetKey = false))
        assertEquals(PlanningStartOver.FAILED, startOverRefusal(ServerBudgetEncryption.OTHER_KEY, openWithBudgetKey = true))
        assertEquals(PlanningStartOver.FAILED, startOverRefusal(ServerBudgetEncryption.OFF, openWithBudgetKey = true))
        assertNull(startOverRefusal(ServerBudgetEncryption.OFF, openWithBudgetKey = false))
    }

    @Test
    fun aKeyLeftUnderAnActualKeyOnceEncryptionIsOffAsksForTheRecoveryKey() {
        exchange(phone, actualKey)

        val mismatch = assertFailsWith<PlanningKeyMismatchException> { exchange(PlanningKeyring(null), null) }
        assertNull(mismatch.wrapping)
    }

    @Test
    fun theServerIsAskedAtMostOnceAndOnlyWhenItMatters() {
        exchange(phone, null)
        var asked = 0
        runBlocking {
            val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport, WriteLock { readOnly }) { 1_000L }
            exchangePlanning(phone, sync, BUDGET, null) {
                asked++
                ServerBudgetEncryption.OFF
            }
            assertEquals(0, asked)
            val tablet = PlanningKeyring(null).apply { replaceKey(BUDGET, phone.key(BUDGET)) }
            val tabletSync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport, WriteLock { readOnly }) { 1_000L }
            exchangePlanning(tablet, tabletSync, BUDGET, actualKey) {
                asked++
                ServerBudgetEncryption.THIS_KEY
            }
            assertEquals(1, asked)
        }
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
    }

    @Test
    fun aKeyUnderABudgetKeyAsksForTheBudgetPassword() =
        runBlocking {
            assertEquals(
                PlanningSyncStatus.NEEDS_BUDGET_PASSWORD,
                planningSyncOutcome { throw PlanningKeyMismatchException("k", PlanningKeyWrapping.BUDGET_KEY) },
            )
            assertEquals(
                PlanningSyncStatus.NEEDS_RECOVERY_KEY,
                planningSyncOutcome { throw PlanningKeyMismatchException("k", PlanningKeyWrapping.RECOVERY_KEY) },
            )
            assertEquals(PlanningSyncStatus.NEEDS_RECOVERY_KEY, planningSyncOutcome { throw PlanningKeyMismatchException("k", null) })
            assertEquals(PlanningSyncStatus.NEEDS_KEY_MOVE, planningSyncOutcome { throw OlderBudgetKeyException("k") })
        }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
