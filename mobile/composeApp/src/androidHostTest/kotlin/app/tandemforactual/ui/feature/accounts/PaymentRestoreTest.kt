package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class PaymentRestoreTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val found = CardPaymentMatches(null, null)

    @Test
    fun payWaitsForALateMatchLookup() {
        val draft = CardPaymentDraft()
        draft.date = "2027-01-15"
        val reply = CompletableDeferred<CardPaymentMatches?>()
        composeTestRule.setContent { CardPaymentMatchLookup(true, draft, 25_000, "checking") { reply.await() } }
        composeTestRule.mainClock.advanceTimeBy(5_000)
        composeTestRule.waitForIdle()
        assertFalse(draft.lookedUp)
        assertNull(draft.matches)

        reply.complete(found)
        composeTestRule.waitUntil(5_000) { draft.lookedUp }

        assertNotNull(draft.matches)
    }

    @Test
    fun noLookupIsNeededWithoutAnAmount() {
        val draft = CardPaymentDraft()
        draft.date = "2027-01-15"
        composeTestRule.setContent { CardPaymentMatchLookup(true, draft, null, "checking") { found } }
        composeTestRule.waitForIdle()
        assertTrue(draft.lookedUp)
    }

    @Test
    fun noLookupIsNeededWithoutAFundingAccount() {
        val other = CardPaymentDraft()
        other.date = "2027-01-15"
        composeTestRule.setContent { CardPaymentMatchLookup(true, other, 25_000, "") { found } }
        composeTestRule.waitForIdle()
        assertTrue(other.lookedUp)
    }

    @Test
    fun aPartlyRecordedLoanPaymentComesBackForItsBudgetOnly() {
        val state = AppState().apply { selectedBudgetId = "household-budget" }
        val attempt = LoanPaymentAttempt("checking", LoanPayment(90_000, 10_000, 5_000), setOf(LoanPaymentStep.TRANSFER), "housing")
        state.keepLoanAttempt("mortgage", attempt)
        assertFalse(state.formSnapshots.isEmpty())

        val saved = state.formSnapshots.encode()
        val restored = AppState().apply { selectedBudgetId = "household-budget" }
        restored.formSnapshots.restore(saved, "household-budget")
        composeTestRule.setContent { RestoreLoanAttempt(restored, "mortgage") }
        composeTestRule.waitForIdle()
        assertEquals(attempt, PendingLoanPayments.attempt("household-budget", "mortgage"))
        assertFalse(restored.formSnapshots.isEmpty())

        val other = AppState().apply { selectedBudgetId = "holiday-budget" }
        other.formSnapshots.restore(saved, "holiday-budget")
        assertTrue(other.formSnapshots.isEmpty())
    }

    @Test
    fun aCompleteLoanPaymentIsForgotten() {
        val state = AppState().apply { selectedBudgetId = "household-budget" }
        val payment = LoanPayment(90_000, 10_000, 0)
        state.keepLoanAttempt("car-loan", LoanPaymentAttempt("checking", payment, setOf(LoanPaymentStep.TRANSFER)))
        assertFalse(state.formSnapshots.isEmpty())
        state.keepLoanAttempt("car-loan", LoanPaymentAttempt("checking", payment, payment.steps().toSet()))
        assertTrue(state.formSnapshots.isEmpty())
    }

    @Test
    fun aLoanPaymentSavedInTheMiddleOfAStepIsNotOfferedAgain() {
        val state = AppState().apply { selectedBudgetId = "household-budget" }
        val payment = LoanPayment(90_000, 10_000, 5_000)
        state.keepLoanAttempt("boat-loan", LoanPaymentAttempt("checking", payment, setOf(LoanPaymentStep.TRANSFER)))
        state.submissions.mark(loanAttemptForm("boat-loan"))

        val restored = AppState().apply { selectedBudgetId = "household-budget" }
        restored.formSnapshots.restore(state.formSnapshots.encode(), "household-budget")
        restored.submissions.restore(state.submissions.encode("household-budget"), "household-budget")
        var told = 0
        composeTestRule.setContent { RestoreLoanAttempt(restored, "boat-loan") { told++ } }
        composeTestRule.waitForIdle()

        assertNull(PendingLoanPayments.attempt("household-budget", "boat-loan"))
        assertTrue(restored.formSnapshots.isEmpty())
        assertEquals(1, told)
    }
}
