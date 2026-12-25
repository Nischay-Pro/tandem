package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.savedDraftEntry
import app.tandemforactual.ui.core.session.transactions.updateTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_already_saved
import app.tandemforactual.ui.generated.resources.transaction_already_saved_waiting
import app.tandemforactual.ui.generated.resources.transaction_saved_earlier_differs
import kotlinx.serialization.json.JsonObject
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
        val body = entry?.body
        val stored = body?.longValue(AMOUNT_FIELD)
        val saved =
            when {
                body != null && matches(body, state.parseAmountMinorUnits(signedAmountText), payeeId) -> {
                    true
                }

                body != null && stored != null && state.transactionSplit == null -> {
                    edit(state.newTransactionSubmissionId, stored, payeeId, confirmedFutureDate)
                }

                else -> {
                    tell(Res.string.transaction_saved_earlier_differs)
                    return false
                }
            }
        if (!saved) return false
        val waiting = entry?.committed != true
        tell(if (waiting) Res.string.transaction_already_saved_waiting else Res.string.transaction_already_saved)
        return true
    }

    private fun matches(
        body: JsonObject,
        amount: Long?,
        payeeId: String?,
    ): Boolean =
        body.longValue(AMOUNT_FIELD) == amount &&
            body.stringValue(ACCOUNT_FIELD) == state.newTransactionAccountId &&
            body.stringValue(DATE_FIELD) == state.transactionDate &&
            body.stringValue(PAYEE_FIELD) == payeeId &&
            body.stringValue(CATEGORY_FIELD) == state.newTransactionCategoryId.takeIf(String::isNotBlank) &&
            body.stringValue(NOTES_FIELD).orEmpty() == state.transactionNotes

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
