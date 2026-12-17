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
import app.tandemforactual.data.store.MonteCarloBand
import app.tandemforactual.data.store.MonteCarloCardData
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.formatReportPercentage
import app.tandemforactual.ui.design.charts.BandChart
import app.tandemforactual.ui.design.charts.BandChartLegend
import app.tandemforactual.ui.design.charts.ChartBand
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_age
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_best
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_bottom_quartile
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_chart
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_median
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_middle_eighty
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_middle_half
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_missing_rates
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_start_age
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_success_to_age
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_top_quartile
import app.tandemforactual.ui.generated.resources.reports_monte_carlo_worst
import org.jetbrains.compose.resources.stringResource

/**
 * A Monte Carlo card from Actual's dashboards: the share of simulated runs whose money lasts to the plan's last age, and
 * the spread of savings by age. Touching the chart shows that age's spread. While amounts are hidden the share and the
 * savings are hidden too, as Actual hides them.
 */
@Composable
internal fun MonteCarloCardView(
    card: BudgetDashboardCard,
    result: MonteCarloCardData?,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title) {
        SectionCardBody {
            if (result == null) {
                ReportChartSkeleton(MONTE_CARLO_CHART_HEIGHT)
            } else {
                MonteCarloSuccess(result, hideAmounts)
                MonteCarloChart(result, CrossoverMoney(displaySettings, hideAmounts))
                if (result.missingRates.isNotEmpty()) {
                    InlineMessage(
                        stringResource(Res.string.reports_monte_carlo_missing_rates, result.missingRates.sorted().joinToString()),
                        InlineMessageKind.INFO,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonteCarloSuccess(
    result: MonteCarloCardData,
    hideAmounts: Boolean,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        PrivacyAmountText(
            text = monteCarloSuccessText(result.successPermille),
            privacyModeEnabled = hideAmounts,
            modifier = Modifier.fillMaxWidth(),
            fontSize = TandemTypography.amount,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.reports_monte_carlo_success_to_age, monteCarloAgeText(result.endAge)),
            Modifier.fillMaxWidth(),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun MonteCarloChart(
    result: MonteCarloCardData,
    money: CrossoverMoney,
) {
    var scrub by remember(result) { mutableStateOf<Int?>(null) }
    val bands = result.bands
    val chartBands = remember(bands) { monteCarloChartBands(bands) }
    val median = remember(bands) { bands.map { it.p50 } }
    val labels =
        MonteCarloLabels(
            best = stringResource(Res.string.reports_monte_carlo_best),
            topQuartile = stringResource(Res.string.reports_monte_carlo_top_quartile),
            median = stringResource(Res.string.reports_monte_carlo_median),
            bottomQuartile = stringResource(Res.string.reports_monte_carlo_bottom_quartile),
            worst = stringResource(Res.string.reports_monte_carlo_worst),
        )
    val titles = bands.map { monteCarloPointTitle(it, result.startAge) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        BandChart(
            median,
            chartBands,
            stringResource(Res.string.reports_monte_carlo_chart),
            height = MONTE_CARLO_CHART_HEIGHT,
            selected = scrub,
            accessibilityPointDescription = { index ->
                val band = bands[index]
                "${titles[index]}: ${monteCarloRows(band, labels).joinToString { (label, value) -> "$label ${money.amount(value)}" }}"
            },
            edgeLabels = monteCarloAgeLabel(result.startAge) to monteCarloAgeLabel(result.endAge),
            onScrub = { scrub = it },
        )
        BandChartLegend(
            labels.median,
            listOf(
                stringResource(Res.string.reports_monte_carlo_middle_eighty),
                stringResource(Res.string.reports_monte_carlo_middle_half),
            ),
        )
        scrub?.takeIf { it in bands.indices }?.let { MonteCarloBandDetail(titles[it], monteCarloRows(bands[it], labels), money) }
    }
}

/** The middle 80% of runs, then the middle half, shaded around the median. */
private fun monteCarloChartBands(bands: List<MonteCarloBand>) =
    listOf(ChartBand(bands.map { it.p10 }, bands.map { it.p90 }), ChartBand(bands.map { it.p25 }, bands.map { it.p75 }))

/** The names of a year's spread, read once per card, as Actual's tooltip names them. */
internal data class MonteCarloLabels(
    val best: String,
    val topQuartile: String,
    val median: String,
    val bottomQuartile: String,
    val worst: String,
)

/** A year's spread from the best runs to the worst, as Actual's tooltip lists it. */
internal fun monteCarloRows(
    band: MonteCarloBand,
    labels: MonteCarloLabels,
): List<Pair<String, Long>> =
    listOf(
        labels.best to band.p90,
        labels.topQuartile to band.p75,
        labels.median to band.p50,
        labels.bottomQuartile to band.p25,
        labels.worst to band.p10,
    )

/** A point on the chart titled as Actual's tooltip titles it: the start at the current age, then each age after it. */
@Composable
private fun monteCarloPointTitle(
    band: MonteCarloBand,
    startAge: Double,
): String =
    if (band.year == 0) {
        stringResource(Res.string.reports_monte_carlo_start_age, monteCarloAgeText(startAge))
    } else {
        monteCarloAgeLabel(startAge + band.year)
    }

@Composable
private fun monteCarloAgeLabel(age: Double): String = stringResource(Res.string.reports_monte_carlo_age, monteCarloAgeText(age))

/** The success rate to one decimal place, from the tenths of a percent Actual rounds it to. */
internal fun monteCarloSuccessText(permille: Long): String = formatReportPercentage(permille / PERMILLE)

/** An age as Actual writes it: whole ages without decimals, others to a tenth of a year. */
internal fun monteCarloAgeText(age: Double): String {
    val tenths = jsMathRound(age * AGE_TENTHS).toLong()
    return if (tenths % AGE_TENTHS == 0L) formatInteger(tenths / AGE_TENTHS) else (tenths / AGE_TENTHS.toDouble()).toString()
}

@Composable
private fun MonteCarloBandDetail(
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

private const val PERMILLE = 1000.0
private const val AGE_TENTHS = 10L
private val MONTE_CARLO_CHART_HEIGHT = 160.dp
