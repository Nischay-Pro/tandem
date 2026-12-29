package app.tandemforactual.ui.core.session

import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.ui.core.state.MainCloudStatus
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BEFORE = "budget-before-encryption"

/** The copy left behind when encryption was turned on in another client, which gave the file a new sync group. */
@RunWith(RobolectricTestRunner::class)
class EarlierCopiesTest {
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    @Test
    fun theUnencryptedCopyGoesOnceTheEncryptedBudgetHasSynced() =
        withEarlierCopy(OldCopy()) { session, repository, database, copies ->
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertEquals(listOf(BEFORE), copies.removed)
            assertEquals(emptyList(), copies.retired)
            assertFalse(BEFORE in repository.findCachedBudgetIds())
            assertFalse(session.cachedBudgets.any { it.budgetId == BEFORE })
            assertTrue(database.planningRecordDao().all(BEFORE).isNotEmpty(), "plans are kept")
        }

    @Test
    fun aCopyWithChangesActualNeverGotStaysAndSaysItIsOnlyHere() =
        withEarlierCopy(OldCopy(changes = 1)) { session, repository, _, copies ->
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertEquals(emptyList(), copies.removed + copies.retired)
            assertTrue(BEFORE in repository.findCachedBudgetIds())
            assertEquals(setOf(BEFORE), session.budgetsKeepingChanges())
            val listed = session.cachedBudgets.filter { it.budgetId == BEFORE }
            val states = session.observeBudgetCopies(listed, vault = null).first { it[BEFORE]?.waiting == 1 }
            assertTrue(states.getValue(BEFORE).onlyHere)
        }

    @Test
    fun aCopyThatCantBeReadStays() =
        withEarlierCopy(OldCopy(readableOnce = true)) { session, repository, _, copies ->
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertEquals(emptyList(), copies.removed + copies.retired)
            assertTrue(BEFORE in repository.findCachedBudgetIds())
        }

    @Test
    fun aCopyThatIsOpenStays() =
        withEarlierCopy(OldCopy()) { session, repository, _, copies ->
            session.observedBudgetId = BEFORE

            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertEquals(emptyList(), copies.removed + copies.retired)
            assertTrue(BEFORE in repository.findCachedBudgetIds())
        }

    @Test
    fun aBudgetTheServerNoLongerHasNeverReadsAsSynced() {
        assertEquals(MainCloudStatus.OFF, MainCloudStatus.SYNCED.savedOnlyHereWhen(true))
        assertEquals(MainCloudStatus.SYNCED, MainCloudStatus.SYNCED.savedOnlyHereWhen(false))
        assertEquals(MainCloudStatus.ERROR, MainCloudStatus.ERROR.savedOnlyHereWhen(true))
    }

    private fun withEarlierCopy(
        copies: OldCopy,
        check: suspend (TandemMobileSession, LocalBudgetRepository, TandemDatabase, OldCopy) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 1_000L }
            AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            repository.saveEarlierBudget()
            val session =
                TandemMobileSession(
                    TandemApiClient(http = EncryptedActualServer().http, budgetFiles = copies),
                    database,
                    { 1_000L },
                    memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                )
            val keyring = session.planning.keyring
            PlanningStore(database.planningRecordDao(), BEFORE, { keyring.cipherFor(BEFORE) }, UnlockedWriteLock) { 1_000L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            session.restoreStoredSession()
            session.loadBudgets()
            session.loadCachedBudgets()
            check(session, repository, database, copies)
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

/** The encrypted budget's copy beside an unencrypted one of the same file with [changes] no sync confirmed. */
private class OldCopy(
    private val changes: Int = 0,
    private val readableOnce: Boolean = false,
    private val sealed: SealedFilesOnDisk = SealedFilesOnDisk(),
) : ActualBudgetFiles by sealed {
    val removed = mutableListOf<String>()
    val retired = mutableListOf<String>()
    private var opened = false

    override val budgetIds: Set<String> get() = setOf("budget-1", BEFORE) - removed.toSet()

    override fun open(budgetId: String): ActualDatabase? {
        if (budgetId != BEFORE || budgetId in removed) return null
        check(!readableOnce || !opened) { "The copy can't be read" }
        opened = true
        val file = File.createTempFile("earlier", ".sqlite")
        return ActualDatabase(AndroidSQLiteDriver().open(file.path)).also(::fill)
    }

    private fun fill(db: ActualDatabase) {
        db.execute("CREATE TABLE IF NOT EXISTS messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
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
