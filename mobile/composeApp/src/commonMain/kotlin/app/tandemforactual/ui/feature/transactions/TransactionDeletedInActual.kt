@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.observeStoredRecord
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.transactions_choose_budget
import app.tandemforactual.ui.generated.resources.transactions_deleted_in_actual
import app.tandemforactual.ui.generated.resources.transactions_deleted_in_actual_detail
import app.tandemforactual.ui.generated.resources.transactions_unavailable
import app.tandemforactual.ui.generated.resources.transactions_unavailable_detail
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun rememberStoredTransaction(
    state: AppState,
    mobileSession: TandemMobileSession,
): StoredTransaction {
    val repository = mobileSession.repository
    val budgetId = state.selectedBudgetId
    val recordId = state.selectedTransactionRecordId
    val stored by produceState(StoredTransaction.LOADING, repository, budgetId, recordId) {
        value = StoredTransaction.LOADING
        repository?.observeStoredRecord(budgetId, TRANSACTION_RECORD, recordId)?.collect {
            value =
                when {
                    it == null && value == StoredTransaction.PRESENT -> StoredTransaction.PRESENT
                    it == null -> StoredTransaction.MISSING
                    it.deletedInActual -> StoredTransaction.DELETED_IN_ACTUAL
                    else -> StoredTransaction.PRESENT
                }
        }
    }
    return stored
}

/** A delete made here and still waiting doesn't count, nor does an edit that still has a conflict to settle. */
internal val BudgetRecordEntity.deletedInActual: Boolean get() = remoteDeleted && !localDeleted && localJson == null

@Composable
internal fun TransactionDeletedInActual(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.transactions_deleted_in_actual),
            stringResource(Res.string.transactions_deleted_in_actual_detail),
            actionLabel = stringResource(Res.string.common_back),
            onAction = navigation.backToList,
        )
    }
}

/** Shows why the transaction can't be shown, and calls it deleted only when Actual says so. */
@Composable
internal fun TransactionGone(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
): Boolean {
    when (rememberStoredTransaction(state, mobileSession)) {
        StoredTransaction.DELETED_IN_ACTUAL -> TransactionDeletedInActual(navigation)
        StoredTransaction.MISSING -> TransactionUnavailable(state, navigation)
        else -> return false
    }
    return true
}

/** The neutral page for a selection that is gone or not restored yet: the way back to the list, or Choose budget with none open. */
@Composable
internal fun TransactionUnavailable(
    state: AppState,
    navigation: AppNavigation,
) {
    val budgetOpen = state.selectedBudgetId.isNotBlank()
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.transactions_unavailable),
            stringResource(Res.string.transactions_unavailable_detail),
            actionLabel = stringResource(if (budgetOpen) Res.string.common_back else Res.string.transactions_choose_budget),
            onAction = { if (budgetOpen) navigation.backToList() else navigation.open(AppRoute.BUDGET_CHOOSER) },
        )
    }
}
