@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.BalanceForecastCardData
import app.tandemforactual.data.store.BalanceForecastCards
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDashboardPage
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.CardResults
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.design.charts.ChartLine
import app.tandemforactual.ui.design.charts.LineSwatch
import app.tandemforactual.ui.design.charts.LinesChart
import app.tandemforactual.ui.design.charts.LinesChartStyle
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.reports_forecast_chart
import app.tandemforactual.ui.generated.resources.reports_forecast_count
import app.tandemforactual.ui.generated.resources.reports_forecast_count_filtered
import app.tandemforactual.ui.generated.resources.reports_forecast_empty
import app.tandemforactual.ui.generated.resources.reports_forecast_ending
import app.tandemforactual.ui.generated.resources.reports_forecast_filtered_none
import app.tandemforactual.ui.generated.resources.reports_forecast_from_today
import app.tandemforactual.ui.generated.resources.reports_forecast_line
import app.tandemforactual.ui.generated.resources.reports_forecast_low
import app.tandemforactual.ui.generated.resources.reports_forecast_no_data
import app.tandemforactual.ui.generated.resources.reports_forecast_none
import app.tandemforactual.ui.generated.resources.reports_forecast_range
import app.tandemforactual.ui.generated.resources.reports_forecast_tracking
import app.tandemforactual.ui.generated.resources.reports_forecast_unsupported
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Balance forecast cards worked out from this device's budget, again when its transactions, schedules, rules, payees,
 * accounts or categories change, and in a tracking budget when its plans change. A card forecasts from the budget's
 * plans only in a tracking budget, as in Actual.
 */
@Composable
internal fun rememberForecastCards(
    state: AppState,
    mobileSession: TandemMobileSession,
    pages: List<BudgetDashboardPage>?,
    budget: FormulaBudget?,
    release: ActualRelease,
): State<CardResults<BalanceForecastCardData>> {
    val schedules = mobileSession.scheduleRecords
    val rules = mobileSession.ruleRecords
    val tracking = state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
    val budgetId = state.selectedBudgetId
    val repository = mobileSession.repository
    val plans by remember(budgetId, repository, tracking) {
        repository?.takeIf { tracking }?.observeRecords(budgetId, BUDGET_MONTH_RECORD) ?: flowOf(emptyList<BudgetRecordEntity>())
    }.collectAsState(emptyList<BudgetRecordEntity>())
    val names = listOf(mobileSession.payeeRecords, mobileSession.accountRecords, mobileSession.categoryRecords)
    val forecast =
        remember(budgetId, release, tracking, schedules, rules, plans, names) {
            BalanceForecastCards(release, tracking, schedules.mapNotNull { it.recordBody() }, rules.mapNotNull { it.recordBody() })
        }
    return rememberDashboardCards(state, mobileSession, pages, budget, { it.balanceForecast }, forecast::card)
}

/**
 * A balance forecast card from Actual's dashboards: the balance it projects over its range, its last and lowest points,
 * or each named line it compares. Touching the chart shows that day's or month's balances.
 */
@Composable
internal fun BalanceForecastCardView(
    card: BudgetDashboardCard,
    result: BalanceForecastCardData?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title) {
        SectionCardBody {
            if (result == null) {
                ReportChartSkeleton(FORECAST_CHART_HEIGHT)
            } else {
                Text(forecastRangeLabel(result), color = tandemPalette.muted, fontSize = TandemTypography.label)
                ForecastBody(card, result, CrossoverMoney(displaySettings, hideAmounts))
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
private fun ForecastBody(
    card: BudgetDashboardCard,
    result: BalanceForecastCardData,
    money: CrossoverMoney,
) {
    val hideNames = money.hideAmounts && result.compared
    val lines = forecastChartLines(card, result, hideNames)
    val spoken = if (hideNames) result.lines.indices.map { forecastNumberedLine(it) } else lines.map { it.label }
    when {
        result.unsupported -> {
            InlineMessage(stringResource(Res.string.reports_forecast_unsupported), InlineMessageKind.INFO)
        }

        result.dates.isEmpty() -> {
            InlineMessage(stringResource(Res.string.reports_forecast_empty), InlineMessageKind.INFO)
        }

        else -> {
            if (result.compared) ForecastLineSummaries(result, lines, money) else ForecastSummary(result, money)
            ForecastChart(result, lines, spoken, money)
            if (!result.compared) InlineMessage(forecastCaption(result), InlineMessageKind.INFO)
        }
    }
}

@Composable
private fun ForecastSummary(
    result: BalanceForecastCardData,
    money: CrossoverMoney,
) {
    val line = result.lines.single()
    val ending = line.ending ?: return
    val palette = tandemPalette
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.reports_forecast_ending, money.amount(ending.balance)),
            color = if (ending.balance < 0L && !money.hideAmounts) palette.negative else palette.text,
            fontSize = TandemTypography.amount,
            fontWeight = FontWeight.Bold,
            style = tabularTextStyle,
        )
        Text(
            if (money.hideAmounts) HIDDEN_AMOUNT else forecastDateLabel(if (result.fromToday) result.end else ending.date, short = false),
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
        line.lowest?.takeIf { it.date != ending.date }?.let { lowest ->
            Text(
                stringResource(Res.string.reports_forecast_low, money.amount(lowest.balance)),
                color = palette.muted,
                fontSize = TandemTypography.label,
                style = tabularTextStyle,
            )
        }
    }
}

/** Each compared line's key and where it ends, as Actual lists them above the chart. */
@Composable
private fun ForecastLineSummaries(
    result: BalanceForecastCardData,
    lines: List<ChartLine>,
    money: CrossoverMoney,
) {
    val palette = tandemPalette
    val noData = stringResource(Res.string.reports_forecast_no_data)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        result.lines.zip(lines).forEach { (line, chart) ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                LineSwatch(chart)
                Text(chart.label, Modifier.weight(1f), color = palette.text, fontSize = TandemTypography.label)
                Text(
                    line.ending?.let { money.amount(it.balance) } ?: noData,
                    color = palette.text,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                    style = tabularTextStyle,
                )
            }
        }
    }
}

@Composable
private fun ForecastChart(
    result: BalanceForecastCardData,
    lines: List<ChartLine>,
    spoken: List<String>,
    money: CrossoverMoney,
) {
    val palette = tandemPalette
    var scrub by remember(result) { mutableStateOf<Int?>(null) }
    val hidden = stringResource(Res.string.privacy_amount_hidden)
    val dates = result.dates

    fun rows(
        index: Int,
        labels: List<String> = lines.map { it.label },
    ) = lines.mapIndexedNotNull { at, line -> line.values.getOrNull(index)?.let { labels[at] to it } }

    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        LinesChart(
            lines,
            stringResource(Res.string.reports_forecast_chart),
            height = FORECAST_CHART_HEIGHT,
            selected = scrub,
            marker = dates.indexOf(result.today).takeIf { it >= 0 },
            accessibilityPointDescription = { index ->
                val values =
                    rows(index, spoken).joinToString { (label, value) ->
                        "$label ${if (money.hideAmounts) hidden else money.amount(value)}"
                    }
                "${forecastDateLabel(dates[index], short = false)}: $values"
            },
            edgeLabels = forecastDateLabel(dates.first(), short = true) to forecastDateLabel(dates.last(), short = true),
            onScrub = { scrub = it },
            style = LinesChartStyle(zeroBased = result.zeroBased, legend = false, markerColor = palette.muted),
        )
        scrub?.takeIf { it in dates.indices }?.let { index ->
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                Text(
                    forecastDateLabel(dates[index], short = false),
                    color = palette.text,
                    fontSize = TandemTypography.label,
                    fontWeight = FontWeight.SemiBold,
                )
                rows(index).forEach { (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                        Text(label, Modifier.weight(1f), color = palette.muted, fontSize = TandemTypography.label)
                        Text(money.amount(value), color = palette.text, fontSize = TandemTypography.label, style = tabularTextStyle)
                    }
                }
            }
        }
    }
}

/**
 * The card's lines as Actual draws them: one line that turns red below zero, or up to four told apart by their dashes.
 * Compared lines' names are hidden with amounts, as Actual's privacy filter hides them.
 */
@Composable
private fun forecastChartLines(
    card: BudgetDashboardCard,
    result: BalanceForecastCardData,
    hideNames: Boolean,
): List<ChartLine> {
    val palette = tandemPalette
    val names =
        result.lines.mapIndexed { index, line ->
            if (hideNames) HIDDEN_AMOUNT else line.name.trim().ifEmpty { forecastNumberedLine(index) }
        }
    return remember(result, palette, names) {
        if (!result.compared) {
            listOf(ChartLine(card.title, result.lines.single().values, palette.accent, dashed = false, belowZero = palette.negative))
        } else {
            val colors = listOf(palette.accent, palette.syncing, palette.negative, palette.muted)
            result.lines.mapIndexed { index, line ->
                val style = index % SERIES_DASHES.size
                ChartLine(names[index], line.values, colors[style], dashed = style > 0, dashes = SERIES_DASHES[style])
            }
        }
    }
}

@Composable
private fun forecastNumberedLine(index: Int): String = stringResource(Res.string.reports_forecast_line, formatInteger(index + 1))

@Composable
private fun forecastCaption(result: BalanceForecastCardData): String {
    val count = result.scheduled
    return when {
        result.trackingBudget -> stringResource(Res.string.reports_forecast_tracking)
        count == 0 && result.filtered -> stringResource(Res.string.reports_forecast_filtered_none)
        count == 0 -> stringResource(Res.string.reports_forecast_none)
        result.filtered -> pluralStringResource(Res.plurals.reports_forecast_count_filtered, count, formatInteger(count))
        else -> pluralStringResource(Res.plurals.reports_forecast_count, count, formatInteger(count))
    }
}

@Composable
private fun forecastRangeLabel(result: BalanceForecastCardData): String =
    if (result.fromToday) {
        stringResource(
            Res.string.reports_forecast_from_today,
            forecastDateLabel(result.start, short = false),
            forecastDateLabel(result.end, short = false),
        )
    } else {
        stringResource(
            Res.string.reports_forecast_range,
            forecastDateLabel(result.start, short = true),
            forecastDateLabel(result.end, short = true),
        )
    }

/** A forecast day as the app writes dates, or a month (`yyyy-MM`) in full or short. */
internal fun forecastDateLabel(
    date: String,
    short: Boolean,
): String = if (date.length == MONTH_LENGTH) crossoverMonthLabel(date, short) else displayTransactionDate(date)

private val FORECAST_CHART_HEIGHT = 160.dp
private val SERIES_DASHES = listOf(emptyList(), listOf(8f, 4f), listOf(3f, 3f), listOf(10f, 3f, 2f, 3f))
