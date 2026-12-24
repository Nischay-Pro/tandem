@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.ui.core.format.TransactionDateLabels
import app.tandemforactual.ui.core.format.amountLabel
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.transactionDateLabels
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.schedules.upcomingLength
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.OccurrenceStatus
import app.tandemforactual.ui.core.state.ScheduledOccurrence
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.formatTransactionListDate
import app.tandemforactual.ui.core.state.liveScheduleSummaries
import app.tandemforactual.ui.core.state.scheduledOccurrences
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowBadge
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.scheduled_adds_automatically
import app.tandemforactual.ui.generated.resources.scheduled_due_today
import app.tandemforactual.ui.generated.resources.scheduled_missed
import app.tandemforactual.ui.generated.resources.scheduled_missed_count
import app.tandemforactual.ui.generated.resources.scheduled_missed_on
import app.tandemforactual.ui.generated.resources.scheduled_next_count
import app.tandemforactual.ui.generated.resources.scheduled_not_added_automatically
import app.tandemforactual.ui.generated.resources.scheduled_paid_on
import app.tandemforactual.ui.generated.resources.schedules_unnamed
import app.tandemforactual.ui.generated.resources.section_see_all
import app.tandemforactual.ui.generated.resources.sync_section_scheduled
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SHOWN_OCCURRENCES = 5

/** The account's scheduled transactions for its register, including schedule changes still waiting to sync. */
@Composable
internal fun rememberRegisterOccurrences(
    mobileSession: TandemMobileSession,
    accountId: String?,
): List<ScheduledOccurrence> {
    val today = rememberTodayIsoDate()
    val schedules = mobileSession.scheduleRecords
    val payees = mobileSession.payeeRecords
    val accounts = mobileSession.accountRecords
    val rules = mobileSession.ruleRecords
    val pending = mobileSession.schedules.pendingScheduleActions
    val transactions = mobileSession.transactionRecords
    val unnamed = stringResource(Res.string.schedules_unnamed)
    val length = mobileSession.upcomingLength
    return remember(accountId, today, schedules, payees, accounts, rules, pending, transactions, unnamed, length) {
        if (accountId == null) {
            emptyList()
        } else {
            val summaries = liveScheduleSummaries(schedules, payees, accounts, rules, pending, unnamed)
            scheduledOccurrences(summaries, transactions, accountId, today, length)
        }
    }
}

/** What a scheduled row says about its date: missed, due today, or when it's coming. */
@Composable
internal fun ScheduledOccurrence.statusLabel(labels: TransactionDateLabels): String {
    val date =
        when (status) {
            OccurrenceStatus.MISSED -> stringResource(Res.string.scheduled_missed_on, formatLiveDate(date, labels.undated))
            OccurrenceStatus.DUE -> stringResource(Res.string.scheduled_due_today)
            OccurrenceStatus.UPCOMING -> formatTransactionListDate(date, labels = labels)
            OccurrenceStatus.PAID -> stringResource(Res.string.scheduled_paid_on, formatLiveDate(date, labels.undated))
        }
    return when {
        schedule.leftToActual -> stringResource(Res.string.scheduled_not_added_automatically, date)
        schedule.postsTransaction -> stringResource(Res.string.scheduled_adds_automatically, date)
        else -> date
    }
}

/** An account's missed, due and coming scheduled transactions; tapping one posts, skips or changes it right here. */
@Composable
internal fun ScheduledOccurrencesCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    occurrences: List<ScheduledOccurrence>,
) {
    if (occurrences.isEmpty()) return
    val dateLabels = transactionDateLabels()
    val sheet = rememberScheduleActionsSheetState(state.selectedBudgetId)
    val shown = occurrences.take(SHOWN_OCCURRENCES)
    val missed = occurrences.count { it.status == OccurrenceStatus.MISSED }
    val missedLabel = stringResource(Res.string.scheduled_missed)
    SectionCard(
        stringResource(Res.string.sync_section_scheduled),
        if (missed > 0) {
            pluralStringResource(Res.plurals.scheduled_missed_count, missed, missed)
        } else {
            stringResource(Res.string.scheduled_next_count, shown.size)
        },
        action = stringResource(Res.string.section_see_all),
        onClick = { navigation.open(AppRoute.SCHEDULES) },
    ) {
        shown.forEachIndexed { index, occurrence ->
            if (index > 0) DividerLine()
            ListRow(
                maskedName(occurrence.schedule.name),
                occurrence.statusLabel(dateLabels),
                occurrence.schedule.amountLabel(state),
                leading = RowLeading.Icon(Lucide.CalendarClock),
                options =
                    ListRowOptions(
                        trailingColor = amountColor(occurrence.schedule.bringsMoneyIn()),
                        badge = RowBadge(null, tandemPalette.warning, missedLabel).takeIf { occurrence.status == OccurrenceStatus.MISSED },
                    ),
                onClick = { sheet.open(occurrence.schedule.id) },
            )
        }
    }
    ScheduleActionsSheet(state, mobileSession, navigation, occurrences.map { it.schedule }.distinctBy { it.id }, sheet)
}
