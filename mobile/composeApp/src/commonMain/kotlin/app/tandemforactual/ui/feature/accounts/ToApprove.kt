package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.observeUnreviewedTransactionIds
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.state.AppState
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** The account's transactions whose notes carry Actual's `#unreviewed` tag, and how to approve them. */
internal class ToApprove(
    val waiting: Set<String>,
    val approve: (Set<String>) -> Unit,
)

@Composable
internal fun rememberToApprove(
    state: AppState,
    mobileSession: TandemMobileSession,
    accountId: String?,
): ToApprove {
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository
    val waiting by remember(repository, budgetId, accountId) {
        accountId?.let { repository?.observeUnreviewedTransactionIds(budgetId, it) } ?: flowOf(emptySet())
    }.collectAsState(emptySet())
    val scope = rememberCoroutineScope()
    return ToApprove(waiting) { ids ->
        scope.launch { mobileSession.transactions.applyBulkEdit(budgetId, ids.toList(), BulkTransactionEdit.MarkReviewed) }
    }
}
