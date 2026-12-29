@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.isChecking
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_delete
import app.tandemforactual.ui.generated.resources.rules_delete_payee_message
import app.tandemforactual.ui.generated.resources.rules_delete_payee_title
import app.tandemforactual.ui.generated.resources.rules_deleting
import app.tandemforactual.ui.generated.resources.rules_keep_payee
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Confirmation dialog for deleting the selected payee. */
@Composable
internal fun DeletePayeeDialog(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.PAYEE, selectedPayee.first)
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.rules_delete_payee_title, maskedName(selectedPayee.second)),
        message =
            mobileSession.budgetActionMessage?.resolve()
                ?: stringResource(Res.string.rules_delete_payee_message),
        messageKind = mobileSession.feedback.budgetActionMessageKind.takeIf { mobileSession.budgetActionMessage != null },
        messageActionLabel = mobileSession.feedback.budgetActionMessageActionLabel?.resolve(),
        onMessageAction =
            if (mobileSession.feedback.budgetActionMessageActionLabel ==
                null
            ) {
                null
            } else {
                mobileSession.feedback::retryBudgetAction
            },
        confirmLabel = stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.rules_deleting else Res.string.rules_delete),
        dismissLabel = stringResource(Res.string.rules_keep_payee),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction && !usage.isChecking,
        content = { UsageSummary(usage, UsageSubject.PAYEE) },
        onDismissRequest = {
            if (!mobileSession.isPerformingBudgetAction) payee.mode = "menu"
        },
        onConfirm = {
            scope.launch {
                val deleted =
                    mobileSession.budgetEdits.manageBudgetPayee(
                        state.selectedBudgetId,
                        selectedPayee.first,
                        DELETE_ACTION,
                        null,
                        null,
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    )
                if (deleted) payee.sheetVisible = false else payee.mode = "menu"
            }
        },
    )
}
