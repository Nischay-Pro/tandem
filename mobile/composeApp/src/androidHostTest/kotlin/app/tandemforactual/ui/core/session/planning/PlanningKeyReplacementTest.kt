package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavException
import app.tandemforactual.api.client.WebDavProblem
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningFolderException
import app.tandemforactual.data.planning.PlanningFolderProblem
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
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningKeyReplacementTest {
    @get:Rule
    val databases = TestDatabases()

    private var sharedKey: WrappedPlanningKey? = null
    private var keyFromAnotherDevice: WrappedPlanningKey? = null
    private val keyring = PlanningKeyring(MemoryCredentialStore())

    private val transport =
        object : PlanningTransport {
            override suspend fun key() = sharedKey

            override suspend fun putKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): Boolean {
                keyFromAnotherDevice?.let { sharedKey = it }
                return (sharedKey?.keyId == expectedKeyId).also { if (it) sharedKey = key }
            }

            override suspend fun resetKey(
                key: WrappedPlanningKey,
                expectedKeyId: String?,
            ): PlanningStartOverRefused? = null

            override suspend fun dropOtherKeys() = Unit

            override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

            override suspend fun send(messages: List<SealedPlanningMessage>) = Unit
        }

    private fun share(planningKey: ByteArray) {
        sharedKey = PlanningKeys.wrap(planningKey, keyring.recoveryKey(BUDGET), BUDGET, PlanningKeyWrapping.RECOVERY_KEY)
    }

    private fun replace(): PlanningKeyReplacement =
        runBlocking {
            val sync = PlanningSync(databases.open().planningRecordDao(), BUDGET, transport) { 1_000L }
            replaceLostDeviceKey(keyring, sync, transport, BUDGET)
        }

    private fun controller(
        readOnly: ReadOnlyReason? = null,
        openWithActualKey: Set<String> = emptySet(),
        onReadOnly: (ReadOnlyReason) -> Unit = {},
    ): PlanningController {
        val database = databases.open()
        return PlanningController(TandemApiClient(), {
            database
        }, WriteLock { readOnly }, { 1_000L }, MutableStateFlow(openWithActualKey), onReadOnly)
    }

    @Test
    fun onlyABudgetStillOpenWithItsActualKeyKeepsItsPlanningKey() {
        assertTrue(planningKeyFollowsActual(BUDGET, setOf(BUDGET)))
        assertFalse(planningKeyFollowsActual(BUDGET, setOf("another-budget")))
        assertFalse(planningKeyFollowsActual(BUDGET, emptySet()))
    }

    @Test
    fun theCurrentKeyIsReplacedWithANewRecoveryKey() {
        val oldKey = keyring.key(BUDGET)
        val oldRecovery = keyring.recoveryKey(BUDGET)
        share(oldKey)
        assertEquals(PlanningKeyReplacement.REPLACED, replace())
        assertEquals(PlanningKeys.keyId(keyring.key(BUDGET)), sharedKey?.keyId)
        assertFalse(keyring.recoveryKey(BUDGET).contentEquals(oldRecovery))
    }

    @Test
    fun aDeviceWithoutTheCurrentKeyChangesNothing() {
        share(PlanningCipher.newKey())
        val before = sharedKey
        val recovery = keyring.recoveryKey(BUDGET)
        assertEquals(PlanningKeyReplacement.NOT_CURRENT_KEY, replace())
        assertEquals(before, sharedKey)
        assertContentEquals(recovery, keyring.recoveryKey(BUDGET))
    }

    @Test
    fun noSharedKeyYetChangesNothing() {
        val key = keyring.key(BUDGET)
        val recovery = keyring.recoveryKey(BUDGET)
        assertEquals(PlanningKeyReplacement.NOT_SHARED_YET, replace())
        assertNull(sharedKey)
        assertContentEquals(key, keyring.key(BUDGET))
        assertContentEquals(recovery, keyring.recoveryKey(BUDGET))
    }

    @Test
    fun aKeyChangedAfterTheCheckKeepsTheRecoveryKey() {
        val key = keyring.key(BUDGET)
        val recovery = keyring.recoveryKey(BUDGET)
        share(key)
        val otherKey = PlanningKeys.wrap(PlanningCipher.newKey(), PlanningCipher.newKey(), BUDGET, PlanningKeyWrapping.RECOVERY_KEY)
        keyFromAnotherDevice = otherKey
        assertEquals(PlanningKeyReplacement.KEY_CHANGED, replace())
        assertEquals(otherKey, sharedKey)
        assertContentEquals(key, keyring.key(BUDGET))
        assertContentEquals(recovery, keyring.recoveryKey(BUDGET))
        assertNull(keyring.previousRecoveryKey(BUDGET))
    }

    @Test
    fun onlyAFolderToFixAsksForTheFolder() {
        assertEquals(PlanningKeyReplacement.FOLDER_PROBLEM, replacementFailure(PlanningFolderException(PlanningFolderProblem.ACCESS_LOST)))
        assertEquals(PlanningKeyReplacement.FOLDER_PROBLEM, replacementFailure(PlanningFolderException(PlanningFolderProblem.MISSING)))
        assertEquals(PlanningKeyReplacement.FOLDER_PROBLEM, replacementFailure(WebDavException(401, WebDavProblem.SIGN_IN_REJECTED)))
        assertEquals(PlanningKeyReplacement.FAILED, replacementFailure(WebDavException(null, WebDavProblem.UNREACHABLE)))
        assertEquals(PlanningKeyReplacement.FAILED, replacementFailure(IllegalStateException("timed out")))
    }

    @Test
    fun anUnfinishedStartOverComesFirst() {
        keyring.setStartOverMark(BUDGET, StartOverMark.Pending(PlanningKeys.keyId(keyring.key(BUDGET))))
        assertEquals(PlanningKeyReplacement.START_OVER_UNFINISHED, replace())
    }

    @Test
    fun theControllerSaysWhyItCouldntReplaceTheKey() {
        var reported: ReadOnlyReason? = null
        val readOnly = controller(ReadOnlyReason.LOCKED) { reported = it }
        assertEquals(PlanningKeyReplacement.READ_ONLY, runBlocking { readOnly.replacePlanningKey(BUDGET) })
        assertEquals(ReadOnlyReason.LOCKED, reported)

        val stale = controller(openWithActualKey = setOf(BUDGET))
        assertTrue(stale.keyFollowsActual(BUDGET))
        assertEquals(PlanningKeyReplacement.FOLLOWS_ACTUAL_KEY, runBlocking { stale.replacePlanningKey(BUDGET) })

        val syncOff = controller()
        assertFalse(syncOff.keyFollowsActual(BUDGET))
        assertEquals(PlanningKeyReplacement.SYNC_OFF, runBlocking { syncOff.replacePlanningKey(BUDGET) })

        val noFolder = controller().apply { syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER) }
        assertEquals(PlanningKeyReplacement.FOLDER_PROBLEM, runBlocking { noFolder.replacePlanningKey(BUDGET) })

        val noDatabase = PlanningController(TandemApiClient(), { null }, WriteLock { null }, { 1_000L }) {}
        assertEquals(PlanningKeyReplacement.BUDGET_NOT_OPEN, runBlocking { noDatabase.replacePlanningKey(BUDGET) })
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
