package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SubmittedFormsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private var state = AppState().apply { selectedBudgetId = "household-budget" }
    private var opening: SheetOpening? = null

    private fun savedWhileWriting(write: suspend () -> Boolean): List<String> {
        val gate = CompletableDeferred<Unit>()
        var saved = emptyList<String>()
        runBlocking {
            val result =
                async {
                    state.submitting("card-payment") {
                        gate.await()
                        write()
                    }
                }
            yield()
            saved = state.submissions.encode(state.selectedBudgetId)
            gate.complete(Unit)
            result.await()
        }
        return saved
    }

    private fun show(restoration: StateRestorationTester) {
        restoration.setContent {
            val current = rememberSheetOpening("household-budget")
            opening = current
            ClosedWhenSubmitted(state, session, "card-payment", current::close)
        }
    }

    private fun restoreWith(
        restoration: StateRestorationTester,
        saved: List<String>,
    ) {
        state = AppState().apply { selectedBudgetId = "household-budget" }
        state.submissions.restore(saved, "household-budget")
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
    }

    @Test
    fun askingAboutAFormWhoseWriteIsRunningKeepsItsMark() {
        state.submissions.mark("loan-payment")

        assertFalse(state.submissions.consume("loan-payment"))

        assertEquals(listOf("household-budget", "loan-payment"), state.submissions.encode("household-budget"))
    }

    @Test
    fun aRestoredMarkIsSavedAgainWhenTheAppEndsBeforeAScreenAsked() {
        val saved = listOf("household-budget", "loan-payment")
        state.submissions.restore(saved, "household-budget")

        assertEquals(saved, state.submissions.encode("household-budget"))
        assertTrue(state.submissions.consume("loan-payment"))
        assertEquals(emptyList(), state.submissions.encode("household-budget"))
    }

    @Test
    fun aSubmittedFormStaysClosedAfterTheSystemEndsTheApp() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.runOnIdle { opening?.open("mortgage") }
        val saved = savedWhileWriting { true }
        assertEquals(listOf("household-budget", "card-payment"), saved)

        restoreWith(restoration, saved)

        composeTestRule.runOnIdle { assertFalse(opening?.editing == true) }
        assertFalse(state.submissions.consume("card-payment"))
    }

    @Test
    fun aFailedWriteLeavesTheFormOpenWithItsValues() {
        val restoration = StateRestorationTester(composeTestRule)
        show(restoration)
        composeTestRule.runOnIdle { opening?.open("mortgage") }
        savedWhileWriting { false }
        val savedAfter = state.submissions.encode(state.selectedBudgetId)
        assertTrue(savedAfter.isEmpty())

        restoreWith(restoration, savedAfter)

        composeTestRule.runOnIdle {
            assertTrue(opening?.editing == true)
            assertEquals("mortgage", opening?.selectedId)
        }
    }

    @Test
    fun aSubmissionOfAnotherBudgetIsIgnored() {
        val other = AppState().apply { selectedBudgetId = "holiday-budget" }
        other.submissions.restore(listOf("household-budget", "card-payment"), "holiday-budget")
        assertFalse(other.submissions.consume("card-payment"))
    }
}
