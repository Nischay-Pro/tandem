package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.data.database.SealedKey
import app.tandemforactual.data.database.SetAsideCopy
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.SELECTED_BUDGET_PREFERENCE
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.serverIdentity
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.session.budget.updateBudgetReorderQueue
import app.tandemforactual.ui.core.state.MainCloudStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BEFORE = "budget-before-encryption"
private val QUESTION = EarlierCopyQuestion(BEFORE, "Home")

/**
 * The copy left behind when a sync reset gave the file a new sync group, as turning encryption on in another client
 * does. Each starts the way the app does into a budget, without ever asking for the budget list.
 */
@RunWith(RobolectricTestRunner::class)
class EarlierCopiesTest {
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    @Test
    fun theOldCopyIsAskedAboutOnceTheEncryptedBudgetHasSynced() =
        withEarlierCopy {
            sync()

            assertEquals(QUESTION, session.earlierCopies.question)
            assertEquals(emptyList(), copies.removed + copies.retired)
            assertEquals("Holiday", goalName("budget-1"), "plans follow to the new budget")
            assertNull(goalName(BEFORE))
        }

    @Test
    fun choosingRemoveDeletesTheOldCopy() =
        withEarlierCopy {
            sync()

            session.answerEarlierCopy(QUESTION, remove = true)

            assertEquals(listOf(BEFORE), copies.removed)
            assertFalse(BEFORE in repository.findCachedBudgetIds())
            assertFalse(session.cachedBudgets.any { it.budgetId == BEFORE })
            assertEquals("Holiday", goalName("budget-1"))
        }

    @Test
    fun aKeptCopyIsNotAskedAboutAgainAndCanBeRemovedLater() =
        withEarlierCopy {
            sync()
            session.answerEarlierCopy(QUESTION, remove = false)

            sync()

            assertNull(session.earlierCopies.question)
            assertEquals(listOf(QUESTION), session.keptEarlierCopies())
            session.answerEarlierCopy(QUESTION, remove = true)
            assertEquals(listOf(BEFORE), copies.removed)
            assertEquals(emptyList(), session.keptEarlierCopies())
        }

    @Test
    fun aChangeWrittenAfterTheQuestionKeepsTheCopy() =
        withEarlierCopy {
            sync()
            repository.enqueueWrite(anEdit())

            session.answerEarlierCopy(QUESTION, remove = true)

            assertEquals(emptyList(), copies.removed)
            assertTrue(BEFORE in repository.findCachedBudgetIds())
        }

    @Test
    fun afterAResetWithoutEncryptionTheCopyIsSetAsideWithoutAsking() =
        withEarlierCopy(encrypted = false) {
            sync()

            assertNull(session.earlierCopies.question)
            assertEquals(listOf(BEFORE), copies.retired)
            assertEquals(emptyList(), copies.removed)
            assertFalse(BEFORE in repository.findCachedBudgetIds())
            assertEquals("Holiday", goalName("budget-1"))
        }

    @Test
    fun aWrongPasswordOrAFailedSyncDropsNothing() =
        withEarlierCopy {
            session.synchronize("budget-1", "not the password")
            server.syncFails = true
            sync()

            assertUntouched()
            assertEquals("Holiday", goalName(BEFORE))
        }

    @Test
    fun aQueuedBudgetChangeKeepsTheCopy() =
        withEarlierCopy {
            session.budgetQueue.updateBudgetReorderQueue {
                it.enqueue(
                    QueuedBudgetReorder(BEFORE, "essentials", BudgetReorderKind.CATEGORY, "rent", null, listOf("rent"), null),
                )
            }

            sync()

            assertUntouched()
        }

    @Test
    fun anUnreadableQueueKeepsEveryCopy() =
        withEarlierCopy(queue = UnreadableQueue, goal = false) {
            removeFromTheList()

            assertUntouched()
        }

    @Test
    fun aKeptCopyIsRemovedFromTheListWithoutASync() =
        withEarlierCopy(goal = false) {
            removeFromTheList()

            assertEquals(listOf(BEFORE), copies.removed)
        }

    @Test
    fun anUnsentEditKeepsTheCopyWhichSaysItIsOnlyHere() =
        withEarlierCopy {
            repository.enqueueWrite(anEdit())

            sync()

            assertUntouched()
            assertEquals(setOf(BEFORE), session.budgetsKeepingChanges())
        }

    @Test
    fun aChangeOnlyInTheCopyKeepsIt() =
        withEarlierCopy(OldCopy(changes = 1)) {
            sync()

            assertUntouched()
            val listed = session.cachedBudgets.filter { it.budgetId == BEFORE }
            val states = session.observeBudgetCopies(listed, vault = null).first { it[BEFORE]?.waiting == 1 }
            assertTrue(states.getValue(BEFORE).onlyHere)
        }

    @Test
    fun aLockedVaultsUnsentEditsKeepTheCopy() =
        withEarlierCopy {
            AppPreferencesStore(database).putValue(VAULTS_WITH_UNSENT_EDITS_KEY, BEFORE)

            sync()

            assertUntouched()
        }

    @Test
    fun aSetAsideCopyWithChangesKeepsTheCopy() =
        withEarlierCopy(OldCopy(setAsideChanges = 1)) {
            sync()

            assertUntouched()
        }

    @Test
    fun aCopyThatCantBeReadStays() =
        withEarlierCopy(OldCopy(readableOnce = true)) {
            sync()

            assertUntouched()
        }

    @Test
    fun anUnsavedTransactionsPhotoKeepsTheCopy() =
        withEarlierCopy {
            database.draftPhotoDao().put(DraftPhotoEntity(BEFORE, "draft-1", 1_000L, byteArrayOf(1)))

            sync()

            assertUntouched()
        }

    @Test
    fun aPlanTheNewBudgetHasDifferentlyKeepsTheOldOne() =
        withEarlierCopy {
            putGoal("budget-1", "Summer holiday")

            sync()

            assertUntouched()
            assertEquals("Summer holiday", goalName("budget-1"))
            assertEquals("Holiday", goalName(BEFORE))
        }

    @Test
    fun theOpenBudgetStays() =
        withEarlierCopy {
            session.observedBudgetId = BEFORE

            sync()

            assertUntouched()
        }

    @Test
    fun theChosenBudgetStays() =
        withEarlierCopy {
            AppPreferencesStore(database).putValue(SELECTED_BUDGET_PREFERENCE, BEFORE)

            sync()

            assertUntouched()
        }

    @Test
    fun anotherServersCopyStays() =
        withEarlierCopy {
            ownedBy(serverIdentity(SECOND_SERVER, "actual:second.example.test"))

            sync()

            assertUntouched()
        }

    @Test
    fun anotherSignInsCopyStays() =
        withEarlierCopy {
            // The list first, as a server with one sign-in takes over every copy while reading it the first time.
            session.loadBudgets()
            ownedBy(serverIdentity(FIRST_SERVER, "$FIRST_PRINCIPAL#someone-else"))

            sync()

            assertUntouched()
        }

    @Test
    fun aBudgetTheServerNoLongerHasNeverReadsAsSynced() {
        assertEquals(MainCloudStatus.SAVED_HERE, MainCloudStatus.SYNCED.savedOnlyHereWhen(true))
        assertEquals(MainCloudStatus.SYNCED, MainCloudStatus.SYNCED.savedOnlyHereWhen(false))
        assertEquals(MainCloudStatus.ERROR, MainCloudStatus.ERROR.savedOnlyHereWhen(true))
    }

    private fun withEarlierCopy(
        copies: OldCopy = OldCopy(),
        encrypted: Boolean = true,
        queue: BudgetMutationQueuePersistence? = null,
        goal: Boolean = true,
        check: suspend Scene.() -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 1_000L }
            AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            repository.saveEarlierBudget()
            val server = EncryptedActualServer(encrypted)
            val session =
                TandemMobileSession(
                    TandemApiClient(http = server.http, budgetFiles = copies),
                    database,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                    budgetMutationQueuePersistenceOverride = queue,
                )
            val scene = Scene(session, repository, database, copies, server, encrypted)
            if (goal) scene.putGoal(BEFORE, "Holiday")
            session.restoreStoredSession()
            session.loadCachedBudgets()
            scene.check()
            session.stopWork()
        } finally {
            database.close()
        }
    }

    private suspend fun LocalBudgetRepository.saveEarlierBudget() =
        applyFullSnapshot(
            budgetId = BEFORE,
            generation = "generation-1",
            cursor = "cursor-1",
            expectedCheckpoint = null,
            records =
                listOf(
                    RemoteBudgetRecord(
                        budgetId = BEFORE,
                        recordType = "transaction",
                        recordId = "txn-1",
                        revision = "revision-1",
                        bodyJson = """{"id":"txn-1","amount":-4250,"account":"checking"}""",
                        generation = "generation-1",
                    ),
                ),
        )
}

private class Scene(
    val session: TandemMobileSession,
    val repository: LocalBudgetRepository,
    val database: TandemDatabase,
    val copies: OldCopy,
    val server: EncryptedActualServer,
    private val encrypted: Boolean,
) {
    suspend fun sync() {
        session.synchronize("budget-1", SEALED_COPY_PASSWORD.takeIf { encrypted })
    }

    private fun goals(budgetId: String) =
        PlanningStore(database.planningRecordDao(), budgetId, { session.planning.keyring.cipherFor(budgetId) }, UnlockedWriteLock) {
            1_000L
        }

    suspend fun putGoal(
        budgetId: String,
        name: String,
    ) = goals(budgetId).put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf("name" to JsonPrimitive(name))))

    suspend fun goalName(budgetId: String): String? = (goals(budgetId).find("goal-1")?.get("name") as? JsonPrimitive)?.content

    suspend fun ownedBy(owner: String) =
        AppPreferencesStore(database).putValue(AppPreferencesStore.BUDGET_SERVERS_KEY, """{"$BEFORE":${JsonPrimitive(owner)}}""")

    /** A cold start, then "Remove" on the old copy in the budget list. */
    suspend fun removeFromTheList() {
        AppPreferencesStore(database).putValue(SELECTED_BUDGET_PREFERENCE, "budget-1")
        session.answerEarlierCopy(EarlierCopyQuestion(BEFORE, "Household"), remove = true)
    }

    suspend fun assertUntouched() {
        assertNull(session.earlierCopies.question)
        assertEquals(emptyList(), copies.removed + copies.retired)
        assertTrue(BEFORE in repository.findCachedBudgetIds())
    }

    fun anEdit() =
        LocalWriteRequest(
            operationId = "edit-1",
            idempotencyKey = "edit-1-key",
            budgetId = BEFORE,
            recordType = "transaction",
            recordId = "txn-1",
            action = LocalWriteAction.UPDATE,
            baseRevision = "revision-1",
            baseSnapshotJson = """{"id":"txn-1","amount":-4250,"account":"checking"}""",
            patchJson = """{"amount":-4300}""",
            optimisticJson = """{"id":"txn-1","amount":-4300,"account":"checking"}""",
            createdAtEpochMs = 1_000L,
            optimisticProjection = LocalRecordProjection("2026-11-12", "checking", null, null, -4300L, null),
        )
}

private object UnreadableQueue : BudgetMutationQueuePersistence {
    override suspend fun read(): LocalBudgetMutationQueueSnapshot = error("The queue can't be read")

    override suspend fun replace(
        items: List<app.tandemforactual.data.store.LocalBudgetMutationOutboxItem>,
        metadataJson: String,
        supersededOperationIds: Set<String>,
    ) = error("The queue can't be written")
}

/**
 * An unencrypted copy of the file the server's budget holds, with [changes] no sync confirmed, beside whatever that
 * budget downloads.
 */
private class OldCopy(
    private val changes: Int = 0,
    private val setAsideChanges: Int = 0,
    private val readableOnce: Boolean = false,
    private val sealed: SealedFilesOnDisk = SealedFilesOnDisk(),
) : ActualBudgetFiles by sealed {
    val removed = mutableListOf<String>()
    val retired = mutableListOf<String>()
    private val downloaded = mutableMapOf<String, File>()
    private var opened = false

    override val budgetIds: Set<String> get() = setOf("budget-1", BEFORE) - (removed + retired).toSet()

    override fun open(budgetId: String): ActualDatabase? {
        if (budgetId != BEFORE) return downloaded[budgetId]?.let(::database)
        if (budgetId in removed + retired) return null
        check(!readableOnce || !opened) { "The copy can't be read" }
        opened = true
        return database(File.createTempFile("earlier", ".sqlite")).also { fill(it, changes) }
    }

    override fun install(
        budgetId: String,
        bytes: ByteArray,
    ): ActualDatabase {
        val file = File.createTempFile("downloaded", ".sqlite").apply { writeBytes(bytes) }
        downloaded[budgetId] = file
        return database(file)
    }

    override fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey?,
    ): ActualDatabase {
        if (sealed != null) return this.sealed.installFile(budgetId, path, sealed)
        return install(budgetId, File(path).readBytes()).also { File(path).delete() }
    }

    override fun setAsideCopies(budgetId: String): List<SetAsideCopy> {
        if (budgetId != BEFORE || setAsideChanges == 0) return emptyList()
        return listOf(SetAsideCopy(keyInfo = null) { database(File.createTempFile("aside", ".sqlite")).also { fill(it, setAsideChanges) } })
    }

    private fun database(file: File) = ActualDatabase(AndroidSQLiteDriver().open(file.path))

    private fun fill(
        db: ActualDatabase,
        changes: Int,
    ) {
        db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
        db.execute("INSERT INTO messages_clock VALUES (1, ?)", """{"timestamp":"${stamp(0)}","merkle":{}}""")
        db.execute(
            "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, " +
                "dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, value BLOB NOT NULL)",
        )
        repeat(changes) {
            db.execute("INSERT INTO messages_crdt VALUES (NULL, ?, 'payees', 'payee-1', 'name', 'S:Grocer')", stamp(it + 1))
        }
        db.execute(
            "CREATE TABLE tandem_direct_sync " +
                "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT, confirmed INTEGER)",
        )
        db.execute("INSERT INTO tandem_direct_sync VALUES (1, 'file-1', ?, NULL, 0)", BEFORE)
    }

    private fun stamp(counter: Int) = "2026-11-12T00:00:00.000Z-000$counter-0123456789abcdef"

    override fun remove(budgetId: String) {
        removed += budgetId
    }

    override fun retire(
        budgetId: String,
        label: String,
    ) {
        retired += budgetId
    }
}
