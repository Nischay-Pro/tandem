@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide

/** The next few bills; tapping one posts, skips or changes it right here. */
@Composable
internal fun LiveUpcomingBillsCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    schedules: List<LiveScheduleSummary>,
) {
    val dateLabels = transactionDateLabels()
    val sectionKey = "live:${state.selectedBudgetId}:upcoming"
    val expanded = !state.isBudgetSectionCollapsed(sectionKey)
    val sheet = rememberScheduleActionsSheetState(state.selectedBudgetId)
    CollapsibleSectionCard(
        "Upcoming bills",
        "${schedules.size} scheduled",
        "See all",
        expanded = expanded,
        onToggleExpanded = { state.toggleBudgetSection(sectionKey) },
        onClick = { navigation.open(AppRoute.SCHEDULES) },
    ) {
        schedules.take(3).forEachIndexed { index, schedule ->
            if (index > 0) DividerLine()
            ListRow(
                schedule.name,
                scheduleRowSubtitle(schedule, dateLabels),
                schedule.amountLabel(state),
                leading = RowLeading.Icon(Lucide.CalendarDays),
                options = ListRowOptions(badge = scheduleRowBadge(schedule)),
                onClick = { sheet.open(schedule.id) },
            )
        }
    }
    ScheduleActionsSheet(state, mobileSession, navigation, schedules, sheet)
}
