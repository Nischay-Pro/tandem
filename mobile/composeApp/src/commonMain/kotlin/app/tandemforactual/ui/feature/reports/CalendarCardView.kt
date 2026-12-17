@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.CalendarCard
import app.tandemforactual.data.store.CalendarDay
import app.tandemforactual.data.store.CalendarMonth
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatReportPercentage
import app.tandemforactual.ui.core.format.leadingBlankDays
import app.tandemforactual.ui.core.format.weekdayHeaders
import app.tandemforactual.ui.design.buttons.TandemNavigationChevronButton
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.money_flow_card_unsupported
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.reports_calendar_expenses
import app.tandemforactual.ui.generated.resources.reports_calendar_income
import app.tandemforactual.ui.generated.resources.reports_no_period_data
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** A calendar card from Actual's dashboards: each day's money in and out, as bars filling the day by its share of the month. */
@Composable
internal fun CalendarCardView(
    card: BudgetDashboardCard,
    result: CalendarCard?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title, result?.let { dashboardMonthsLabel(it.startMonth, it.endMonth) }) {
        SectionCardBody {
            val months = result?.months
            when {
                result == null -> {
                    ReportChartSkeleton(CALENDAR_SKELETON_HEIGHT)
                }

                months == null -> {
                    InlineMessage(stringResource(Res.string.money_flow_card_unsupported), InlineMessageKind.INFO)
                }

                months.isEmpty() -> {
                    InlineMessage(stringResource(Res.string.reports_no_period_data), InlineMessageKind.INFO)
                }

                else -> {
                    val hidden = stringResource(Res.string.privacy_amount_hidden)
                    CalendarMonths(months, CalendarMoney(displaySettings, hidden.takeIf { hideAmounts }))
                }
            }
            val missingRates = result?.missingRates.orEmpty()
            if (missingRates.isNotEmpty()) {
                InlineMessage(
                    stringResource(Res.string.accounts_net_worth_missing_rates, missingRates.sorted().joinToString()),
                    InlineMessageKind.INFO,
                )
            }
        }
    }
}

/** How a calendar card writes money and shares. While amounts are hidden, [hiddenWord] is what's read out in their place. */
internal class CalendarMoney(
    private val displaySettings: BudgetDisplaySettings?,
    private val hiddenWord: String?,
) {
    fun amount(minorUnits: Long): String = if (hiddenWord != null) HIDDEN_AMOUNT else formatCurrency(minorUnits, displaySettings)

    fun spoken(minorUnits: Long): String = hiddenWord ?: formatCurrency(minorUnits, displaySettings)

    fun share(ratio: Double): String = if (hiddenWord != null) HIDDEN_AMOUNT else formatReportPercentage(ratio)
}

/** One month at a time, newest first, with arrows to step through the card's months. */
@Composable
private fun CalendarMonths(
    months: List<CalendarMonth>,
    money: CalendarMoney,
) {
    var index by remember(months.size) { mutableIntStateOf(months.lastIndex) }
    val shown = index.coerceIn(0, months.lastIndex)
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (months.size > 1) {
            CalendarMonthStepper(monthName(months[shown].month), shown > 0, shown < months.lastIndex) { index = shown + it }
        }
        Crossfade(shown, animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.CROSSFADE_MILLIS)) { at ->
            CalendarMonthView(months[at.coerceAtMost(months.lastIndex)], money, showName = months.size == 1)
        }
    }
}

@Composable
private fun CalendarMonthStepper(
    title: String,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onStep: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TandemNavigationChevronButton(
            Lucide.ChevronLeft,
            stringResource(Res.string.date_picker_previous_month),
            enabled = hasPrevious,
        ) { onStep(-1) }
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.periodTitle,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        TandemNavigationChevronButton(
            Lucide.ChevronRight,
            stringResource(Res.string.date_picker_next_month),
            enabled = hasNext,
        ) { onStep(1) }
    }
}

/** A month's totals, its weeks with a bar pair per day, and the tapped day's money in and out. */
@Composable
private fun CalendarMonthView(
    month: CalendarMonth,
    money: CalendarMoney,
    showName: Boolean,
) {
    var selected by remember(month.month) { mutableStateOf<String?>(null) }
    var open by remember(month.month) { mutableStateOf(false) }
    val reveal = remember(month.month) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(month.month) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    val (year, number) = month.month.split('-').map(String::toInt)
    val cells = List<CalendarDay?>(leadingBlankDays(year, number)) { null } + month.days
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        CalendarMonthTotals(month, money, monthName(month.month).takeIf { showName })
        Row(Modifier.fillMaxWidth()) {
            weekdayHeaders().forEach {
                Text(
                    it,
                    Modifier.weight(1f),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.caption,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            cells.chunked(DAYS_PER_WEEK).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                    week.forEach { day ->
                        if (day == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            CalendarDayCell(day, open && day.date == selected, { reveal.value }, money) {
                                open = !open || day.date != selected
                                selected = day.date
                            }
                        }
                    }
                    repeat(DAYS_PER_WEEK - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        val day = month.days.firstOrNull { it.date == selected }
        AnimatedReveal(visible = open && day != null) {
            day?.let { CalendarDayDetail(it, money) }
        }
    }
}

@Composable
private fun CalendarMonthTotals(
    month: CalendarMonth,
    money: CalendarMoney,
    name: String?,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Text(
            name.orEmpty(),
            Modifier.weight(1f),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.Bold,
        )
        if (month.income != 0L) {
            CalendarTotal(
                Lucide.ArrowUp,
                stringResource(Res.string.reports_calendar_income),
                money.amount(month.income),
                tandemPalette.positive,
            )
        }
        if (month.expenses != 0L) {
            CalendarTotal(
                Lucide.ArrowDown,
                stringResource(Res.string.reports_calendar_expenses),
                money.amount(month.expenses),
                tandemPalette.negative,
            )
        }
    }
}

@Composable
private fun CalendarTotal(
    icon: ImageVector,
    label: String,
    amount: String,
    color: Color,
) {
    Row(
        Modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(TandemIconSize.small), tint = color)
        Text(amount, color = color, fontSize = TandemTypography.caption, style = tabularTextStyle)
    }
}

private fun monthName(month: String): String = dashboardMonthsLabel(month, month)

private val CALENDAR_SKELETON_HEIGHT = 240.dp
