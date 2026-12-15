package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.formatTransactionListDate
import app.tandemforactual.ui.design.money.signedAmountColor
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedule_overdue
import app.tandemforactual.ui.generated.resources.schedule_overdue_since
import org.jetbrains.compose.resources.stringResource

/** The subtitle of a payment still owed since [dueDate]. */
@Composable
internal fun overdueSubtitle(dueDate: String): String = stringResource(Res.string.schedule_overdue_since, formatLiveDate(dueDate))

/** The warning badge a row shows on an overdue payment's icon. */
@Composable
internal fun overdueBadge(): RowBadge = RowBadge(null, tandemPalette.warning, stringResource(Res.string.schedule_overdue))

/** A schedule row's subtitle: when it is next due, or that it is overdue since then, and its account. */
@Composable
internal fun scheduleRowSubtitle(
    schedule: LiveScheduleSummary,
    dateLabels: TransactionDateLabels,
): String {
    val today = rememberTodayIsoDate()
    val date =
        when {
            CashFlow.isOverdue(schedule.nextDate, today) -> overdueSubtitle(schedule.nextDate)
            else -> formatTransactionListDate(schedule.nextDate, today, dateLabels)
        }
    return listOfNotNull(date, schedule.accountName).joinToString(" · ")
}

/** The overdue badge for a schedule whose next date has passed, or null. */
@Composable
internal fun scheduleRowBadge(schedule: LiveScheduleSummary): RowBadge? =
    if (CashFlow.isOverdue(schedule.nextDate, rememberTodayIsoDate())) overdueBadge() else null

/** A schedule row's amount colour: positive for income, as Activity shows it, else [otherwise]. */
@Composable
internal fun scheduleRowAmountColor(
    schedule: LiveScheduleSummary,
    otherwise: Color = tandemPalette.text,
): Color = signedAmountColor(schedule.amountMinor ?: schedule.amountRangeMinor?.first ?: 0L, otherwise)
