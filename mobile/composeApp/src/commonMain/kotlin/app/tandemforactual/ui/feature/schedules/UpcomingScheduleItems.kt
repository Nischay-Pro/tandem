@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.ui.ScheduleLeftToActualNotice
import app.tandemforactual.ui.core.ui.TransactionSyncChip
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.mostUrgentSyncStatus
import app.tandemforactual.ui.core.ui.scheduleRowBadge
import app.tandemforactual.ui.core.ui.scheduleRowSubtitle
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.ListRowTrailingText
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.scheduled_paid_on
import app.tandemforactual.ui.generated.resources.schedules_discovery_next
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming_detail
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** One card per upcoming schedule, tagged while a change to it waits to sync, or an empty state. */
internal fun LazyListScope.upcomingScheduleItems(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
    openId: String?,
    dateLabels: TransactionDateLabels,
    onOpen: (LiveScheduleSummary) -> Unit,
) {
    if (schedules.isEmpty()) {
        item(key = "upcoming-schedules-empty") {
            SurfaceCard {
                EmptyState(
                    stringResource(Res.string.schedules_none_upcoming),
                    stringResource(Res.string.schedules_none_upcoming_detail),
                    modifier = Modifier.fillMaxWidth().padding(TandemSpacing.large),
                )
            }
        }
    } else {
        items(schedules.size, key = { index -> schedules[index].id }) { index ->
            val schedule = schedules[index]
            val today = rememberTodayIsoDate()
            SurfaceCard(highlighted = schedule.id == openId) {
                ScheduleLeftToActualNotice(schedule)
                val options = ListRowOptions(trailingColor = amountColor(schedule.bringsMoneyIn()), badge = scheduleRowBadge(schedule))
                val amount = schedule.amountLabel(state)
                val syncStatus =
                    mostUrgentSyncStatus(
                        mobileSession.schedules.pendingScheduleActionsFor(state.selectedBudgetId, schedule.id).map { it.status },
                    )
                ListRow(
                    maskedName(schedule.name),
                    schedule.paidOn(today)?.let { paidRowSubtitle(schedule, it, dateLabels) } ?: scheduleRowSubtitle(schedule, dateLabels),
                    amount,
                    leading = RowLeading.Icon(Lucide.CalendarDays),
                    options = options,
                    onClick = { onOpen(schedule) },
                    trailingContent = syncStatus?.let { status -> { AmountWithSyncTag(amount, options, status) } },
                )
            }
        }
    }
}

/** "Paid · Dec 22 · Next Dec 29 · Checking", as Actual keeps a schedule paid today on its date until that has passed. */
@Composable
private fun paidRowSubtitle(
    schedule: LiveScheduleSummary,
    paidDate: String,
    dateLabels: TransactionDateLabels,
): String =
    listOfNotNull(
        stringResource(Res.string.scheduled_paid_on, formatLiveDate(paidDate, dateLabels.undated)),
        schedule.nextDate
            .takeIf { it != paidDate }
            ?.let { stringResource(Res.string.schedules_discovery_next, formatLiveDate(it, dateLabels.undated)) },
        schedule.accountName?.let { maskedName(it) },
    ).joinToString(" · ")

/** The amount with the small tag of the change to the schedule that waits to sync under it. */
@Composable
internal fun AmountWithSyncTag(
    amount: String,
    options: ListRowOptions,
    status: String,
) {
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        ListRowTrailingText(amount, options)
        TransactionSyncChip(status)
    }
}
