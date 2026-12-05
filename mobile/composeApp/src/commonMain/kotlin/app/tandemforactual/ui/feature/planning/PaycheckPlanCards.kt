@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.PayFrequency
import app.tandemforactual.data.planning.PayPeriod
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.data.planning.PaycheckPlanner
import app.tandemforactual.data.planning.PaycheckShare
import app.tandemforactual.data.planning.PlannedSchedule
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.formatShortDate
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatWeekday
import app.tandemforactual.ui.core.format.platformFirstWeekday
import app.tandemforactual.ui.core.format.platformFullWeekdayName
import app.tandemforactual.ui.core.format.platformWeekday
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_assign
import app.tandemforactual.ui.generated.resources.paycheck_bill_due
import app.tandemforactual.ui.generated.resources.paycheck_biweekly
import app.tandemforactual.ui.generated.resources.paycheck_cover_detail
import app.tandemforactual.ui.generated.resources.paycheck_cover_title
import app.tandemforactual.ui.generated.resources.paycheck_covered
import app.tandemforactual.ui.generated.resources.paycheck_day
import app.tandemforactual.ui.generated.resources.paycheck_edit
import app.tandemforactual.ui.generated.resources.paycheck_extra_months
import app.tandemforactual.ui.generated.resources.paycheck_from_schedule
import app.tandemforactual.ui.generated.resources.paycheck_irregular
import app.tandemforactual.ui.generated.resources.paycheck_irregular_detail
import app.tandemforactual.ui.generated.resources.paycheck_last_day
import app.tandemforactual.ui.generated.resources.paycheck_left_over
import app.tandemforactual.ui.generated.resources.paycheck_monthly
import app.tandemforactual.ui.generated.resources.paycheck_next_payday
import app.tandemforactual.ui.generated.resources.paycheck_no_paydays
import app.tandemforactual.ui.generated.resources.paycheck_nothing_due
import app.tandemforactual.ui.generated.resources.paycheck_on
import app.tandemforactual.ui.generated.resources.paycheck_paydays
import app.tandemforactual.ui.generated.resources.paycheck_schedule_missing
import app.tandemforactual.ui.generated.resources.paycheck_semimonthly
import app.tandemforactual.ui.generated.resources.paycheck_short
import app.tandemforactual.ui.generated.resources.paycheck_twice_on
import app.tandemforactual.ui.generated.resources.paycheck_uncategorized
import app.tandemforactual.ui.generated.resources.paycheck_upcoming_detail
import app.tandemforactual.ui.generated.resources.paycheck_upcoming_title
import app.tandemforactual.ui.generated.resources.paycheck_weekly
import app.tandemforactual.ui.generated.resources.paycheck_weekly_on
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the cover-now card offers: how far To budget falls short, and the amount one tap would assign. */
internal data class CoverNowAction(
    val shortMinor: Long?,
    val assignMinor: Long?,
    val working: Boolean,
)

/** How often pay arrives, the next payday, and any month ahead with an extra paycheck. */
@Composable
internal fun PaydaysCard(
    pay: PaySchedule,
    planned: List<PlannedSchedule>,
    today: String,
    onEdit: (() -> Unit)?,
) {
    val followed = planned.firstOrNull { it.id == pay.scheduleId }
    val next = PaycheckPlanner.paydays(pay, today, followed).firstOrNull()
    val frequency =
        when {
            followed != null -> {
                followed.name
            }

            pay.frequency == PayFrequency.WEEKLY && pay.paydayWeekday != null -> {
                stringResource(Res.string.paycheck_weekly_on, fullWeekdayName(pay.paydayWeekday ?: 1))
            }

            pay.frequency == PayFrequency.SEMIMONTHLY -> {
                stringResource(
                    Res.string.paycheck_twice_on,
                    payDayWords(pay.payDays[0]),
                    payDayWords(pay.payDays[1]),
                )
            }

            else -> {
                stringResource(pay.frequency.label())
            }
        }
    SectionCard(
        stringResource(Res.string.paycheck_paydays),
        frequency,
        onEdit?.let { stringResource(Res.string.paycheck_edit) },
        onClick = onEdit,
    ) {
        ListRow(
            stringResource(if (next == null) Res.string.paycheck_no_paydays else Res.string.paycheck_next_payday),
            if (next == null) stringResource(Res.string.paycheck_irregular_detail) else null,
            trailing = next?.let(::shortDate),
            leading = RowLeading.None,
            options = ListRowOptions(showChevron = false),
        )
        val extra = PaycheckPlanner.extraPaycheckMonths(pay, today)
        val missing = pay.frequency == PayFrequency.SCHEDULE && followed == null
        if (extra.isNotEmpty() || missing) {
            SectionCardBody {
                if (missing) InlineMessage(stringResource(Res.string.paycheck_schedule_missing), InlineMessageKind.WARNING)
                if (extra.isNotEmpty()) {
                    InlineMessage(
                        stringResource(Res.string.paycheck_extra_months, extra.joinToString(", ", transform = ::shortMonth)),
                        InlineMessageKind.INFO,
                    )
                }
            }
        }
    }
}

/** The bills due before the next payday that the money in their categories doesn't cover yet, with one tap to assign. */
@Composable
internal fun CoverNowCard(
    period: PayPeriod,
    names: Map<String, String>,
    money: (Long) -> String,
    action: CoverNowAction,
    feedback: @Composable () -> Unit,
    onAssign: () -> Unit,
) {
    SectionCard(stringResource(Res.string.paycheck_cover_title), stringResource(Res.string.paycheck_cover_detail, shortDate(period.end))) {
        ShareRows(period.shares, names, money)
        SectionCardBody {
            if (period.shares.isEmpty()) InlineMessage(stringResource(Res.string.paycheck_covered), InlineMessageKind.SUCCESS)
            action.shortMinor?.let { InlineMessage(stringResource(Res.string.paycheck_short, money(it)), InlineMessageKind.WARNING) }
            action.assignMinor?.let {
                TandemActionButton(
                    stringResource(Res.string.paycheck_assign, money(it)),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    icon = Lucide.Check,
                    enabled = !action.working,
                    loading = action.working,
                    onClick = onAssign,
                )
            }
            feedback()
        }
    }
}

/** What to set aside from each later paycheck, and what's left of it when take-home pay is known. */
@Composable
internal fun UpcomingPaychecksCard(
    periods: List<PayPeriod>,
    names: Map<String, String>,
    takeHomeMinor: Long?,
    money: (Long) -> String,
) {
    if (periods.isEmpty()) return
    SectionCard(stringResource(Res.string.paycheck_upcoming_title), stringResource(Res.string.paycheck_upcoming_detail)) {
        periods.forEachIndexed { index, period ->
            if (index > 0) DividerLine()
            val due =
                period.shares
                    .mapNotNull { names[it.categoryId] }
                    .joinToString(", ")
                    .ifEmpty { stringResource(Res.string.paycheck_nothing_due) }
            val left = takeHomeMinor?.let { stringResource(Res.string.paycheck_left_over, money(it - period.totalMinor)) }
            ListRow(
                stringResource(Res.string.paycheck_on, shortDate(period.start)),
                listOfNotNull(due, left).joinToString("\n"),
                trailing = money(period.totalMinor),
                leading = RowLeading.None,
                options = ListRowOptions(showChevron = false),
            )
        }
    }
}

/** A note that bills without a category can't be planned against one. */
@Composable
internal fun UncategorizedBillsNote(count: Int) {
    if (count == 0) return
    InlineMessage(pluralStringResource(Res.plurals.paycheck_uncategorized, count, count), InlineMessageKind.INFO)
}

@Composable
private fun ShareRows(
    shares: List<PaycheckShare>,
    names: Map<String, String>,
    money: (Long) -> String,
) {
    shares.forEachIndexed { index, share ->
        if (index > 0) DividerLine()
        ListRow(
            names[share.categoryId] ?: share.bills.first().name,
            share.bills.map { bill -> stringResource(Res.string.paycheck_bill_due, bill.name, shortDate(bill.date)) }.joinToString("\n"),
            trailing = money(share.amountMinor),
            leading = RowLeading.None,
            options = ListRowOptions(showChevron = false),
        )
    }
}

@Composable
private fun payDayWords(day: Int): String =
    if (day == PaySchedule.LAST_DAY) stringResource(Res.string.paycheck_last_day) else stringResource(Res.string.paycheck_day, day)

internal fun PayFrequency.label() =
    when (this) {
        PayFrequency.WEEKLY -> Res.string.paycheck_weekly
        PayFrequency.BIWEEKLY -> Res.string.paycheck_biweekly
        PayFrequency.SEMIMONTHLY -> Res.string.paycheck_semimonthly
        PayFrequency.MONTHLY -> Res.string.paycheck_monthly
        PayFrequency.IRREGULAR -> Res.string.paycheck_irregular
        PayFrequency.SCHEDULE -> Res.string.paycheck_from_schedule
    }

/** Weekdays numbered 1 for Monday to 7 for Sunday, starting on the locale's first day of the week. */
internal fun weekdaysInLocaleOrder(): List<Int> {
    val first = 1 + (platformFirstWeekday() - platformWeekday(2026, 5, 1) + 7) % 7
    return (0 until 7).map { (first + it - REFERENCE_MONDAY).mod(7) + 1 }
}

internal fun shortWeekdayName(weekday: Int): String = formatWeekday(2026, 5, REFERENCE_MONDAY + weekday - 1)

internal fun fullWeekdayName(weekday: Int): String = platformFullWeekdayName(2026, 5, REFERENCE_MONDAY + weekday - 1)

private const val REFERENCE_MONDAY = 4

internal fun shortDate(iso: String): String =
    formatShortDate(CalendarDate(iso.take(4).toInt(), iso.substring(5, 7).toInt(), iso.substring(8, 10).toInt()))

private fun shortMonth(monthId: String): String = formatShortMonth(monthId.take(4).toInt(), monthId.substring(5, 7).toInt())
