@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.AgeOfMoneyCardData
import app.tandemforactual.data.store.AgeOfMoneyCardPoint
import app.tandemforactual.data.store.AgeOfMoneyTrend
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.parseReportMonth
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_net_worth_missing_rates
import app.tandemforactual.ui.generated.resources.insights_days
import app.tandemforactual.ui.generated.resources.money_flow_card_unsupported
import app.tandemforactual.ui.generated.resources.privacy_amount_hidden
import app.tandemforactual.ui.generated.resources.reports_age_of_money_card_trend
import app.tandemforactual.ui.generated.resources.reports_age_of_money_declining
import app.tandemforactual.ui.generated.resources.reports_age_of_money_improving
import app.tandemforactual.ui.generated.resources.reports_age_of_money_incomplete
import app.tandemforactual.ui.generated.resources.reports_age_of_money_not_enough_detail
import app.tandemforactual.ui.generated.resources.reports_age_of_money_stable
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** An Age of Money card from Actual's dashboards: today's age, which way it's heading, and its line over the card's period. */
@Composable
internal fun DashboardAgeOfMoneyView(
    card: BudgetDashboardCard,
    result: AgeOfMoneyCardData?,
    hideAmounts: Boolean,
) {
    SectionCard(card.title, result?.let { dashboardMonthsLabel(it.startMonth, it.endMonth) }) {
        SectionCardBody {
            val points = result?.points
            val days = result?.days
            when {
                result == null -> {
                    ReportChartSkeleton(AGE_TREND_HEIGHT)
                }

                points == null -> {
                    InlineMessage(stringResource(Res.string.money_flow_card_unsupported), InlineMessageKind.INFO)
                }

                days == null -> {
                    InlineMessage(stringResource(Res.string.reports_age_of_money_not_enough_detail), InlineMessageKind.INFO)
                }

                else -> {
                    AgeOfMoneyCardContent(result, days, points, hideAmounts)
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

/**
 * The age in days, coloured as Actual colours it, and the line; touching the line shows that period's age instead. While
 * amounts are hidden, the ages are hidden too, as Actual's privacy filter hides them.
 */
@Composable
private fun AgeOfMoneyCardContent(
    result: AgeOfMoneyCardData,
    days: Int,
    points: List<AgeOfMoneyCardPoint>,
    hideAmounts: Boolean,
) {
    val palette = tandemPalette
    var scrub by remember(points) { mutableStateOf<Int?>(null) }
    val touched = scrub?.let(points::getOrNull)
    val shown = touched?.days ?: days
    val hidden = stringResource(Res.string.privacy_amount_hidden)
    val pointDays = points.map { if (hideAmounts) hidden else pluralStringResource(Res.plurals.insights_days, it.days, it.days) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(
            if (hideAmounts) HIDDEN_AMOUNT else pluralStringResource(Res.plurals.insights_days, shown, shown),
            color = ageOfMoneyColor(shown, palette),
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.SemiBold,
        )
        if (touched == null) {
            AgeOfMoneyTrendRow(result.trend)
        } else {
            Text(ageOfMoneyPeriod(touched.period, short = false), color = palette.muted, fontSize = TandemTypography.label)
        }
        if (result.incomplete) {
            InlineMessage(stringResource(Res.string.reports_age_of_money_incomplete), InlineMessageKind.INFO)
        }
        if (points.size > 1) {
            AreaChart(
                points.map { it.days.toLong() },
                stringResource(Res.string.reports_age_of_money_card_trend),
                height = AGE_TREND_HEIGHT,
                selected = scrub,
                accessibilityPointDescription = { index ->
                    "${ageOfMoneyPeriod(points[index].period, short = false)}, ${pointDays[index]}"
                },
                edgeLabels = ageOfMoneyPeriod(points.first().period, short = true) to ageOfMoneyPeriod(points.last().period, short = true),
                onScrub = { scrub = it },
            )
        }
    }
}

@Composable
private fun AgeOfMoneyTrendRow(trend: AgeOfMoneyTrend) {
    val (icon, word) = ageOfMoneyTrendLabel(trend)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.small), tint = tandemPalette.muted)
        Text(stringResource(word), color = tandemPalette.muted, fontSize = TandemTypography.label)
    }
}

/** Actual's colours for the age: 30 days or more is healthy, 14 or more is getting there, and less needs work. */
internal fun ageOfMoneyColor(
    days: Int,
    palette: TandemPalette,
): Color =
    when {
        days >= HEALTHY_DAYS -> palette.positive
        days >= GETTING_THERE_DAYS -> palette.warning
        else -> palette.negative
    }

internal fun ageOfMoneyTrendLabel(trend: AgeOfMoneyTrend): Pair<ImageVector, StringResource> =
    when (trend) {
        AgeOfMoneyTrend.UP -> Lucide.ArrowUp to Res.string.reports_age_of_money_improving
        AgeOfMoneyTrend.DOWN -> Lucide.ArrowDown to Res.string.reports_age_of_money_declining
        AgeOfMoneyTrend.STABLE -> Lucide.ArrowRight to Res.string.reports_age_of_money_stable
    }

/** A point's period: its month for a monthly line, else the day its day or week starts on. */
internal fun ageOfMoneyPeriod(
    period: String,
    short: Boolean,
): String {
    val month = parseReportMonth(period) ?: return displayTransactionDate(period)
    return if (short) formatShortMonth(month.year, month.month) else formatMonth(month.year, month.month)
}

private val AGE_TREND_HEIGHT = 140.dp
private const val HEALTHY_DAYS = 30
private const val GETTING_THERE_DAYS = 14
