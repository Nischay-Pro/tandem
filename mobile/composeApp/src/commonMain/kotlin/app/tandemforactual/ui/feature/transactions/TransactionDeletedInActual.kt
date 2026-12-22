@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.observeStoredRecord
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_deleted_in_actual
import app.tandemforactual.ui.generated.resources.transactions_deleted_in_actual_detail
import org.jetbrains.compose.resources.stringResource

/** Whether the shown transaction was deleted in Actual, with no change of it still waiting here. */
@Composable
internal fun rememberDeletedInActual(
    state: AppState,
    mobileSession: TandemMobileSession,
): Boolean {
    val repository = mobileSession.repository
    val budgetId = state.selectedBudgetId
    val recordId = state.selectedTransactionRecordId
    val deleted by produceState(false, repository, budgetId, recordId) {
        value = false
        repository?.observeStoredRecord(budgetId, TRANSACTION_RECORD, recordId)?.collect { value = it?.deletedInActual == true }
    }
    return deleted
}

/** A delete made here and still waiting doesn't count, nor does an edit that still has a conflict to settle. */
internal val BudgetRecordEntity.deletedInActual: Boolean get() = remoteDeleted && !localDeleted && localJson == null

@Composable
internal fun TransactionDeletedInActual() {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.transactions_deleted_in_actual),
            stringResource(Res.string.transactions_deleted_in_actual_detail),
        )
    }
}
