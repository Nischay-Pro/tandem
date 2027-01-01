package app.tandemforactual.ui

import androidx.room3.useWriterConnection
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.RestoredBudget
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PlanningRecordEntity
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.PendingEncryptedBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.export.RestoreRun
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_restored_as_new
import app.tandemforactual.ui.generated.resources.backup_restored_extras_locked
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val RESTORED = "restored"

/** The plans of an encrypted budget are only ever in its vault, never in the main database. */
@RunWith(RobolectricTestRunner::class)
class RestoredEncryptedBudgetTest {
    @get:Rule
    val databases = TestDatabases()

    private val database: TandemDatabase = databases.open()
    private val vault = Vault()
    private val reports = mutableListOf<Pair<UiText, InlineMessageKind>>()
    private val goals = listOf("Holiday", "New car").map { Triple(it, "planning.savings_goal", buildJsonObject { put("name", it) }) }
    private val backup = OpenedBackup.Contents(null, null, goals, "b1", "Home", null, null)

    @Test
    fun aNewEncryptedBudgetGetsItsExtrasInItsOwnVault() {
        val session = session(vault)

        restoreAsNewEncryptedBudget(session, "secret")

        assertEquals(2, vault.kept?.size)
        assertEquals(emptyList(), inMain(RESTORED))
        assertEquals(listOf(uiText(Res.string.backup_restored_as_new, "Home") to InlineMessageKind.SUCCESS), notices(session))
        assertEquals(listOf(RESTORED), vault.forgotten)
    }

    @Test
    fun aNewBudgetOpenedMeanwhileKeepsItsKey() {
        val session = session(vault)
        vault.onCommit = { session.bindEncryptedBudgetDatabase(RESTORED, databases.open()) }

        restoreAsNewEncryptedBudget(session, "secret")

        assertEquals(emptyList(), vault.forgotten)
    }

    @Test
    fun aVaultThatCantBeMadeLeavesTheExtrasForLater() {
        vault.onCreate = { error("The device is full") }

        val session = session(vault)
        restoreAsNewEncryptedBudget(session, "secret")

        assertExtrasWait(session)
        assertEquals(0, vault.discarded)
    }

    @Test
    fun aVaultThatCantBeWrittenIsDiscarded() {
        vault.onCreate =
            { database ->
                database.useWriterConnection { connection ->
                    connection.usePrepared("DROP TABLE planning_records") { it.step() }
                }
            }

        val session = session(vault)
        restoreAsNewEncryptedBudget(session, "secret")

        assertExtrasWait(session)
        assertEquals(1, vault.discarded)
        assertNull(vault.kept)
    }

    private fun notices(session: TandemMobileSession) = session.transactions.undoNotices.map { it.message to it.kind }

    private fun assertExtrasWait(session: TandemMobileSession) {
        assertEquals(emptyList(), inMain(RESTORED))
        assertEquals(listOf(uiText(Res.string.backup_restored_extras_locked, "Home") to InlineMessageKind.WARNING), notices(session))
    }

    @Test
    fun withoutAVaultTheExtrasWaitUntilTheBudgetIsUnlocked() {
        val session = session(vault = null)

        restoreAsNewEncryptedBudget(session, "secret")

        assertEquals(emptyList(), inMain(RESTORED))
        assertEquals(listOf(uiText(Res.string.backup_restored_extras_locked, "Home") to InlineMessageKind.WARNING), notices(session))
        val unlocked = databases.open()
        runBlocking {
            session.bindEncryptedBudgetDatabase(RESTORED, unlocked)
            coroutineScope { run(session, this).extrasOnly(RESTORED, backup, 0) }
            assertEquals(2, unlocked.planningRecordDao().all(RESTORED).size)
            assertEquals(2, session.planning.backupRecords(RESTORED)?.size)
        }
        assertEquals(emptyList(), inMain(RESTORED))
    }

    @Test
    fun anEncryptedBudgetNotOpenedSinceTheStartNeitherReadsNorWritesMain() {
        val stored = session(Vault(stored = "stored"))
        val listed = session(Vault()).apply { budgets = listOf(BudgetCatalogItem("listed", "Home", true)) }

        runBlocking {
            for ((session, budgetId) in listOf(stored to "stored", listed to "listed")) {
                assertEquals(0, session.planning.restore(budgetId, goals))
                assertNull(session.planning.backupRecords(budgetId))
                assertEquals(emptyList(), inMain(budgetId))
            }
            val plain = session(Vault()).apply { budgets = listOf(BudgetCatalogItem("plain", "Home", false)) }
            assertEquals(2, plain.planning.restore("plain", goals))
            assertEquals(2, inMain("plain").size)
        }
        assertTrue(stored.planning.hasDatabase)
    }

    private fun session(vault: Vault?) = databases.track(TandemMobileSession(TandemApiClient(), database, { 100L }, budgetVault = vault))

    private fun run(
        session: TandemMobileSession,
        scope: CoroutineScope,
    ) = RestoreRun(AppState(), session, session.pickedBackup, scope) { reports += it }

    private fun restoreAsNewEncryptedBudget(
        session: TandemMobileSession,
        password: String,
    ) = runBlocking {
        coroutineScope { run(session, this).intoNewBudget(RestoredBudget(RESTORED, "Home", true), backup, password, 0) }
    }

    private fun inMain(budgetId: String): List<PlanningRecordEntity> = runBlocking { database.planningRecordDao().all(budgetId) }

    /** A vault that records what it was kept with, as its database is closed once it has been. */
    private inner class Vault(
        private val stored: String? = null,
    ) : EncryptedBudgetVault {
        var kept: List<PlanningRecordEntity>? = null
        var onCommit: suspend () -> Unit = {}
        var onCreate: suspend (TandemDatabase) -> Unit = {}
        var discarded = 0
        val forgotten = mutableListOf<String>()

        override fun forgetKey(budgetId: String) {
            forgotten += budgetId
        }

        override fun hasStore(budgetId: String) = budgetId == stored

        override suspend fun open(
            budgetId: String,
            password: String,
        ): TandemDatabase? = null

        override suspend fun create(
            budgetId: String,
            password: String,
        ): PendingEncryptedBudget {
            val fresh = databases.open()
            onCreate(fresh)
            return object : PendingEncryptedBudget {
                override val database = fresh

                override suspend fun commit() {
                    kept = fresh.planningRecordDao().all(budgetId)
                    onCommit()
                }

                override suspend fun discard() {
                    discarded += 1
                }
            }
        }

        override fun delete(budgetId: String) = Unit

        override fun deleteAll() = Unit
    }
}
