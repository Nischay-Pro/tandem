package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.inbox.InboxKeyring
import app.tandemforactual.data.inbox.InboxPublicKeys
import app.tandemforactual.data.inbox.SealedInbox
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.automation.AutomationTransactionInput
import app.tandemforactual.ui.core.automation.sealAutomatedTransaction
import app.tandemforactual.ui.core.format.load
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"
private const val PASSWORD = "secret"
private const val LIMIT = 60_000L

@RunWith(RobolectricTestRunner::class)
class SealedWaitingSessionTest {
    @get:Rule
    val databases = TestDatabases()

    private val main = databases.open()
    private val oldVault = databases.open()
    private val newVault = databases.open()
    private val lines = mutableListOf<String>()
    private var deleted = false

    private val inbox =
        object : InboxFile {
            override suspend fun append(line: String) {
                lines += line
            }

            override suspend fun lines(): List<String> = lines.toList()

            override suspend fun remove(handled: Set<String>) {
                lines.removeAll(handled)
            }
        }

    private val vault =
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

                override suspend fun commit() = Unit

                override suspend fun discard() = Unit
            }

            override fun inboxFile(budgetId: String): InboxFile? = inbox.takeIf { budgetId == BUDGET_ID }

            override fun delete(budgetId: String) {
                deleted = true
                lines.clear()
            }

            override fun deleteCurrent(budgetId: String) = delete(budgetId)

            override fun deleteAll() = Unit
        }

    /** A session with the budget open and one saved transaction naming an account it doesn't have. */
    private suspend fun sessionWithAHeldEntry(): TandemMobileSession {
        seedCachedBudget(LocalBudgetRepository(oldVault) { 1_000L }, AppPreferencesStore(oldVault), withPendingWrite = false)
        val session = databases.track(TandemMobileSession(TandemApiClient(), main, { 2_000L }, budgetVault = vault))
        session.bindEncryptedBudgetDatabase(BUDGET_ID, oldVault)
        session.sealedInboxSource = BUDGET_ID to vault
        InboxPublicKeys.publish(main, BUDGET_ID, InboxKeyring(oldVault, BUDGET_ID).ensure(PASSWORD))
        val input = AutomationTransactionInput("-12.40", "Corner Café", account = "Holiday card")
        sealAutomatedTransaction(main, inbox, BUDGET_ID, input, "Tasker", "2026-11-12", 1_000L)
        assertEquals(0, session.applySealedInbox(BUDGET_ID, PASSWORD))
        return session
    }

    @Test(timeout = LIMIT)
    fun aHeldEntryIsListedAndCountedUntilItIsDiscarded(): Unit =
        runBlocking {
            val session = sessionWithAHeldEntry()
            val held = session.heldEntriesFor(BUDGET_ID).single()
            assertEquals("Holiday card" to "2026-11-12", held.account to held.date)
            assertFalse("Holiday card" in held.reason.load(maskNames = true))
            assertTrue("Holiday card" in held.reason.load(maskNames = false))
            assertEquals(1, session.reviewEditCount(BUDGET_ID))
            assertEquals(1, session.unsentChangeCount(BUDGET_ID))
            assertNotNull(session.removeBudgetBlocker(BUDGET_ID))
            assertEquals(setOf(BUDGET_ID), session.budgetsWithUnsentChanges(setOf(BUDGET_ID, "budget-2")))
            assertTrue(BUDGET_ID in session.budgetsWithUnsentWork(emptySet()))
            assertEquals(BudgetNeed.UNSENT, session.needOf(BUDGET_ID))

            session.discardHeldEntry(BUDGET_ID, held)

            assertTrue(session.heldEntriesFor(BUDGET_ID).isEmpty())
            assertEquals(0, session.unsentChangeCount(BUDGET_ID))
            assertNull(session.removeBudgetBlocker(BUDGET_ID))
        }

    @Test(timeout = LIMIT)
    fun nothingOfAHeldEntryShowsOnceTheBudgetIsLockedButItStillCounts(): Unit =
        runBlocking {
            val session = sessionWithAHeldEntry()
            session.bindEncryptedBudgetDatabase(BUDGET_ID, null)

            assertTrue(session.heldEntriesFor(BUDGET_ID).isEmpty())
            assertEquals(1, session.sealedWaitingCount(BUDGET_ID))
        }

    @Test(timeout = LIMIT)
    fun aLockedBudgetWithWaitingEntriesCanStillBeRemovedOrErasedAfterAWarning(): Unit =
        runBlocking {
            val session = sessionWithAHeldEntry()
            session.bindEncryptedBudgetDatabase(BUDGET_ID, null)

            assertEquals(1, session.lockedSealedCount(setOf(BUDGET_ID)))
            assertNull(session.signOutBlocker())
            assertNull(session.removeBudgetFromDevice(BUDGET_ID, vault))
            assertTrue(deleted)
        }

    @Test(timeout = LIMIT)
    fun downloadingAgainKeepsWaitingEntriesAndTheKeyTheyNeed(): Unit =
        runBlocking {
            val session = sessionWithAHeldEntry()

            assertEquals(1, session.downloadBudgetAgain(BUDGET_ID, vault, password = PASSWORD))

            assertEquals(false, deleted)
            assertEquals(1, lines.size)
            val opened = mutableListOf<String>()
            SealedInbox(inbox, BUDGET_ID).drain(InboxKeyring(newVault, BUDGET_ID)) { entry, _ ->
                opened += entry.payload.decodeToString()
                false
            }
            assertTrue("Corner Café" in opened.single())
        }
}
