@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.module_upcoming_bills
import app.tandemforactual.ui.generated.resources.schedules_count
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
        stringResource(Res.string.module_upcoming_bills),
        pluralStringResource(Res.plurals.schedules_count, schedules.size, formatInteger(schedules.size)),
        expanded = expanded,
        onToggleExpanded = { state.toggleBudgetSection(sectionKey) },
    ) {
        schedules.take(UPCOMING_BILLS_SHOWN).forEachIndexed { index, schedule ->
            if (index > 0) DividerLine()
            ListRow(
                maskedName(schedule.name),
                scheduleRowSubtitle(schedule, dateLabels),
                schedule.amountLabel(state),
                leading = RowLeading.Icon(Lucide.CalendarDays),
                options = ListRowOptions(trailingColor = amountColor(schedule.bringsMoneyIn()), badge = scheduleRowBadge(schedule)),
                onClick = { sheet.open(schedule.id) },
            )
        }
    }
    ScheduleActionsSheet(state, mobileSession, navigation, schedules, sheet)
}

private const val UPCOMING_BILLS_SHOWN = 3
