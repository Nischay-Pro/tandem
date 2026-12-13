@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_choose_budget_detail
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun UncertainWriteScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onCheckStatus: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDiscard: (String) -> Unit,
    liveTransactions: List<TransactionItem>,
) {
    if (state.selectedBudgetId.isNotBlank()) {
        val operation = uncertainOperation(state, mobileSession)
        val transaction = operation?.let { write -> liveTransactions.firstOrNull { it.recordId == write.recordId } }
        val isChecked = operation != null && mobileSession.conflicts.checkedWriteOperationId == operation.operationId
        val isNotFound =
            operation != null && isChecked && operation.status == UNCERTAIN_STATUS &&
                isUncertainWriteOperationNotFound(operation.lastErrorCode)
        val checkError =
            operation?.let { checked ->
                mobileSession.conflicts.uncertainWriteCheckError?.resolve().takeIf {
                    mobileSession.conflicts.uncertainWriteCheckErrorOperationId == checked.operationId
                }
            }
        UncertainWriteDetailsScreen(
            state = state,
            operation = operation,
            transaction = transaction,
            isChecked = isChecked,
            isNotFound = isNotFound,
            checkError = checkError,
            isSyncing = mobileSession.isSyncing,
            onCheckStatus = { operation?.let { onCheckStatus(it.operationId) } },
            onRetry = { operation?.let { onRetry(it.operationId) } },
            onDiscard = { operation?.let { onDiscard(it.operationId) } },
            onReviewConflict = {
                operation?.let {
                    mobileSession.clearTransactionWriteMessage()
                    state.selectedConflictOperationId = it.operationId
                    navigation.open(AppRoute.CONFLICT_REVIEW)
                }
            },
            onReviewRejected = {
                operation?.let {
                    state.selectedConflictOperationId = it.operationId
                    navigation.open(AppRoute.UNCERTAIN_WRITE)
                }
            },
            onDone = navigation.back,
        )
        return
    }
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.sync_choose_budget_title),
            stringResource(Res.string.sync_uncertain_choose_budget_detail),
            actionLabel = stringResource(Res.string.sync_choose_budget_action),
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
    }
}

/** The write being checked, else the one chosen, else the first whose outcome is unknown. */
private fun uncertainOperation(
    state: AppState,
    mobileSession: TandemMobileSession,
): OutboxOperationEntity? {
    val pendingOperation =
        if (state.selectedConflictOperationId.isNotBlank()) {
            mobileSession.pendingWrites.firstOrNull { it.operationId == state.selectedConflictOperationId }
        } else {
            mobileSession.pendingWrites.firstOrNull { it.status == UNCERTAIN_STATUS }
        }
    val checkedOperation =
        mobileSession.conflicts.checkedWriteOperation?.takeIf {
            it.operationId == state.selectedConflictOperationId ||
                (state.selectedConflictOperationId.isBlank() && it.operationId == mobileSession.conflicts.checkedWriteOperationId)
        }
    return checkedOperation ?: pendingOperation
}
