package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.cachedRecord
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.session.transactions.createTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.form_not_saved_yet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedDraftCheckTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val records =
        listOf(
            cachedRecord("account", "checking", "r1", """{"id":"checking","name":"Everyday Checking","offbudget":false}"""),
            cachedRecord("category", "groceries", "r2", """{"id":"groceries","name":"Groceries"}"""),
        )

    private fun withSession(block: suspend (TandemMobileSession, LocalBudgetRepository) -> Unit): Unit =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = seedOwnedBudget(database, records)
                val session = signedOutSession(database)
                session.loadLocalRecords("budget-1")
                block(session, repository)
            } finally {
                database.close()
            }
        }

    private fun restoredState(id: String): AppState =
        AppState().apply {
            selectedBudgetId = "budget-1"
            newTransactionSubmissionId = id
            newTransactionRestoredUnchecked = true
        }

    @Test
    fun aDraftWithoutAnIdClearsTheFlagSoTheNextFormIsNotCalledUnsaved() =
        withSession { session, _ ->
            val state = restoredState("")
            composeTestRule.setContent { SavedDraftCheck(state, session) {} }
            composeTestRule.waitUntil { !state.newTransactionRestoredUnchecked }

            assertFalse(state.newTransactionRestoredUnchecked)
        }

    @Test
    fun leavingTheFormBeforeTheCheckRanClearsTheFlag() =
        withSession { session, _ ->
            val state = restoredState("draft-1").apply { selectedBudgetEncrypted = true }
            val shown = mutableStateOf(true)
            composeTestRule.setContent { if (shown.value) SavedDraftCheck(state, session) {} }
            shown.value = false
            Snapshot.sendApplyNotifications()
            composeTestRule.waitForIdle()

            assertFalse(state.newTransactionRestoredUnchecked)
        }

    @Test
    fun aSavedEntryClosesTheForm() =
        withSession { session, _ ->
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
            val state = restoredState("draft-1")
            var closed = 0
            composeTestRule.setContent { SavedDraftCheck(state, session) { closed += 1 } }
            composeTestRule.waitUntil { closed == 1 }

            assertFalse(state.newTransactionRestoredUnchecked)
        }

    @Test
    fun anUnsavedDraftStaysOpenAndTheFlagIsCleared() =
        withSession { session, _ ->
            val state = restoredState("draft-1")
            var closed = 0
            composeTestRule.setContent { SavedDraftCheck(state, session) { closed += 1 } }
            composeTestRule.waitUntil { !state.newTransactionRestoredUnchecked }

            assertEquals(0, closed)
            val notices = session.transactions.undoNotices
            assertEquals(uiText(Res.string.form_not_saved_yet), notices.single().message)
        }
}
