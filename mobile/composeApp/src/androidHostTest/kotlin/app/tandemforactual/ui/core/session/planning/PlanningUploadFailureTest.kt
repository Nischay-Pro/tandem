package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.ExtensionSyncException
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningMessagePage
import app.tandemforactual.data.planning.PlanningStartOverRefused
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SealedPlanningMessage
import app.tandemforactual.data.planning.WrappedPlanningKey
import app.tandemforactual.data.planning.save
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningUploadFailureTest {
    @get:Rule
    val databases = TestDatabases()

    private var sharedKey: WrappedPlanningKey? = null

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
            ): PlanningStartOverRefused? = null

            override suspend fun dropOtherKeys() = Unit

            override suspend fun messages(after: Long) = PlanningMessagePage(emptyList(), after, false, 0)

            override suspend fun send(messages: List<SealedPlanningMessage>): Unit = throw ExtensionSyncException(413, "quota_exceeded")
        }

    @Test
    fun anUploadThatFailsEntirelyIsNotReportedAsSynced(): Unit =
        runBlocking {
            val dao = databases.open().planningRecordDao()
            val keyring = PlanningKeyring(null)
            PlanningStore(dao, BUDGET, PlanningCipher(keyring.key(BUDGET))) { 1_000L }
                .save(SavingsGoal("g", "Holiday", 1_000, "USD"))
            val sync = PlanningSync(dao, BUDGET, transport) { 1_000L }

            val status =
                planningSyncOutcome {
                    exchangePlanning(keyring, sync, BUDGET, null) { null }
                    true
                }

            assertEquals(PlanningSyncStatus.STORAGE_FULL, status)
        }
}
