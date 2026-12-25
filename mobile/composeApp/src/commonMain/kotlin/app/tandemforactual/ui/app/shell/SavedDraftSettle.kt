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
    /** What to tell once the form has closed; the form's own banner is gone by then, so it goes in a notice. */
    var closingMessage: StringResource? = null
        private set

    suspend fun settle(
        signedAmountText: String,
        payeeId: String?,
        confirmedFutureDate: String?,
    ): Boolean {
        session.transactionWriteMessage = null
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
                refuse(Res.string.transaction_saved_earlier_differs)
            }

            session.transactions.draftMatches(body, form) -> {
                closingMessage = if (committed) Res.string.transaction_already_saved else Res.string.transaction_already_saved_waiting
                true
            }

            form.split != null || body.storedSplit() != null -> {
                refuse(Res.string.transaction_saved_earlier_differs)
            }

            else -> {
                val edited = edit(state.newTransactionSubmissionId, stored, payeeId, confirmedFutureDate)
                val nothingToChange = !edited && session.transactionWriteMessage == uiText(Res.string.session_transaction_no_changes)
                if (nothingToChange) session.transactionWriteMessage = null
                closingMessage =
                    when {
                        edited -> Res.string.transaction_already_saved_changed
                        nothingToChange -> Res.string.transaction_already_saved
                        else -> null
                    }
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
            learnCategories = true,
        )

    private fun refuse(message: StringResource): Boolean {
        session.transactionWriteMessage = uiText(message)
        return false
    }
}
