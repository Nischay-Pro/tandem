@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.UsageSummary
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.rules_choose_another
import app.tandemforactual.ui.generated.resources.rules_merge
import app.tandemforactual.ui.generated.resources.rules_merge_payees_message
import app.tandemforactual.ui.generated.resources.rules_merge_payees_title
import app.tandemforactual.ui.generated.resources.rules_merge_selected_payee
import app.tandemforactual.ui.generated.resources.rules_merging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Confirmation dialog for merging the selected payee into the chosen target. */
@Composable
internal fun MergePayeesDialog(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    mergeTarget: Pair<String, String>?,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.rules_merge_payees_title),
        message =
            mobileSession.budgetActionMessage?.resolve()
                ?: stringResource(
                    Res.string.rules_merge_payees_message,
                    maskedName(selectedPayee.second),
                    mergeTarget?.second?.let { maskedName(it) } ?: stringResource(Res.string.rules_merge_selected_payee),
                ),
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
        confirmLabel = stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.rules_merging else Res.string.rules_merge),
        dismissLabel =
            stringResource(
                if (payee.mergeReturnMode ==
                    MERGE_ACTION
                ) {
                    Res.string.rules_choose_another
                } else {
                    Res.string.accounts_cancel
                },
            ),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction && mergeTarget != null,
        content = {
            if (LocalMaskNames.current) {
                val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.PAYEE, selectedPayee.first)
                UsageSummary(usage, UsageSubject.PAYEE)
            }
        },
        onDismissRequest = {
            if (!mobileSession.isPerformingBudgetAction) payee.mode = payee.mergeReturnMode
        },
        onConfirm = {
            scope.launch {
                val merged =
                    mobileSession.budgetEdits.manageBudgetPayee(
                        state.selectedBudgetId,
                        selectedPayee.first,
                        MERGE_ACTION,
                        null,
                        mergeTarget?.first,
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    )
                if (merged) payee.sheetVisible = false else payee.mode = payee.mergeReturnMode
            }
        },
    )
}
