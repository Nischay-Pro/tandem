@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.data.store.observeUnreviewedTransactionIds
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.transactions.applyBulkEdit
import app.tandemforactual.ui.core.session.transactions.deleteTransactionsWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_approve
import app.tandemforactual.ui.generated.resources.accounts_import_approve_all
import app.tandemforactual.ui.generated.resources.accounts_import_reject
import app.tandemforactual.ui.generated.resources.accounts_import_to_approve
import app.tandemforactual.ui.generated.resources.accounts_import_waiting
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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

/** Transactions waiting under To approve: each can be opened to edit, approved or rejected, or all approved at once. */
@Composable
internal fun ImportApprovalCard(
    review: ToApprove,
    waiting: List<TransactionItem>,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    if (review.waiting.isEmpty()) return
    val scope = rememberCoroutineScope()
    val enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    SectionCard(
        stringResource(Res.string.accounts_import_to_approve),
        detail = pluralStringResource(Res.plurals.accounts_import_waiting, review.waiting.size, review.waiting.size),
    ) {
        SectionCardBody {
            TandemActionButton(
                stringResource(Res.string.accounts_import_approve_all),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.CircleCheck,
                enabled = enabled,
            ) {
                review.approve(review.waiting)
            }
        }
        waiting.forEach { item ->
            val id = item.recordId ?: return@forEach
            DividerLine()
            TransactionRow(item, state.privacyModeEnabled) { openTransaction(state, navigation, item, isLive = true) }
            Row(
                Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                TandemActionButton(
                    stringResource(Res.string.accounts_import_approve),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f),
                    icon = Lucide.Check,
                    enabled = enabled,
                ) {
                    review.approve(setOf(id))
                }
                TandemActionButton(
                    stringResource(Res.string.accounts_import_reject),
                    TandemActionButtonTone.DESTRUCTIVE,
                    Modifier.weight(1f),
                    icon = Lucide.Trash2,
                    enabled = enabled,
                ) {
                    scope.launch { mobileSession.transactions.deleteTransactionsWithUndo(state.selectedBudgetId, setOf(id)) }
                }
            }
        }
    }
}
