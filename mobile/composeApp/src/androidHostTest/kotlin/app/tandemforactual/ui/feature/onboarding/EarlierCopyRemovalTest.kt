package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.AndroidActualBudgetFiles
import app.tandemforactual.data.database.SealedKey
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.budgetNeed
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.ui.core.session.BEFORE
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.FIRST_PRINCIPAL
import app.tandemforactual.ui.core.session.FIRST_SERVER
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.SealedFilesOnDisk
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.firstOwner
import app.tandemforactual.ui.core.session.loadCachedBudgets
import app.tandemforactual.ui.core.session.memoryCredentialStore
import app.tandemforactual.ui.core.session.restoreStoredSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.storedSession
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val PAYEE = "Corner Bakery"
private const val NOTE = "Saturday bread and rolls"
private const val KEPT = "internal:kept-earlier-copy:$BEFORE"

/** "Remove" and "Keep" as a person taps them, over a database and budget files that are really on disk. */
@RunWith(RobolectricTestRunner::class)
class EarlierCopyRemovalTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private val databaseFile = context.getDatabasePath("tandem.db")
    private val filesRoot = context.noBackupFilesDir.resolve("actual")
    private val files = RealFiles(AndroidActualBudgetFiles(context, AndroidSQLiteDriver()))
    private lateinit var database: TandemDatabase
    private lateinit var session: TandemMobileSession
    private var onPage by mutableStateOf(true)
    private var restarted by mutableStateOf(false)
    private lateinit var later: TandemMobileSession

    @Before
    fun open() =
        runBlocking<Unit> {
            databaseFile.parentFile?.mkdirs()
            database =
                openTandemDatabase(
                    Room
                        .databaseBuilder<TandemDatabase>(context = context, name = databaseFile.absolutePath)
                        .setQueryCoroutineContext(Dispatchers.IO),
                    AndroidSQLiteDriver(),
                )
            AppPreferencesStore(database).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
            saveOldRows()
            setOldCopyAside()
            session = newSession()
            session.restoreStoredSession()
            session.loadCachedBudgets()
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)
            assertEquals(BEFORE, session.earlierCopies.question?.budgetId)
            assertTrue(filesOfOldCopy().isNotEmpty())
            assertTrue(PAYEE in databaseBytes() && NOTE in databaseBytes())
            LocalBudgetRepository(database) { 1_000L }.enqueueWrite(unsentEdit())
        }

    private fun newSession() =
        TandemMobileSession(
            TandemApiClient(http = EncryptedActualServer().http, budgetFiles = files),
            database,
            { 1_000L },
            memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
        )

    private fun unsentEdit() =
        LocalWriteRequest(
            operationId = "edit-1",
            idempotencyKey = "edit-1-key",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "txn-2",
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = """{"amount":-1250}""",
            optimisticJson = """{"id":"txn-2","amount":-1250,"account":"checking"}""",
            createdAtEpochMs = 1_000L,
            optimisticProjection = LocalRecordProjection("2026-11-12", "checking", null, null, -1250L, null),
        )

    @After
    fun close() {
        runBlocking { session.stopWork() }
        database.close()
    }

    @Test
    fun removeInTheQuestionLeavesNothingReadable() {
        show { EarlierCopyDialog(session, quietScreen = true) }

        compose.onNodeWithText("Remove").performClick()

        awaitRemoved()
    }

    @Test
    fun removeFromTheNoticeFinishesAfterLeavingThePage() {
        session.earlierCopies.question = null
        show { KeptCopyNotices(session) }
        awaitNotice()
        compose.onNodeWithText("Remove").performClick()

        compose.onAllNodesWithText("Remove").onLast().performClick()
        onPage = false
        compose.waitForIdle()

        awaitRemoved()
        onPage = true
        compose.waitForIdle()
        compose.onNodeWithText("unencrypted old copy", substring = true).assertDoesNotExist()
    }

    @Test
    fun keepInTheQuestionIsStored() {
        show { EarlierCopyDialog(session, quietScreen = true) }

        compose.onNodeWithText("Keep").performClick()

        awaitKept()
    }

    @Test
    fun keepFromTheNoticeIsStored() {
        session.earlierCopies.question = null
        show { KeptCopyNotices(session) }
        awaitNotice()
        compose.onNodeWithText("Remove").performClick()

        compose.onNodeWithText("Keep").performClick()
        onPage = false
        compose.waitForIdle()

        awaitKept()
    }

    @Test
    fun aFailedRemovalSaysSoAndCanBeTriedAgain() {
        session.earlierCopies.question = null
        sql("CREATE TRIGGER cut BEFORE DELETE ON budget_records BEGIN SELECT RAISE(ABORT, 'cut'); END")
        show { KeptCopyNotices(session) }
        awaitNotice()
        compose.onNodeWithText("Remove").performClick()

        compose.onAllNodesWithText("Remove").onLast().performClick()

        awaitText("Couldn’t remove")
        assertTrue(filesOfOldCopy().isNotEmpty())
        sql("DROP TRIGGER cut")
        compose.onNodeWithText("Remove").performClick()
        compose.onAllNodesWithText("Remove").onLast().performClick()
        awaitRemoved()
    }

    @Test
    fun aRemovalStoppedAfterTheRowsIsNotCalledDoneAndCanBeFinished() {
        files.removeFails = true
        session.earlierCopies.question = null
        show { KeptCopyNotices(session) }
        removeFromTheNotice()

        awaitText("Couldn’t remove")
        assertTrue(filesOfOldCopy().isNotEmpty())
        files.removeFails = false
        removeFromTheNotice()

        awaitRemoved()
    }

    @Test
    fun aLaterStartOffersAHalfRemovedCopyAgain() {
        files.removeFails = true
        session.earlierCopies.question = null
        show { if (restarted) KeptCopyNotices(later) else KeptCopyNotices(session) }
        removeFromTheNotice()
        awaitText("Couldn’t remove")
        files.removeFails = false

        later = newSession()
        runBlocking { later.restoreStoredSession() }
        restarted = true
        awaitText("An unencrypted old copy")
        removeFromTheNotice()

        awaitRemoved()
        runBlocking { later.stopWork() }
    }

    @Test
    fun aMarkLeftAfterTheFilesWentIsDroppedByTheNextLook() {
        sql(
            "CREATE TRIGGER cut BEFORE DELETE ON app_preferences WHEN OLD.name LIKE 'internal:earlier-copy:%' " +
                "BEGIN SELECT RAISE(ABORT, 'cut'); END",
        )
        session.earlierCopies.question = null
        show { KeptCopyNotices(session) }
        removeFromTheNotice()
        compose.waitUntil(WAIT_MILLIS) { filesOfOldCopy().isEmpty() }
        compose.waitForIdle()
        sql("DROP TRIGGER cut")

        onPage = false
        compose.waitForIdle()
        onPage = true
        // The page has to be composed again, which a wait that only reads the disk never does.
        compose.waitForIdle()

        awaitRemoved()
    }

    @Test
    fun aFailureFromTheQuestionAsksAgainAndSaysSo() {
        files.removeFails = true
        show { EarlierCopyDialog(session, quietScreen = true) }

        compose.onNodeWithText("Remove").performClick()

        awaitText("Couldn’t remove")
        files.removeFails = false
        compose.onNodeWithText("Remove").performClick()
        awaitRemoved()
    }

    @Test
    fun aRefusalFromTheQuestionSaysWhy() {
        show { EarlierCopyDialog(session, quietScreen = true) }
        awaitText("Remove old copy?")
        session.observedBudgetId = BEFORE

        compose.onNodeWithText("Remove").performClick()

        awaitText("Switch budgets to remove it")
        assertTrue(filesOfOldCopy().isNotEmpty())
    }

    private fun removeFromTheNotice() {
        awaitNotice()
        compose.onNodeWithText("Remove").performClick()
        compose.onAllNodesWithText("Remove").onLast().performClick()
    }

    private fun awaitNotice() = awaitText("old copy")

    private fun awaitText(text: String) =
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }

    private fun awaitRemoved() {
        compose.waitUntil(WAIT_MILLIS) { filesOfOldCopy().isEmpty() && preferences().keys.none { BEFORE in it } }
        runBlocking { assertEquals(false, BEFORE in LocalBudgetRepository(database) { 1_000L }.findCachedBudgetIds()) }
        assertFalse(PAYEE in databaseBytes(), "the old payee is still readable")
        assertFalse(NOTE in databaseBytes(), "the old note is still readable")
        runBlocking { assertEquals(BudgetNeed.UNSENT, LocalBudgetRepository(database) { 1_000L }.budgetNeed("budget-1")) }
        assertTrue(files.sealedKeyInfo("budget-1") != null, "the encrypted budget stays")
    }

    private fun awaitKept() {
        compose.waitUntil(WAIT_MILLIS) { KEPT in preferences() }
        assertTrue(filesOfOldCopy().isNotEmpty())
    }

    private fun preferences() = runBlocking { AppPreferencesStore(database).read() }

    private fun filesOfOldCopy() = filesRoot.walk().filter { it.isFile && it.name.startsWith(BEFORE) }.toList()

    private fun databaseBytes() =
        listOf("", "-wal", "-shm", "-journal")
            .map { File(databaseFile.path + it) }
            .filter { it.isFile }
            .joinToString("") { it.readBytes().toString(Charsets.ISO_8859_1) }

    private fun sql(statement: String) =
        AndroidSQLiteDriver().open(databaseFile.path).let { connection ->
            ActualDatabase(connection).also { it.execute(statement) }.close()
        }

    private suspend fun saveOldRows() =
        LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot(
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
                        bodyJson = """{"id":"txn-1","amount":-4250,"account":"checking","payee_name":"$PAYEE","notes":"$NOTE"}""",
                        generation = "generation-1",
                    ),
                ),
        )

    /** As a sync reset leaves it: the old copy as a dated backup. */
    private fun setOldCopyAside() {
        val source = File(files.scratchDirectory, "old.sqlite")
        val db = ActualDatabase(AndroidSQLiteDriver().open(source.path))
        db.execute("CREATE TABLE messages_clock (id INTEGER PRIMARY KEY, clock TEXT)")
        db.execute("INSERT INTO messages_clock VALUES (1, ?)", """{"timestamp":"$STAMP","merkle":{}}""")
        db.execute(
            "CREATE TABLE messages_crdt (id INTEGER PRIMARY KEY, timestamp TEXT NOT NULL UNIQUE, " +
                "dataset TEXT NOT NULL, row TEXT NOT NULL, column TEXT NOT NULL, value BLOB NOT NULL)",
        )
        db.execute(
            "CREATE TABLE tandem_direct_sync " +
                "(id INTEGER PRIMARY KEY, file_id TEXT NOT NULL, group_id TEXT NOT NULL, timestamp TEXT, confirmed INTEGER)",
        )
        db.execute("INSERT INTO tandem_direct_sync VALUES (1, 'file-1', ?, NULL, 0)", BEFORE)
        db.execute("CREATE TABLE payees (name TEXT)")
        db.execute("INSERT INTO payees VALUES (?)", PAYEE)
        db.close()
        files.installFile(BEFORE, source.path, null).close()
        files.retire(BEFORE, "reset-1000")
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) {
                if (onPage) content()
            }
        }
    }
}

private const val STAMP = "2026-11-12T00:00:00.000Z-0000-0123456789abcdef"
private const val WAIT_MILLIS = 10_000L

/** The device's real files for plain copies; sealed ones as [SealedFilesOnDisk], as tests have no SQLCipher. */
private class RealFiles(
    private val real: AndroidActualBudgetFiles,
    private val sealed: SealedFilesOnDisk = SealedFilesOnDisk(),
) : ActualBudgetFiles by real {
    var removeFails = false

    override val canSeal: Boolean get() = true

    override fun sealedKeyInfo(budgetId: String): String? = sealed.sealedKeyInfo(budgetId)

    override fun openSealed(
        budgetId: String,
        key: ByteArray,
    ): ActualDatabase? = sealed.openSealed(budgetId, key)

    override fun installSealed(
        budgetId: String,
        bytes: ByteArray,
        key: ByteArray,
        keyInfo: String,
    ): ActualDatabase = sealed.installSealed(budgetId, bytes, key, keyInfo)

    override fun installFile(
        budgetId: String,
        path: String,
        sealed: SealedKey?,
    ): ActualDatabase = if (sealed == null) real.installFile(budgetId, path, null) else this.sealed.installFile(budgetId, path, sealed)

    override fun remove(budgetId: String) {
        if (!removeFails) real.remove(budgetId)
    }
}
