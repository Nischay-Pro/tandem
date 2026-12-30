package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"
private const val FOLDER_KEY = "internal:planning-folder:budget-1:shared"

private const val LIMIT = 60_000L

@RunWith(RobolectricTestRunner::class)
class PlansThroughDownloadAgainTest {
    @get:Rule
    val databases = TestDatabases()

    private val main = databases.open()
    private val oldVault = databases.open()
    private val newVault = databases.open()
    private var kept: Plans? = null

    private data class Plans(
        val records: Set<String>,
        val messages: Set<String>,
        val waiting: Set<String>,
        val history: Int,
        val clock: String?,
        val opened: Set<String>,
        val folderMemory: String?,
    )

    private suspend fun TandemDatabase.plans(session: TandemMobileSession): Plans {
        val dao = planningRecordDao()
        val store = PlanningStore(dao, BUDGET_ID, { session.planning.keyring.cipherFor(BUDGET_ID) }, UnlockedWriteLock) { 1_000L }
        return Plans(
            records = dao.all(BUDGET_ID).map { "${it.recordType}/${it.recordId}" }.toSet(),
            messages = dao.allMessages(BUDGET_ID).map { "${it.cell}@${it.timestamp}/${it.shared}" }.toSet(),
            waiting = dao.pendingMessages(BUDGET_ID).map { it.cell }.toSet(),
            history = dao.allHistory(BUDGET_ID).size,
            clock = dao.clock(BUDGET_ID)?.timestamp,
            opened = dao.all(BUDGET_ID).map { "${store.find(it.recordId)}" }.toSet(),
            folderMemory = AppPreferencesStore(this).read()[FOLDER_KEY],
        )
    }

    private fun vault(session: TandemMobileSession) =
        object : EncryptedBudgetVault {
            override fun hasStore(budgetId: String) = true

            override suspend fun open(
                budgetId: String,
                password: String,
            ): TandemDatabase? = null

            override suspend fun create(
                budgetId: String,
                password: String,
            ) = object : PendingEncryptedBudget {
                override val database = newVault

                override suspend fun commit() {
                    kept = newVault.plans(session)
                }

                override suspend fun discard() = Unit
            }

            override fun delete(budgetId: String) = Unit

            override fun deleteAll() = Unit
        }

    @Test(timeout = LIMIT)
    fun sentAndWaitingPlansBothStayWhenAnEncryptedBudgetIsDownloadedAgain() = downloadAgain(PlanningSyncStatus.WAITING, sendSome = true)

    @Test(timeout = LIMIT)
    fun plansStayWhenAnEncryptedBudgetIsDownloadedAgainWithExtensionSyncOff() = downloadAgain(PlanningSyncStatus.OFF, sendSome = false)

    private fun downloadAgain(
        sync: PlanningSyncStatus,
        sendSome: Boolean,
    ) = runBlocking {
        seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
        val session = databases.track(TandemMobileSession(TandemApiClient(), main, { 2_000L }))
        session.bindEncryptedBudgetDatabase(BUDGET_ID, oldVault)
        session.planning.syncStatus = sync
        val dao = oldVault.planningRecordDao()
        val store = PlanningStore(dao, BUDGET_ID, { session.planning.keyring.cipherFor(BUDGET_ID) }, UnlockedWriteLock) { 1_000L }
        store.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
        store.put("debt-1", DebtTerms.TYPE, named("Car loan"))
        if (sendSome) dao.pendingMessages(BUDGET_ID).forEach { dao.markSent(BUDGET_ID, it.cell, it.timestamp) }
        store.put("search-1", SavedSearch.TYPE, named("Groceries"))
        store.put("goal-2", SavingsGoal.TYPE, JsonObject(named("New laptop") + ("shared" to JsonPrimitive(false))))
        ReceiptPhotos(store, { 1_000L }).save("receipt-1", ByteArray(ReceiptPhotos.PART_BYTES + 1) { 1 })
        AppPreferencesStore(oldVault).putValue(FOLDER_KEY, "read-so-far")
        val before = oldVault.plans(session)

        assertEquals(0, session.downloadBudgetAgain(BUDGET_ID, vault(session), password = "secret"))

        assertEquals(before, kept)
    }

    @Test(timeout = LIMIT)
    fun aReplacedEncryptedBudgetWithPlansKeepsItsCopy() =
        runBlocking {
            seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
            val session = databases.track(TandemMobileSession(TandemApiClient(), main, { 2_000L }))
            session.bindEncryptedBudgetDatabase(BUDGET_ID, oldVault)
            val dao = oldVault.planningRecordDao()
            val store = PlanningStore(dao, BUDGET_ID, { session.planning.keyring.cipherFor(BUDGET_ID) }, UnlockedWriteLock) { 1_000L }
            store.put("goal-1", SavingsGoal.TYPE, named("Holiday"))
            session.replacedBudgets.report(BUDGET_ID, FILE_HAS_RESET_ERROR_CODE)

            assertEquals(0, session.downloadBudgetAgainOrKeepChanges(BUDGET_ID, vault(session), password = "secret"))

            assertEquals(BUDGET_ID, session.boundEncryptedBudgetId)
            assertNull(kept)
        }

    private fun named(name: String) = JsonObject(mapOf("name" to JsonPrimitive(name)))
}
