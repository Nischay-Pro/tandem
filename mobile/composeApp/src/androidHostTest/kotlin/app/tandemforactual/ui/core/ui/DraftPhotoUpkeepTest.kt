package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.bindEncryptedBudgetDatabase
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DraftPhotoUpkeepTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val photo = ByteArray(2_000) { it.toByte() }
    private val now = 3 * MILLIS_PER_DAY
    private lateinit var main: TandemDatabase
    private lateinit var vault: TandemDatabase
    private lateinit var session: TandemMobileSession
    private val state = AppState()

    @Before
    fun open() {
        main = newPlanningTestDatabase()
        vault = newPlanningTestDatabase()
        session = TandemMobileSession(TandemApiClient(), main, { now })
        session.encryptedStorageRequired = setOf("encrypted")
    }

    @After
    fun close() {
        runBlocking { session.stopWork() }
        main.close()
        vault.close()
    }

    private fun bind() = runBlocking { session.bindEncryptedBudgetDatabase("encrypted", vault) }

    private fun draftIn(
        database: TandemDatabase,
        id: String,
    ) = runBlocking { database.draftPhotoDao().find("encrypted", id)?.jpeg }

    private fun waitForDraft(
        database: TandemDatabase,
        id: String,
    ) = composeTestRule.waitUntil(5_000) { draftIn(database, id) != null }

    @Test
    fun aPhotoScannedWhileTheEncryptedBudgetIsLockedStaysOutOfTheMainDatabaseAndIsKeptOnceItIsOpen() {
        state.selectedBudgetId = "encrypted"
        state.newTransactionSubmissionId = "draft-1"
        state.transactionReceiptPhoto = photo
        composeTestRule.setContent { DraftPhotoUpkeep(state, session) }
        composeTestRule.waitForIdle()

        assertNull(draftIn(main, "draft-1"))

        bind()
        waitForDraft(vault, "draft-1")

        assertContentEquals(photo, draftIn(vault, "draft-1"))
        assertNull(draftIn(main, "draft-1"))
    }

    @Test
    fun theSweepRunsWhenAnEncryptedBudgetsDatabaseOpensAndKeepsOnlyTheLiveDraft() {
        state.selectedBudgetId = "encrypted"
        state.newTransactionSubmissionId = "live"
        runBlocking {
            vault.draftPhotoDao().put(DraftPhotoEntity("encrypted", "old", now, photo))
            vault.draftPhotoDao().put(DraftPhotoEntity("encrypted", "live", now, photo))
        }
        composeTestRule.setContent { DraftPhotoUpkeep(state, session) }
        composeTestRule.waitForIdle()
        assertContentEquals(photo, draftIn(vault, "old"))

        bind()
        composeTestRule.waitUntil(5_000) { draftIn(vault, "old") == null }

        assertContentEquals(photo, draftIn(vault, "live"))
    }

    @Test
    fun aDraftWhoseEntryWasWrittenIsNotKeptAgain() {
        val records =
            listOf(
                cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Everyday Checking","offbudget":false}"""),
                cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}"""),
            )
        runBlocking {
            seedOwnedBudget(main, records)
            session.loadLocalRecords("budget-1")
            assertTrue(
                session.transactions.createTransaction(
                    budgetId = "budget-1",
                    accountId = "checking",
                    payeeId = null,
                    categoryId = "groceries",
                    amountText = "-42.50",
                    dateText = "2026-11-12",
                    notes = "",
                    encryptionPassword = null,
                    transactionId = "draft-1",
                    operationId = "draft-1",
                ),
            )
        }
        state.selectedBudgetId = "budget-1"
        state.newTransactionSubmissionId = "draft-1"
        state.transactionReceiptPhoto = photo
        composeTestRule.setContent { DraftPhotoUpkeep(state, session) }
        composeTestRule.waitForIdle()

        assertNull(runBlocking { main.draftPhotoDao().find("budget-1", "draft-1") })
    }

    @Test
    fun aNewDraftIdAfterARefusedTryCarriesThePhotoAndDropsTheOldOne() {
        bind()
        state.selectedBudgetId = "encrypted"
        state.newTransactionSubmissionId = "draft-1"
        state.transactionReceiptPhoto = photo
        composeTestRule.setContent { DraftPhotoUpkeep(state, session) }
        waitForDraft(vault, "draft-1")

        composeTestRule.runOnIdle { state.newTransactionSubmissionId = "draft-2" }
        waitForDraft(vault, "draft-2")

        composeTestRule.waitUntil(5_000) { draftIn(vault, "draft-1") == null }
    }

    @Test
    fun theSweepOnOpenUsesTheIdThatIsCurrentThenAndNeverTakesItsPhoto() {
        state.selectedBudgetId = "encrypted"
        state.newTransactionSubmissionId = "draft-1"
        state.transactionReceiptPhoto = photo
        runBlocking { vault.draftPhotoDao().put(DraftPhotoEntity("encrypted", "stale", now, photo)) }
        composeTestRule.setContent { DraftPhotoUpkeep(state, session) }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { state.newTransactionSubmissionId = "draft-2" }
        composeTestRule.waitForIdle()
        bind()

        waitForDraft(vault, "draft-2")
        composeTestRule.waitUntil(5_000) { draftIn(vault, "stale") == null }
        composeTestRule.waitForIdle()
        assertContentEquals(photo, draftIn(vault, "draft-2"))
        assertNull(draftIn(vault, "draft-1"))
    }
}
