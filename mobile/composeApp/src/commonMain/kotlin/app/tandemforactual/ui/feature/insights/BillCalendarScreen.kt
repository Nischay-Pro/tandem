@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CashFlow
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.leadingBlankDays
import app.tandemforactual.ui.core.format.maskedScheduledAmount
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.weekdayHeaders
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.bringsMoneyIn
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.PeriodStepper
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.money.amountColor
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.insights_bill_month_totals
import app.tandemforactual.ui.generated.resources.insights_bills
import app.tandemforactual.ui.generated.resources.insights_deposits
import app.tandemforactual.ui.generated.resources.insights_no_schedules
import app.tandemforactual.ui.generated.resources.insights_no_schedules_detail
import app.tandemforactual.ui.generated.resources.insights_nothing_scheduled
import app.tandemforactual.ui.generated.resources.module_month_summary
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private data class BillEvent(
    val date: String,
    val name: String,
    val payeeId: String?,
    val displayMinor: Long,
    val countedMinor: Long,
    val incoming: Boolean,
)

/** A month's scheduled bills and income on a calendar, with the chosen day's list below. */
@Composable
internal fun BillCalendarScreen(
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
    schedules: List<LiveScheduleSummary>,
    converter: BudgetCurrencyConverter,
) {
    val today = platformTodayIsoDate()
    var monthId by rememberSaveable { mutableStateOf(today.take(7)) }
    var selected by rememberSaveable(monthId) { mutableStateOf(if (today.startsWith(monthId)) today else null) }
    val onBudgetIds = liveAccounts.filter { !it.offBudget && !it.closed }.mapTo(mutableSetOf(), LiveAccountSummary::id)
    val events =
        remember(schedules, monthId, onBudgetIds, converter, today) {
            val first = "$monthId-01"
            val last = "$monthId-${SpendingInsights.daysInMonth(monthId).toString().padStart(2, '0')}"
            schedules
                .flatMap { schedule ->
                    val raw = schedule.amountMinor ?: schedule.amountRangeMinor?.let { (low, high) -> (low + high) / 2 } ?: 0
                    val amount =
                        if (schedule.accountId == null) {
                            raw
                        } else {
                            converter.convert(schedule.accountId, raw) ?: return@flatMap emptyList()
                        }
                    val sign = flowSign(schedule, onBudgetIds)
                    val display = amount * (sign ?: 1)
                    val counted = amount * (sign ?: 0)
                    CashFlow
                        .scheduleDates(schedule.dateValueJson, first, last)
                        .filter { it.startsWith(monthId) && (it < today || it >= schedule.nextDate) }
                        .map { BillEvent(it, schedule.name, schedule.payeeId, display, counted, schedule.bringsMoneyIn(sign ?: 1)) }
                }.sortedBy { it.date }
        }
    PageColumns(
        primary = {
            val year = monthId.take(4).toInt()
            val month = monthId.drop(5).toInt()
            PeriodStepper(
                formatMonth(year, month),
                stringResource(Res.string.date_picker_previous_month),
                stringResource(Res.string.date_picker_next_month),
                { monthId = SpendingInsights.shiftMonth(monthId, -1) },
                { monthId = SpendingInsights.shiftMonth(monthId, 1) },
            )
            MonthTotals(state, events)
            SurfaceCard {
                MonthGrid(monthId, today, selected, events) { selected = it }
            }
        },
        secondary = {
            if (schedules.isEmpty()) {
                EmptyStateCard(stringResource(Res.string.insights_no_schedules), stringResource(Res.string.insights_no_schedules_detail))
            } else {
                DayList(state, selected, events)
            }
        },
    )
}

@Composable
private fun MonthTotals(
    state: AppState,
    events: List<BillEvent>,
) {
    val out = -events.filter { it.countedMinor < 0 }.sumOf { it.countedMinor }
    val incoming = events.filter { it.countedMinor > 0 }.sumOf { it.countedMinor }
    Text(
        stringResource(Res.string.insights_bill_month_totals, state.maskedCurrency(out), state.maskedCurrency(incoming)),
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
        style = tabularTextStyle,
    )
}

@Composable
private fun MonthGrid(
    monthId: String,
    today: String,
    selected: String?,
    events: List<BillEvent>,
    onSelect: (String) -> Unit,
) {
    val palette = tandemPalette
    val year = monthId.take(4).toInt()
    val month = monthId.drop(5).toInt()
    val cells = List(leadingBlankDays(year, month)) { null } + (1..SpendingInsights.daysInMonth(monthId)).toList()
    val byDate = events.groupBy { it.date }
    Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Row {
            weekdayHeaders().forEach { name ->
                Text(
                    name,
                    Modifier.weight(1f),
                    color = palette.muted,
                    fontSize = TandemTypography.micro,
                    textAlign = TextAlign.Center,
                )
            }
        }
        cells.chunked(DAYS_PER_WEEK).forEach { week ->
            Row {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val date = "$monthId-${day.toString().padStart(2, '0')}"
                        DayCell(day, date == today, date == selected, byDate[date].orEmpty(), Modifier.weight(1f)) { onSelect(date) }
                    }
                }
                repeat(DAYS_PER_WEEK - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: Int,
    isToday: Boolean,
    isSelected: Boolean,
    events: List<BillEvent>,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val description = billDayDescription(day, events)
    Column(
        modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .atLeastSquare()
            .clip(RoundedCornerShape(TandemShapes.control))
            .background(if (isSelected) palette.accentSurface else palette.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "$day",
            color = if (isToday) palette.accent else palette.text,
            fontSize = TandemTypography.compactBody,
            fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
        )
        Row(
            Modifier.height(DOT_SIZE),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        ) {
            events.filter { it.countedMinor != 0L }.take(MAX_DAY_DOTS).forEach { event ->
                val dot = Modifier.size(DOT_SIZE).clip(CircleShape)
                if (event.countedMinor < 0) {
                    Box(dot.background(palette.negative))
                } else {
                    Box(dot.border(1.25.dp, palette.positive, CircleShape))
                }
            }
        }
    }
}

/** Square while the day and its dots fit, taller once larger text needs the room, so the day is never clipped. */
private fun Modifier.atLeastSquare(): Modifier =
    layout { measurable, constraints ->
        val side = constraints.maxWidth.coerceAtMost(constraints.maxHeight)
        val placeable = measurable.measure(constraints.copy(minHeight = maxOf(constraints.minHeight, side)))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

private val DOT_SIZE = 6.dp

private const val MAX_DAY_DOTS = 3

@Composable
private fun billDayDescription(
    day: Int,
    events: List<BillEvent>,
): String {
    val bills = events.count { it.countedMinor < 0 }
    val income = events.count { it.countedMinor > 0 }
    val parts =
        listOfNotNull(
            bills.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.insights_bills, it, it) },
            income.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.insights_deposits, it, it) },
        )
    return if (parts.isEmpty()) "$day" else "$day, ${parts.joinToString(", ")}"
}

@Composable
private fun DayList(
    state: AppState,
    selected: String?,
    events: List<BillEvent>,
) {
    val shown = selected?.let { day -> events.filter { it.date == day } } ?: events
    val title = selected?.let { formatLiveDate(it) } ?: stringResource(Res.string.module_month_summary)
    SectionCard(title, if (shown.isEmpty()) stringResource(Res.string.insights_nothing_scheduled) else null) {
        shown.forEachIndexed { index, event ->
            if (index > 0) DividerLine()
            ListRow(
                event.name,
                if (selected == null) formatLiveDate(event.date) else null,
                state.maskedScheduledAmount(event.displayMinor, event.incoming),
                leading = RowLeading.Payee(event.name),
                options = ListRowOptions(trailingColor = amountColor(event.incoming), showChevron = false),
            )
        }
    }
}
