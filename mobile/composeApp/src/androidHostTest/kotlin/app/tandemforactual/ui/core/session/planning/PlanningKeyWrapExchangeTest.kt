package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.PlanningKeyMismatchException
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
import kotlin.test.Test
import kotlin.test.assertContentEquals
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
            ): PlanningStartOverRefused? = error("not used")

            override suspend fun dropOtherKeys() = Unit

            override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

            override suspend fun send(messages: List<SealedPlanningMessage>) = Unit
        }

    private val phone = PlanningKeyring(null)

    private fun exchange(
        keyring: PlanningKeyring,
        budgetSecret: ByteArray?,
        unencrypted: Boolean = budgetSecret == null,
    ) = runBlocking {
        val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport, WriteLock { readOnly }) { 1_000L }
        exchangePlanning(keyring, sync, BUDGET, budgetSecret) { unencrypted }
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

        assertFailsWith<PlanningKeyMismatchException> { exchange(phone, null, unencrypted = false) }
        assertContentEquals(phone.key(BUDGET), wrappedUnder(actualKey))
        assertContentEquals(recovery, phone.recoveryKey(BUDGET))
    }

    @Test
    fun anotherActualKeyDoesNotLetADeviceHoldingThePlanningKeyIn() {
        exchange(phone, actualKey)

        assertFailsWith<PlanningKeyMismatchException> { exchange(phone, ByteArray(32) { 8 }) }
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

    private companion object {
        const val BUDGET = "budget-1"
    }
}
