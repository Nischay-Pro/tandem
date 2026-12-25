package app.tandemforactual.ui.core.state

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SavedTransactionDraftTest {
    private val everything = SaverScope { true }

    private fun restored(state: AppState): AppState {
        val saved = (with(appStateSaver) { everything.save(state) } as List<*>).chunked(2).associate { (k, v) -> k as String to v }
        return appStateSaver.restore(saved.flatMap { listOf(it.key, it.value) })!!
    }

    private fun draft(): AppState =
        AppState().apply {
            selectedBudgetId = "household-budget"
            transactionAmount = "42.50"
            transactionPayee = "Fresh Market"
            newTransactionSubmissionId = "draft-1"
        }

    @Test
    fun theDraftComesBackFilledWithTheIdItsSaveWillUse() {
        val state = restored(draft())

        assertEquals("42.50", state.transactionAmount)
        assertEquals("draft-1", state.newTransactionSubmissionId)
        assertTrue(state.newTransactionRestoredUnchecked)
    }

    @Test
    fun aDraftNeverSavedHasNoIdToLookUp() {
        val state = restored(draft().apply { newTransactionSubmissionId = "" })

        assertFalse(state.newTransactionRestoredUnchecked)
    }

    @Test
    fun aNewFormGetsANewIdOnceTheOldOneIsDone() {
        val state = draft()

        restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)
        assertEquals("", state.newTransactionSubmissionId)

        state.newTransactionSubmissionId = "draft-2"
        state.clearTransactionSession()
        assertEquals("", state.newTransactionSubmissionId)
    }

    @Test
    fun editingAnEntryKeepsTheNewFormsId() {
        val state = draft()

        restoreTransactionFormBaseline(state, AppRoute.EDIT_TRANSACTION)

        assertEquals("draft-1", state.newTransactionSubmissionId)
    }
}
