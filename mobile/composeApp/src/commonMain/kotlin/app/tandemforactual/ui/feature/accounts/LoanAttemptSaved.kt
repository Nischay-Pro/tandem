@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.readSaved

internal fun loanAttemptForm(loanId: String) = "loan-attempt-$loanId"

/** Keeps a partly recorded loan payment for the system to restore, or forgets it once it is complete or nothing was written. */
internal fun AppState.keepLoanAttempt(
    loanId: String,
    attempt: LoanPaymentAttempt?,
) {
    if (attempt == null || attempt.complete || attempt.done.isEmpty()) {
        formSnapshots.drop(loanAttemptForm(loanId))
    } else {
        val payment = attempt.payment
        val steps = attempt.done.map { it.name }
        val amounts = listOf(payment.principalMinor, payment.interestMinor, payment.escrowMinor)
        val values = listOf(attempt.sourceId, attempt.categoryId) + amounts + listOf(steps)
        formSnapshots.put(loanAttemptForm(loanId), selectedBudgetId, values)
    }
}

private fun decodeLoanAttempt(saved: List<Any?>): LoanPaymentAttempt? =
    readSaved(saved) {
        val sourceId = string()
        val categoryId = nullableString()
        val payment = LoanPayment(long(), long(), long())
        val steps = list().map { name -> LoanPaymentStep.entries.firstOrNull { it.name == name } }
        val done = steps.filterNotNull().toSet()
        if (done.isEmpty() || done.size != steps.size) null else LoanPaymentAttempt(sourceId, payment, done, categoryId)
    }

/** Brings back a loan payment that was partly recorded when the system ended the app, so Pay never records it twice. */
@Composable
internal fun RestoreLoanAttempt(
    state: AppState,
    loanId: String,
    onSubmitted: () -> Unit = {},
) {
    val budgetId = state.selectedBudgetId
    val submitted =
        remember(budgetId, loanId) {
            val wasWriting = state.submissions.consume(loanAttemptForm(loanId))
            val saved = state.formSnapshots.take(loanAttemptForm(loanId), budgetId)
            if (!wasWriting && PendingLoanPayments.attempt(budgetId, loanId) == null) {
                saved?.let(::decodeLoanAttempt)?.let { attempt ->
                    PendingLoanPayments.restore(budgetId, loanId, attempt)
                    state.keepLoanAttempt(loanId, attempt)
                }
            }
            wasWriting
        }
    LaunchedEffect(submitted) { if (submitted) onSubmitted() }
}
