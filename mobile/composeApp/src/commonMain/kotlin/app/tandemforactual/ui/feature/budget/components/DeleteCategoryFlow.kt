@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.hasWaitingBudget
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.usage.UsageState
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import kotlinx.coroutines.CoroutineScope

/** What deleting a category needs: its usage check and, when something must move, where it can go. */
internal class DeleteCategoryFlow(
    val usage: UsageState,
    val needsTransfer: Boolean,
    val destinations: List<DeleteDestination>,
)

/**
 * Whether a category with [usage] has transactions or budgeted amounts to move, counting [waiting] ones the queue still
 * holds; when the count can't be read, it asks.
 */
internal fun deleteNeedsTransfer(
    usage: UsageState,
    waiting: Boolean,
): Boolean? =
    when (usage) {
        UsageState.Checking -> null
        UsageState.Unavailable -> true
        is UsageState.Ready -> usage.usage.needsTransfer || waiting
    }

/**
 * Whether [categoryIds] have had a waiting budget at any time while the delete dialog is open. The usage check runs once,
 * so it misses a budget that syncs meanwhile and leaves the queue.
 */
@Composable
internal fun rememberWaitingBudget(
    mobileSession: TandemMobileSession,
    budgetId: String,
    categoryIds: Set<String>,
): Boolean {
    val waiting = mobileSession.budgetQueue.hasWaitingBudget(budgetId, categoryIds)
    var seen by remember { mutableStateOf(false) }
    SideEffect { if (waiting) seen = true }
    return waiting || seen
}

/** Checks the category each time Delete is tapped, as Actual does, then shows the one delete dialog. */
@Composable
internal fun CategoryDeleteFlow(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary?,
    groups: List<LiveCategoryGroupSummary>,
    isIncome: Boolean,
    sheets: CategoryDetailSheetState,
    scope: CoroutineScope,
) {
    if (!sheets.showDeleteDialog) return
    val waiting = rememberWaitingBudget(mobileSession, state.selectedBudgetId, setOfNotNull(category?.id))
    if (category == null) return
    val usage = rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.CATEGORY, category.id)
    val needsTransfer = deleteNeedsTransfer(usage, waiting) ?: return
    val destinations = rememberDeleteDestinations(state, mobileSession, groups, isIncome, null, category.id)
    val flow = DeleteCategoryFlow(usage, needsTransfer, destinations)
    DeleteCategoryDialog(state, navigation, mobileSession, category, flow, sheets, scope)
}
