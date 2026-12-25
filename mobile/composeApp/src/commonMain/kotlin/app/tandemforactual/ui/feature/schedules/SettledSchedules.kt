@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.allScheduleSummaries
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.settledOnly
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_completed
import app.tandemforactual.ui.generated.resources.schedules_completed_detail
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The schedules nothing more is owed on that Actual still lists: completed ones, and one-time ones already paid. */
@Composable
internal fun rememberSettledSchedules(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<LiveScheduleSummary> {
    val budgetId = state.selectedBudgetId
    val today = rememberTodayIsoDate()
    val unnamed = stringResource(Res.string.schedules_unnamed)
    val schedules = mobileSession.scheduleRecords
    val payees = mobileSession.payeeRecords
    val accounts = mobileSession.accountRecords
    val rules = mobileSession.ruleRecords
    val pending = mobileSession.schedules.pendingScheduleActions
    val transactions = mobileSession.transactionRecords
    val inputs = listOf(budgetId, today, unnamed, schedules, payees, accounts, rules, pending, transactions)
    val settled by produceState(emptyList<LiveScheduleSummary>(), inputs) {
        value =
            withContext(Dispatchers.Default) {
                allScheduleSummaries(schedules, payees, accounts, rules, pending, unnamed)
                    .settledOnly(mobileSession.repository, budgetId, today)
            }
    }
    return settled
}

/** The completed schedules, folded away as in Actual until someone looks for them. */
internal fun LazyListScope.completedScheduleItems(
    state: AppState,
    completed: List<LiveScheduleSummary>,
    onOpen: (LiveScheduleSummary) -> Unit,
) {
    if (completed.isEmpty()) return
    item(key = "completed-schedules") {
        val section = "${state.selectedBudgetId}:completed-schedules"
        CollapsibleSectionCard(
            stringResource(Res.string.schedules_completed),
            stringResource(Res.string.schedules_completed_detail),
            expanded = state.isBudgetSectionCollapsed(section),
            onToggleExpanded = { state.toggleBudgetSection(section) },
        ) {
            completed.forEachIndexed { index, schedule ->
                if (index > 0) DividerLine()
                ListRow(
                    maskedName(schedule.name),
                    schedule.accountName?.let { maskedName(it) },
                    schedule.amountLabel(state),
                    leading = RowLeading.Icon(Lucide.CircleCheck),
                    onClick = { onOpen(schedule) },
                )
            }
        }
    }
}
