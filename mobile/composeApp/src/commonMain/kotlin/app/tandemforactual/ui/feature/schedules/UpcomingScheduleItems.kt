@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.ui.ScheduleLeftToActualNotice
import app.tandemforactual.ui.core.ui.scheduleRowBadge
import app.tandemforactual.ui.core.ui.scheduleRowSubtitle
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming
import app.tandemforactual.ui.generated.resources.schedules_none_upcoming_detail
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** One card per upcoming schedule with its pending-action notices, or an empty state. */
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
            SurfaceCard(highlighted = schedule.id == openId) {
                ScheduleLeftToActualNotice(schedule)
                SchedulePendingNotices(state, mobileSession, schedule)
                ListRow(
                    schedule.name,
                    scheduleRowSubtitle(schedule, dateLabels),
                    schedule.amountLabel(state),
                    leading = RowLeading.Icon(Lucide.CalendarDays),
                    options = ListRowOptions(trailingColor = amountColor(schedule.bringsMoneyIn()), badge = scheduleRowBadge(schedule)),
                    onClick = { onOpen(schedule) },
                )
            }
        }
    }
}

@Composable
private fun SchedulePendingNotices(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
) {
    mobileSession.schedules.pendingScheduleActionsFor(state.selectedBudgetId, schedule.id).forEach { pendingAction ->
        val actionLabel = mobileSession.schedules.scheduleActionStatusActionLabel(pendingAction)?.resolve()
        InlineMessage(
            text = mobileSession.schedules.scheduleActionStatusMessage(pendingAction).resolve(),
            kind =
                if (pendingAction.status in setOf(UNCERTAIN_STATUS, CONFLICT_STATUS, REJECTED_STATUS)) {
                    InlineMessageKind.WARNING
                } else {
                    InlineMessageKind.INFO
                },
            actionLabel = actionLabel,
            onAction = if (actionLabel != null) ({ mobileSession.schedules.performScheduleActionStatusAction(pendingAction) }) else null,
        )
    }
}
