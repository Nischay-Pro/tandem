@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.jsMathRound
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.CrossoverCardData
import app.tandemforactual.data.store.CrossoverPoint
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.design.charts.ChartLine
import app.tandemforactual.ui.design.charts.LinesChart
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.NoteText
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.reports_crossover_chart
import app.tandemforactual.ui.generated.resources.reports_crossover_expenses
import app.tandemforactual.ui.generated.resources.reports_crossover_income
import app.tandemforactual.ui.generated.resources.reports_crossover_life_savings
import app.tandemforactual.ui.generated.resources.reports_crossover_not_available
import app.tandemforactual.ui.generated.resources.reports_crossover_projected
import app.tandemforactual.ui.generated.resources.reports_crossover_target
import app.tandemforactual.ui.generated.resources.reports_crossover_years
import app.tandemforactual.ui.generated.resources.reports_crossover_years_to_retire
import app.tandemforactual.ui.generated.resources.reports_no_period_data
import org.jetbrains.compose.resources.stringResource

/**
 * A crossover card from Actual's dashboards: the years until investment income covers expenses, and the lines that meet
 * there. Touching the chart shows that month's figures. While amounts are hidden, the years are hidden too, as Actual hides them.
 */
@Composable
internal fun CrossoverCardView(
    card: BudgetDashboardCard,
    result: CrossoverCardData?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title) {
        SectionCardBody {
            if (result == null) {
                ReportChartSkeleton(CROSSOVER_CHART_HEIGHT)
            } else {
                CrossoverYears(result.yearsToRetire, displaySettings, hideAmounts)
                if (result.points.isEmpty()) {
                    NoteText(stringResource(Res.string.reports_no_period_data))
                } else {
                    CrossoverChart(result, CrossoverMoney(displaySettings, hideAmounts))
                }
                if (result.missingRates.isNotEmpty()) {
                    InlineMessage(
                        stringResource(Res.string.accounts_net_worth_missing_rates, result.missingRates.sorted().joinToString()),
                        InlineMessageKind.INFO,
                    )
                }
            }
        }
    }
}

@Composable
private fun CrossoverYears(
    years: Double?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        PrivacyAmountText(
            text = crossoverYearsText(years, displaySettings),
            privacyModeEnabled = hideAmounts,
            modifier = Modifier.fillMaxWidth(),
            fontSize = TandemTypography.amount,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.reports_crossover_years_to_retire),
            Modifier.fillMaxWidth(),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
            textAlign = TextAlign.Center,
        )
    }
}

/** The years to the crossover to two decimal places, as Actual writes them, or "N/A" when there's no crossover. */
@Composable
internal fun crossoverYearsText(
    years: Double?,
    displaySettings: BudgetDisplaySettings?,
): String {
    if (years == null) return stringResource(Res.string.reports_crossover_not_available)
    val hundredths = jsMathRound(years * STORED_MINOR_UNITS_PER_UNIT).toLong()
    return stringResource(
        Res.string.reports_crossover_years,
        formatAmount(hundredths, displaySettings?.copy(currencyFractionDigits = STORED_AMOUNT_DIGITS)),
    )
}

/** How the card writes amounts: in the budget's currency, or hidden in privacy mode. */
internal class CrossoverMoney(
    private val displaySettings: BudgetDisplaySettings?,
    val hideAmounts: Boolean,
) {
    fun amount(minorUnits: Long): String = if (hideAmounts) HIDDEN_AMOUNT else formatCurrency(minorUnits, displaySettings)
}

@Composable
private fun CrossoverChart(
    result: CrossoverCardData,
    money: CrossoverMoney,
) {
    val palette = tandemPalette
    var scrub by remember(result) { mutableStateOf<Int?>(null) }
    val incomeLabel = stringResource(Res.string.reports_crossover_income)
    val expensesLabel = stringResource(Res.string.reports_crossover_expenses)
    val targetLabel = stringResource(Res.string.reports_crossover_target)
    val savingsLabel = stringResource(Res.string.reports_crossover_life_savings)
    val labels = CrossoverLabels(incomeLabel, expensesLabel, targetLabel, savingsLabel)
    val lines =
        remember(result, palette, labels) {
            listOf(
                ChartLine(incomeLabel, result.points.map { it.investmentIncome }, palette.positive, dashed = false),
                ChartLine(expensesLabel, result.points.map { it.expenses }, palette.negative, dashed = false),
                ChartLine(targetLabel, result.points.map { it.adjustedExpenses }, palette.negative, dashed = true),
            )
        }
    val hidden = stringResource(Res.string.privacy_amount_hidden)
    val projected = stringResource(Res.string.reports_crossover_projected)
    val points = result.points
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        LinesChart(
            lines,
            stringResource(Res.string.reports_crossover_chart),
            height = CROSSOVER_CHART_HEIGHT,
            selected = scrub,
            marker = result.crossoverMonth?.let { month -> points.indexOfFirst { it.month == month } },
            accessibilityPointDescription = { index ->
                val point = points[index]
                val rows =
                    crossoverRows(point, labels).joinToString { (label, value) ->
                        "$label ${if (money.hideAmounts) hidden else money.amount(value)}"
                    }
                "${crossoverPointTitle(point, projected)}: $rows"
            },
            edgeLabels = crossoverMonthLabel(points.first().month, short = true) to crossoverMonthLabel(points.last().month, short = true),
            onScrub = { scrub = it },
        )
        scrub?.let(points::getOrNull)?.let { CrossoverPointDetail(crossoverPointTitle(it, projected), crossoverRows(it, labels), money) }
    }
}

/** The line names, read once per card. */
internal data class CrossoverLabels(
    val income: String,
    val expenses: String,
    val target: String,
    val savings: String,
)

/** A month's figures as Actual's tooltip lists them: income, expenses, the target where projected, and savings. */
internal fun crossoverRows(
    point: CrossoverPoint,
    labels: CrossoverLabels,
): List<Pair<String, Long>> =
    listOfNotNull(
        labels.income to point.investmentIncome,
        labels.expenses to point.expenses,
        point.adjustedExpenses?.let { labels.target to it },
        labels.savings to point.nestEgg,
    )

/** A chart month in full, marked as Actual marks the months it projects. */
internal fun crossoverPointTitle(
    point: CrossoverPoint,
    projected: String,
): String = crossoverMonthLabel(point.month, short = false).let { if (point.projected) "$it $projected" else it }

@Composable
private fun CrossoverPointDetail(
    title: String,
    rows: List<Pair<String, Long>>,
    money: CrossoverMoney,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(title, color = palette.text, fontSize = TandemTypography.label, fontWeight = FontWeight.SemiBold)
        rows.forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                Text(label, Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.label)
                Text(money.amount(value), color = palette.text, fontSize = TandemTypography.label, style = tabularTextStyle)
            }
        }
    }
}

/** A chart month (`yyyy-MM`) in full or short, as written under the chart and in the touched month's figures. */
internal fun crossoverMonthLabel(
    month: String,
    short: Boolean,
): String {
    val parsed = parseReportMonth(month) ?: return month
    return if (short) formatShortMonth(parsed.year, parsed.month) else formatMonth(parsed.year, parsed.month)
}

private val CROSSOVER_CHART_HEIGHT = 160.dp
