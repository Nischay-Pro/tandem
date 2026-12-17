@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReportResult
import app.tandemforactual.ui.core.MAX_REPORT_TABLE_ROWS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_chart
import app.tandemforactual.ui.generated.resources.reports_custom_showing_top
import app.tandemforactual.ui.generated.resources.reports_each_period_from
import app.tandemforactual.ui.generated.resources.reports_graph_bar_hint
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/**
 * Actual's bar graph, one bar per row from a shared zero line so money either way reads at a glance, grown in when it
 * appears. Each bar shows its figure when [labels] is on, and a tapped bar shows its own.
 */
@Composable
internal fun ReportBarGraph(
    state: AppState,
    report: CustomReport,
    series: List<ReportSeries>,
    labels: Boolean,
) {
    val palette = tandemPalette
    val shown = series.take(MAX_REPORT_TABLE_ROWS)
    val low = shown.minOfOrNull { it.plotted }?.coerceAtMost(0L) ?: 0L
    val high = shown.maxOfOrNull { it.plotted }?.coerceAtLeast(0L) ?: 0L
    val reveal = remember(series) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(series) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, TandemMotion.CHART_REVEAL_MILLIS)) }
    var picked by remember(series) { mutableStateOf<Int?>(null) }
    SectionCard(stringResource(Res.string.reports_chart), stringResource(Res.string.reports_graph_bar_hint)) {
        SectionCardBody {
            shown.forEachIndexed { index, item ->
                val amount = state.maskedCurrency(item.figure).takeIf { labels || picked == index }
                ReportBarRow(item, amount, low to high, { reveal.value }) { picked = index.takeUnless { it == picked } }
            }
            if (series.size > shown.size) {
                Text(
                    stringResource(Res.string.reports_custom_showing_top, shown.size, series.size),
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    }
}

@Composable
private fun ReportBarRow(
    item: ReportSeries,
    amount: String?,
    range: Pair<Long, Long>,
    reveal: () -> Float,
    onTap: () -> Unit,
) {
    val palette = tandemPalette
    val emphasis by animateFloatAsState(if (amount == null) 0f else 1f, tandemMotionSpec(tandemReduceMotion, TandemMotion.REVEAL_MILLIS))
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.name,
                Modifier.weight(1f).padding(end = TandemSpacing.small),
                color = palette.text,
                fontSize = TandemTypography.compactBody,
            )
            amount?.let {
                Text(
                    it,
                    color = palette.text,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                    style = tabularTextStyle,
                )
            }
        }
        Canvas(Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
            val (low, high) = range
            val span = (high - low).coerceAtLeast(1L).toFloat()
            val zeroX = size.width * -low / span
            val length = size.width * abs(item.plotted) / span * reveal()
            val left = if (item.plotted < 0) zeroX - length else zeroX
            val radius = CornerRadius(size.height / 2f)
            drawRoundRect(palette.border.copy(alpha = TRACK_ALPHA), Offset.Zero, size, radius)
            drawRoundRect(
                item.color.copy(alpha = REST_ALPHA + (1f - REST_ALPHA) * emphasis),
                Offset(left, 0f),
                Size(length.coerceAtLeast(MIN_BAR.toPx()), size.height),
                radius,
            )
        }
    }
}

/**
 * Actual's area graph: the report's figure in each interval, money out below zero, with the highest and lowest labelled
 * when [labels] is on. Touching it reads any interval.
 */
@Composable
internal fun ReportAreaGraph(
    state: AppState,
    report: CustomReport,
    result: CustomReportResult,
    intervals: List<String>,
    labels: Boolean,
) {
    if (intervals.isEmpty()) return
    val values = result.intervalTotals
    var scrub by remember(values) { mutableStateOf<Int?>(null) }
    val description =
        stringResource(Res.string.reports_each_period_from, stringResource(report.balanceType.label), formatLiveDate(result.from))
    val reading = scrub?.let { "${intervals[it]} · ${state.maskedCurrency(values[it])}" }
    SectionCard(stringResource(Res.string.reports_chart), reading, animateDetail = true) {
        SectionCardBody {
            AreaChart(
                values,
                description,
                height = AREA_HEIGHT,
                selected = scrub,
                accessibilityPointDescription = { "${intervals[it]}, ${state.maskedCurrency(values[it])}" },
                valueLabel = if (labels) state::maskedCurrency else null,
                edgeLabels = intervals.first() to intervals.last(),
                onScrub = { scrub = it },
            )
        }
    }
}

private val BAR_HEIGHT = 10.dp
private val MIN_BAR = 2.dp
private val AREA_HEIGHT = 200.dp
private const val TRACK_ALPHA = 0.35f
private const val REST_ALPHA = 0.85f
