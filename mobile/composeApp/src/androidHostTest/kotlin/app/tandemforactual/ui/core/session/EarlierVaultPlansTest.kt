package app.tandemforactual.ui.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.room3.Room
import androidx.room3.useWriterConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.createBudgetCategory
import app.tandemforactual.api.client.createBudgetCategoryGroup
import app.tandemforactual.api.client.moveMoneyBetweenCategories
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.beginBudgetMutation
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.completeBudgetMutation
import app.tandemforactual.ui.core.FILE_HAS_RESET_ERROR_CODE
import app.tandemforactual.ui.core.automation.AutomationTransactionInput
import app.tandemforactual.ui.core.automation.sealAutomatedTransaction
import app.tandemforactual.ui.core.session.budget.persistBudgetReorderQueueMutation
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.onboarding.KeptCopyNotices
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val NOW_ID = "budget-1"
private const val AGAIN_ID = "budget-2"
private const val LIMIT = 120_000L
private val STRANDED = listOf(BEFORE)
private const val GIVE_PASSWORD = "To get plans from before the reset of Home back, give it its old password again in Actual."
private const val LOCKED = "Plans from before the reset of Home are locked with its old password."
private const val LEFT = "Some plans or receipt photos from before the reset of Home didn’t move."
private const val ENTRIES_LOCKED =
    "2 saved transactions for Home are locked with its old password. Set that password again in Actual to get them back."
private const val WAIT_MILLIS = 10_000L

/**
 * An encrypted budget after "Reset sync" in Actual: "Download again" on the old one, then the new one is picked. Each
 * vault is its own file, opened anew, on a driver whose transactions belong to a thread.
 */
@RunWith(RobolectricTestRunner::class)
class EarlierVaultPlansTest {
    @get:Rule
    val compose = createComposeRule()

    @Test(timeout = LIMIT)
    fun plansFollowThroughAResetAndDownloadAgain() =
        afterReset {
            unlockNewBudget()

            assertEquals("Holiday", goalName(NOW_ID, "goal-1"))
            assertEquals("Surprise", goalName(NOW_ID, "goal-2"))
            assertTrue(shared(NOW_ID, "goal-2").let { it.isNotEmpty() && true !in it }, "private plans are never sent")
            assertEquals(emptyList(), session.strandedVaultPlans())
            assertTrue(BEFORE in vault.forgotten)
            assertNull(goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
        }

    @Test(timeout = LIMIT)
    fun aNewPasswordMovesNothingAndSaysWhereThePlansAre() =
        afterReset {
            vault.changeStoredPassword(BEFORE, "another-password")

            unlockNewBudget()

            assertNull(goalName(NOW_ID, "goal-1"))
            assertEquals("Holiday", goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertEquals(STRANDED, stranded())
        }

    @Test(timeout = LIMIT)
    fun theOldPasswordGivenAgainBringsThePlansBackWithoutARestart() =
        afterReset {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()
            // In Actual the newest key has the old password again, which the one in between didn't.
            vault.changeStoredPassword(NOW_ID, "another-password")
            vault.changeStoredPassword(BEFORE, SEALED_COPY_PASSWORD)

            // The new budget is picked without "Download again", so the vault in between stays.
            server.group = AGAIN_ID
            server.listed = listOf(AGAIN_ID)
            session.loadBudgets()
            unlockNewBudget(AGAIN_ID)

            assertEquals("Holiday", goalName(AGAIN_ID, "goal-1"))
            assertNull(goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertTrue(vault.hasStore(NOW_ID))
            assertEquals(emptyList(), stranded())
        }

    @Test(timeout = LIMIT)
    fun theNewPasswordTypedOnTheOldCopyKeepsItsNotice() = oldCopyTried(SEALED_COPY_PASSWORD)

    @Test(timeout = LIMIT)
    fun aWrongPasswordOnTheOldCopyKeepsItsNotice() = oldCopyTried("mistyped-password")

    /** The old copy, which the server no longer has, is opened with a [password] its vault doesn't take. */
    private fun oldCopyTried(password: String) =
        afterReset {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            assertNotEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, BEFORE, password))

            assertEquals(STRANDED, stranded())
        }

    @Test(timeout = LIMIT)
    fun afterARestartWithNoListYetTheNoticeStillNamesTheBudget() =
        afterReset(listLoaded = false, shows = mapOf(GIVE_PASSWORD to 1)) {
            vault.changeStoredPassword(BEFORE, "another-password")

            unlockNewBudget()
        }

    @Test(timeout = LIMIT)
    fun aNameStoredEmptyIsFilledIn() = storedName("")

    @Test(timeout = LIMIT)
    fun aRenamedBudgetIsCalledWhatTheListSays() = storedName("Former name")

    /** A name noted earlier, which the list now knows better. */
    private fun storedName(name: String) =
        afterReset(shows = mapOf(GIVE_PASSWORD to 1)) {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            AppPreferencesStore(main).putValue("internal:stranded-plans:$BEFORE", name)
            AppPreferencesStore(main).putValue("internal:old-vault-name:$BEFORE", name)
        }

    @Test(timeout = LIMIT)
    fun aVaultWithoutPlansAsksForNoPassword() =
        afterReset(plans = false) {
            vault.changeStoredPassword(BEFORE, "another-password")

            unlockNewBudget()

            assertTrue(vault.hasStore(BEFORE))
            assertEquals(emptyList(), stranded())
        }

    @Test(timeout = LIMIT)
    fun aMoveWithoutAPasswordIsTriedAgainAtTheNextSync() =
        afterReset {
            vault.reopen(BEFORE).run("CREATE TRIGGER cut BEFORE DELETE ON planning_messages BEGIN SELECT RAISE(ABORT, 'cut'); END")
            unlockNewBudget()
            vault.reopen(BEFORE).run("DROP TRIGGER cut")
            session.forgetEncryptionPasswords()
            session.settleEarlierVaults(NOW_ID)

            assertEquals(emptyList(), stranded())
            session.synchronize(NOW_ID, SEALED_COPY_PASSWORD)

            assertNull(goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
        }

    @Test(timeout = LIMIT)
    fun aPhotoWhoseTransactionIsGoneIsSaidNotToHaveMoved() =
        afterReset(photo = true, shows = mapOf(LEFT to 1, GIVE_PASSWORD to 0, LOCKED to 0)) {
            unlockNewBudget()

            assertEquals("Holiday", goalName(NOW_ID, "goal-1"))
        }

    @Test(timeout = LIMIT)
    fun newerPlansKeepTheOldPasswordFromBeingSuggested() =
        afterReset(shows = mapOf(LOCKED to 1, GIVE_PASSWORD to 0)) {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            saveGoal(NOW_ID, "goal-3", "New bike")
        }

    @Test(timeout = LIMIT)
    fun twoOldVaultsSayTheSameThingOnce() =
        afterReset(shows = mapOf(GIVE_PASSWORD to 1)) {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()
            saveGoal(NOW_ID, "goal-3", "New bike")
            resetAgain()
            vault.changeStoredPassword(NOW_ID, "third-password")

            unlockNewBudget(AGAIN_ID)
        }

    @Test(timeout = LIMIT)
    fun plansSavedInAnOpenVaultAreNoted() =
        afterReset {
            unlockNewBudget()

            saveGoal(NOW_ID, "goal-3", "New bike")

            withTimeout(WAIT_MILLIS) {
                while (AppPreferencesStore(main).read()["internal:vault-plans:$NOW_ID"] != "true") delay(1)
            }
        }

    @Test(timeout = LIMIT)
    fun aBudgetNoLongerEncryptedIsOnlyToldWhereThePlansAre() =
        afterReset(encryptedNow = false) {
            session.synchronize(NOW_ID, null)

            assertNull(session.syncError)
            assertEquals("Holiday", goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertEquals(STRANDED, stranded())
        }

    @Test(timeout = LIMIT)
    fun savedTransactionsFollowAResetOnce() =
        afterReset(plans = false, waiting = 2) {
            unlockNewBudget()

            assertEquals(0, session.sealedWaitingCount(BEFORE))
            assertEquals(2, session.sealedWaitingCount(NOW_ID))
            assertEquals(2, session.heldEntriesFor(NOW_ID).size)
            assertEquals(false, vault.hasStore(BEFORE))
            session.synchronize(NOW_ID, SEALED_COPY_PASSWORD)
            assertEquals(2, session.sealedWaitingCount(NOW_ID))
            assertEquals(emptyList(), stranded())
        }

    @Test(timeout = LIMIT)
    fun aMoveThatNeverReachedActualKeepsTheOldVault() =
        afterReset(plans = false, waiting = 2, unsentMove = true) {
            unlockNewBudget()

            assertEquals(2, session.sealedWaitingCount(NOW_ID))
            assertTrue(vault.hasStore(BEFORE))
            val kept = LocalBudgetRepository(vault.reopen(BEFORE)) { 1_000L }.budgetWrites(BEFORE)
            assertEquals(listOf("uncertain"), kept.map { it.status })
            assertTrue(BEFORE in session.loadCachedBudgets().map { it.budgetId })
        }

    @Test(timeout = LIMIT)
    fun aNewPasswordSaysHowManyWaitAndTheOldOneGivenAgainBringsThem() =
        afterReset(waiting = 2, shows = mapOf(ENTRIES_LOCKED to 0)) {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            val said = session.strandedVaultPlans().single { it.waiting > 0 }
            assertEquals(Triple(BEFORE, 2, true), Triple(said.budgetId, said.waiting, said.locked))
            assertEquals(0, session.sealedWaitingCount(NOW_ID))
            assertNull(session.signOutBlocker())
            val erased = session.budgetIdsKeepingNames() + session.budgetServerMap().keys
            assertEquals(2, session.lockedSealedCount(erased))

            vault.changeStoredPassword(NOW_ID, "another-password")
            vault.changeStoredPassword(BEFORE, SEALED_COPY_PASSWORD)
            server.group = AGAIN_ID
            server.listed = listOf(AGAIN_ID)
            session.loadBudgets()
            unlockNewBudget(AGAIN_ID)

            assertEquals(2, session.sealedWaitingCount(AGAIN_ID))
            assertEquals(0, session.sealedWaitingCount(BEFORE))
        }

    /** The tester's other way in: the old copy's unlock screen with the new password, then the new budget from the list. */
    @Test(timeout = LIMIT)
    fun theNewPasswordTriedOnTheOldCopyLosesNoSavedTransaction() =
        afterReset(plans = false, waiting = 2, shows = mapOf(ENTRIES_LOCKED to 1)) {
            vault.changeStoredPassword(BEFORE, "another-password")
            assertNotEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, BEFORE, SEALED_COPY_PASSWORD))
            unlockNewBudget()

            assertEquals(2, session.sealedWaitingCount(BEFORE))
            assertTrue(vault.hasStore(BEFORE))
        }

    @Test(timeout = LIMIT)
    fun savedTransactionsAreGivenUpOnlyWhenAsked() =
        afterReset(plans = false, waiting = 2) {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            session.discardStrandedEntries(BEFORE)

            assertEquals(0, session.sealedWaitingCount(BEFORE))
            // Its copy is locked, so nothing can tell that the vault holds nothing Actual lacks.
            assertTrue(vault.hasStore(BEFORE))
            assertEquals(emptyList(), stranded())
        }

    @Test(timeout = LIMIT)
    fun anotherFilesVaultIsLeftAlone() =
        afterReset {
            AppPreferencesStore(main).putValue("internal:budget-file:$BEFORE", "file-2")

            unlockNewBudget()

            assertNull(goalName(NOW_ID, "goal-1"))
            assertEquals("Holiday", goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertEquals(emptyList(), session.strandedVaultPlans())
        }

    @Test(timeout = LIMIT)
    fun aMoveCutShortClosesTheOldVaultAndFinishesAtTheNextSync() =
        afterReset {
            vault.reopen(BEFORE).run("CREATE TRIGGER cut BEFORE DELETE ON planning_messages BEGIN SELECT RAISE(ABORT, 'cut'); END")

            unlockNewBudget()

            assertEquals("Holiday", goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertEquals(emptyList(), stranded())
            assertTrue(BEFORE in vault.forgotten)
            val arrived = messageCount(NOW_ID)

            vault.reopen(BEFORE).run("DROP TRIGGER cut")
            session.synchronize(NOW_ID, SEALED_COPY_PASSWORD)

            assertNull(goalName(vault.reopen(BEFORE), BEFORE, "goal-1"))
            assertEquals("Holiday", goalName(NOW_ID, "goal-1"))
            assertEquals(arrived, messageCount(NOW_ID))
            assertEquals(emptyList(), session.strandedVaultPlans())
        }

    @Test(timeout = LIMIT)
    fun removingTheOldBudgetForgetsWhatWasSaidAboutItsPlans() =
        afterReset {
            vault.changeStoredPassword(BEFORE, "another-password")
            unlockNewBudget()

            assertEquals(STRANDED, stranded())
            session.eraseBudgetFromDevice(BEFORE, vault)

            assertEquals(emptyList(), session.strandedVaultPlans())
            val remembered = AppPreferencesStore(main).read().filterKeys { it.endsWith(":$BEFORE") }
            // Only the inbox key is left, which erasing empties rather than removes.
            assertEquals(mapOf("internal:inbox-public-key-v2:$BEFORE" to ""), remembered)
        }

    private fun afterReset(
        encryptedNow: Boolean = true,
        plans: Boolean = true,
        photo: Boolean = false,
        listLoaded: Boolean = true,
        waiting: Int = 0,
        unsentMove: Boolean = false,
        shows: Map<String, Int> = emptyMap(),
        check: suspend Reset.() -> Unit,
    ) {
        val main = newDatabase()
        val vault = FileVault()
        // One device: both starts read the planning keys from the same store.
        val keys = memoryCredentialStore()
        // The copies stay on the device through the reset.
        val sealed = SealedFilesOnDisk()
        var session: TandemMobileSession? = null
        var shown by mutableStateOf(true)
        try {
            val now =
                runBlocking {
                    AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                    val before =
                        EncryptedActualServer().apply {
                            group = BEFORE
                            listed = listOf(BEFORE)
                        }
                    val old = session(main, vault, before, keys, sealed)
                    old.restoreStoredSession()
                    old.loadBudgets()
                    assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, old.unlockEncryptedBudget(vault, BEFORE, SEALED_COPY_PASSWORD))
                    old.synchronize(BEFORE, SEALED_COPY_PASSWORD)
                    val store = checkNotNull(old.planning.planningStore(BEFORE))
                    if (plans) {
                        store.put("goal-1", SavingsGoal.TYPE, goal("Holiday"))
                        store.put("goal-2", SavingsGoal.TYPE, JsonObject(goal("Surprise") + (PRIVATE to JsonPrimitive(true))))
                    }
                    if (photo) store.put("deleted-transaction", ReceiptPhotos.TYPE, goal("Receipt"))

                    if (unsentMove) old.saveMoveOnly(before)

                    before.group = NOW_ID
                    before.listed = listOf(NOW_ID)
                    old.replacedBudgets.report(BEFORE, FILE_HAS_RESET_ERROR_CODE)
                    // On a copy with nothing to keep it would drop the vault, so the new budget is just picked from the list.
                    if (plans) old.downloadBudgetAgainOrKeepChanges(BEFORE, vault, SEALED_COPY_PASSWORD)
                    old.unbindEncryptedBudgetDatabase()
                    old.stopWork()
                    repeat(waiting) { vault.save(main, it) }

                    val server = EncryptedActualServer(encryptedNow)
                    val now = session(main, vault, server, keys, if (encryptedNow) sealed else plainFiles())
                    session = now
                    now.restoreStoredSession()
                    // Without, as at a start straight into a budget.
                    if (listLoaded) now.loadBudgets()
                    Reset(now, main, vault, server).check()
                    now
                }
            if (shows.isNotEmpty()) {
                compose.setContent {
                    TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) { if (shown) KeptCopyNotices(now) }
                }
                compose.waitUntil(WAIT_MILLIS) {
                    shows.all { (text, count) -> compose.onAllNodesWithText(text).fetchSemanticsNodes().size == count }
                }
            }
        } finally {
            shown = false
            compose.waitForIdle()
            runBlocking { session?.stopWork() }
            vault.closeAll()
            main.close()
        }
    }

    private fun session(
        main: TandemDatabase,
        vault: EncryptedBudgetVault,
        server: EncryptedActualServer,
        keys: DeviceCredentialStore,
        files: ActualBudgetFiles,
    ) = TandemMobileSession(
        TandemApiClient(http = server.http, budgetFiles = files),
        main,
        { 1_000L },
        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
        budgetVault = vault,
    ).also { it.planning.keyring = PlanningKeyring(keys) }

    private fun plainFiles() = AndroidActualBudgetFiles(RuntimeEnvironment.getApplication(), AndroidSQLiteDriver())

    private fun goal(name: String) = JsonObject(mapOf("name" to JsonPrimitive(name)))
}

/** Moves money, marked done and saved in the copy, with an upload that fails. */
private suspend fun TandemMobileSession.saveMoveOnly(server: EncryptedActualServer) {
    val password = SEALED_COPY_PASSWORD
    val group = apiClient.createBudgetCategoryGroup(BEFORE, "Home", false, password, "group")
    val food = apiClient.createBudgetCategory(BEFORE, group, "Food", password, "food")
    val rent = apiClient.createBudgetCategory(BEFORE, group, "Rent", password, "rent")
    synchronize(BEFORE, password)
    val payload = """{"month":"2026-11","fromCategoryId":"$food","toCategoryId":"$rent","amountMinor":100}"""
    val move =
        QueuedBudgetReorder(
            BEFORE,
            "budget-2026-11",
            BudgetReorderKind.MOVE_BUDGET_MONEY,
            "$food:$rent",
            null,
            emptyList(),
            password,
            payloadJson = payload,
        )
    assertTrue(budgetQueue.persistBudgetReorderQueueMutation { it.enqueue(move) })
    stopWork()
    val rows = checkNotNull(repository)
    val operationId = rows.budgetWrites(BEFORE).single().operationId
    assertTrue(rows.beginBudgetMutation(operationId))
    server.uploadsFail = true
    assertFails { apiClient.moveMoneyBetweenCategories(BEFORE, "2026-11", food, rent, 100, password, operationId) }
    server.uploadsFail = false
    rows.completeBudgetMutation(operationId)
    // As the watch on the open vault does once nothing in it is waiting.
    markVaultUnsentEdits(BEFORE, unsent = false)
}

private suspend fun TandemDatabase.run(sql: String) = useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }

private class Reset(
    val session: TandemMobileSession,
    val main: TandemDatabase,
    val vault: FileVault,
    val server: EncryptedActualServer,
) {
    suspend fun unlockNewBudget(budgetId: String = NOW_ID) {
        assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, session.unlockEncryptedBudget(vault, budgetId, SEALED_COPY_PASSWORD))
    }

    suspend fun stranded() = session.strandedVaultPlans().map { it.budgetId }

    suspend fun saveGoal(
        budgetId: String,
        recordId: String,
        name: String,
    ) {
        val store = checkNotNull(session.planning.planningStore(budgetId))
        store.put(recordId, SavingsGoal.TYPE, JsonObject(mapOf("name" to JsonPrimitive(name))))
    }

    /** "Reset sync" once more, then "Download again" on the budget open until now. */
    suspend fun resetAgain() {
        server.group = AGAIN_ID
        server.listed = listOf(AGAIN_ID)
        session.replacedBudgets.report(NOW_ID, FILE_HAS_RESET_ERROR_CODE)
        session.downloadBudgetAgainOrKeepChanges(NOW_ID, vault, SEALED_COPY_PASSWORD)
        session.loadBudgets()
    }

    suspend fun goalName(
        budgetId: String,
        recordId: String,
    ): String? = goalName(checkNotNull(session.budgetStorage).database, budgetId, recordId)

    suspend fun goalName(
        database: TandemDatabase,
        budgetId: String,
        recordId: String,
    ): String? {
        val store =
            PlanningStore(database.planningRecordDao(), budgetId, { session.planning.keyring.cipherFor(budgetId) }, UnlockedWriteLock) {
                1_000L
            }
        return (store.find(recordId)?.get("name") as? JsonPrimitive)?.content
    }

    suspend fun shared(
        budgetId: String,
        recordId: String,
    ) = dao().messagesFor(budgetId, recordId).map { it.shared }

    suspend fun messageCount(budgetId: String) = dao().allMessages(budgetId).size

    private fun dao() = assertNotNull(session.budgetStorage).database.planningRecordDao()
}

private class MemoryInbox : InboxFile {
    private val lines = mutableListOf<String>()

    override suspend fun append(line: String) {
        lines += line
    }

    override suspend fun lines(): List<String> = lines.toList()

    override suspend fun remove(handled: Set<String>) {
        lines.removeAll(handled)
    }
}

/** Vaults kept as files, each with the password that opens it. */
private class FileVault : EncryptedBudgetVault {
    private val stores = mutableMapOf<String, Pair<String, String>>()
    private val connections = mutableListOf<TandemDatabase>()
    private var files = 0

    /** Budgets whose key was dropped again after their vault was opened. */
    val forgotten = mutableListOf<String>()

    fun changeStoredPassword(
        budgetId: String,
        password: String,
    ) {
        stores[budgetId] = checkNotNull(stores[budgetId]).first to password
    }

    private val inboxes = mutableMapOf<String, MemoryInbox>()

    override fun inboxFile(budgetId: String): InboxFile = inboxes.getOrPut(budgetId) { MemoryInbox() }

    /** A transaction automation saves for the budget before the reset, while it's locked. */
    suspend fun save(
        main: TandemDatabase,
        number: Int,
    ) {
        val input = AutomationTransactionInput("-$number.40", "Corner Café", account = "Holiday card")
        sealAutomatedTransaction(main, inboxFile(BEFORE), BEFORE, input, "Tasker", "2026-11-12", 1_000L)
    }

    fun reopen(budgetId: String) = connect(checkNotNull(stores[budgetId]).first)

    fun closeAll() = connections.forEach { runCatching { it.close() } }

    private fun connect(name: String): TandemDatabase {
        val context = RuntimeEnvironment.getApplication()
        val path = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val builder = Room.databaseBuilder<TandemDatabase>(context = context, name = path.absolutePath)
        return openTandemDatabase(builder.setQueryCoroutineContext(Dispatchers.IO), AndroidSQLiteDriver()).also { connections += it }
    }

    override fun hasStore(budgetId: String) = budgetId in stores

    override suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase? = stores[budgetId]?.takeIf { it.second == password }?.let { connect(it.first) }

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget {
        val name = "vault-${files++}-${System.nanoTime()}.db"
        val created = connect(name)
        return object : PendingEncryptedBudget {
            override val database = created

            override suspend fun commit() {
                stores[budgetId] = name to password
            }

            override suspend fun discard() = Unit
        }
    }

    override fun forgetKey(budgetId: String) {
        forgotten += budgetId
    }

    override fun delete(budgetId: String) {
        stores.remove(budgetId)
        inboxes.remove(budgetId)
    }

    override fun deleteAll() = stores.clear()
}
