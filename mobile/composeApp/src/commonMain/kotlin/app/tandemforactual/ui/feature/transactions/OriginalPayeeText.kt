@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.IMPORTED_PAYEE_FIELD
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetPayee
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_change_save_failed
import app.tandemforactual.ui.generated.resources.transactions_payee_added_not_set
import app.tandemforactual.ui.generated.resources.transactions_payee_came_in_as
import app.tandemforactual.ui.generated.resources.transactions_payee_text
import app.tandemforactual.ui.generated.resources.transactions_use_as_payee
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The text a payee was cleaned from, when it differs from the payee, with a way to use that text as the payee instead. */
internal fun originalPayeeText(
    importedPayee: String?,
    payeeName: String,
): String? = importedPayee?.trim()?.takeIf { it.isNotEmpty() && !it.equals(payeeName.trim(), ignoreCase = true) }

internal fun AppState.adoptSavedPayee(
    payeeId: String,
    payeeName: String,
) {
    transactionPayee = payeeName
    newTransactionPayeeId = payeeId
    selectedTransactionPayeeName = payeeName
    selectedTransactionPayeeId = payeeId
}

@Composable
internal fun OriginalPayeeText(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val transactionId = state.selectedTransactionRecordId
    val record = mobileSession.transactionRecords.firstOrNull { it.recordId == transactionId } ?: return
    val original = originalPayeeText(record.recordBody()?.stringValue(IMPORTED_PAYEE_FIELD), state.selectedTransactionPayeeName) ?: return
    SectionCard(
        stringResource(Res.string.transactions_payee_text),
        detail = stringResource(Res.string.transactions_payee_came_in_as, maskedName(original)),
    ) {
        SectionCardBody {
            UsePayeeTextButton(original, transactionId, state, mobileSession)
        }
    }
}

@Composable
private fun UsePayeeTextButton(
    original: String,
    transactionId: String,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    TandemActionButton(
        stringResource(Res.string.transactions_use_as_payee),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = Lucide.Undo2,
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
    ) {
        val budgetId = state.selectedBudgetId
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        val known = mobileSession.payeeRecords.firstOrNull { it.recordName()?.trim().equals(original, ignoreCase = true) }?.recordId
        scope.launch {
            var added = false
            val failure = {
                uiText(if (added) Res.string.transactions_payee_added_not_set else Res.string.session_change_save_failed)
            }
            var payeeId: String? = known
            val saved =
                mobileSession.finishing(budgetId, notice = failure) { budget ->
                    if (known == null) payeeId = mobileSession.budgetEdits.createBudgetPayee(budget, original, password)
                    added = known == null && payeeId != null
                    payeeId?.let {
                        mobileSession.transactions.applyBulkEdit(budget, listOf(transactionId), BulkTransactionEdit.SetPayee(it))
                    } == true
                }
            if (saved) payeeId?.let { state.adoptSavedPayee(it, original) }
        }
    }
}
