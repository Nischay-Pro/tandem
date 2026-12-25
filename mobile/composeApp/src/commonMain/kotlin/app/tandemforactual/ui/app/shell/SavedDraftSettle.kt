package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.DraftForm
import app.tandemforactual.ui.core.session.transactions.draftMatches
import app.tandemforactual.ui.core.session.transactions.savedDraftEntry
import app.tandemforactual.ui.core.session.transactions.storedSplit
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.newParts
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_transaction_no_changes
import app.tandemforactual.ui.generated.resources.transaction_already_saved
import app.tandemforactual.ui.generated.resources.transaction_already_saved_changed
import app.tandemforactual.ui.generated.resources.transaction_already_saved_waiting
import app.tandemforactual.ui.generated.resources.transaction_saved_earlier_differs
import org.jetbrains.compose.resources.StringResource

/**
 * Settles a Save for a draft whose entry is already in the budget: what was typed since goes in as an edit of that entry,
 * so the person ends with one entry holding what they typed. True when the form can close.
 */
internal class SavedDraftSettle(
    private val state: AppState,
    private val session: TandemMobileSession,
) {
    suspend fun settle(
        signedAmountText: String,
        payeeId: String?,
        confirmedFutureDate: String?,
    ): Boolean {
        val entry = session.transactions.savedDraftEntry(state.selectedBudgetId, state.newTransactionSubmissionId)
        val committed = entry?.committed == true
        val body = entry?.body
        val stored = body?.longValue(AMOUNT_FIELD)
        val split = state.transactionSplit?.takeIf { state.transactionType != TRANSFER }
        val form =
            DraftForm(
                amount = state.parseAmountMinorUnits(signedAmountText),
                accountId = state.newTransactionAccountId,
                date = state.transactionDate,
                payeeId = payeeId,
                categoryId = state.newTransactionCategoryId.takeIf(String::isNotBlank),
                notes = state.transactionNotes,
                split = split?.newParts(state::parseAmountMinorUnits, income = state.transactionType == INCOME),
            )
        return when {
            body == null || stored == null -> {
                tell(Res.string.transaction_saved_earlier_differs)
                false
            }

            session.transactions.draftMatches(body, form) -> {
                tell(if (committed) Res.string.transaction_already_saved else Res.string.transaction_already_saved_waiting)
                true
            }

            form.split != null || body.storedSplit() != null -> {
                tell(Res.string.transaction_saved_earlier_differs)
                false
            }

            else -> {
                val edited = edit(state.newTransactionSubmissionId, stored, payeeId, confirmedFutureDate)
                val nothingToChange = !edited && session.budgetActionMessage == uiText(Res.string.session_transaction_no_changes)
                if (edited) tell(Res.string.transaction_already_saved_changed)
                if (nothingToChange) tell(Res.string.transaction_already_saved)
                edited || nothingToChange
            }
        }
    }

    private suspend fun edit(
        id: String,
        storedAmount: Long,
        payeeId: String?,
        confirmedFutureDate: String?,
    ): Boolean =
        session.transactions.updateTransaction(
            budgetId = state.selectedBudgetId,
            transactionId = id,
            amountText = state.transactionAmount,
            notes = state.transactionNotes,
            originalAmountMinor = storedAmount,
            transactionType = state.transactionType,
            displaySettings = state.budgetDisplaySettings,
            accountId = state.newTransactionAccountId,
            payeeId = payeeId,
            categoryId = state.newTransactionCategoryId.takeIf(String::isNotBlank),
            date = state.transactionDate,
            updateDetails = true,
            confirmedFutureDate = confirmedFutureDate,
        )

    private fun tell(message: StringResource) {
        session.feedback.setBudgetActionMessage(uiText(message), InlineMessageKind.INFO)
    }
}
