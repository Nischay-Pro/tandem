@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.format.formatCompactReportCurrency
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.inputs.wheelScrollsHorizontally
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_assets_amount
import app.tandemforactual.ui.generated.resources.reports_debts_amount
import app.tandemforactual.ui.generated.resources.reports_view_category_activity
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TrendingUp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReportSummary(
    kind: ReportKind,
    data: ReportDataBundle,
    compact: Boolean,
    selectedNetWorthIndex: Int? = null,
) {
    if (kind == ReportKind.NET_WORTH) {
        val point = selectedNetWorthIndex?.let(data.netWorth::getOrNull) ?: data.netWorth.lastOrNull() ?: return
        val assets = point.allAccountsAssetsMinor
        val debts = point.allAccountsDebtsMinor
        val netWorth = assets - debts
        Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(
                amountAnnotatedString(
                    data.money(netWorth),
                    data.displaySettings?.currencyFractionDigits ?: 2,
                ),
                color = netAmountColor(netWorth),
                fontSize = if (compact) TandemTypography.amount else TandemTypography.amountField,
                fontWeight = FontWeight.Bold,
                style = tabularTextStyle,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Icon(
                    Lucide.TrendingUp,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = tandemPalette.positive,
                )
                Text(
                    amountAnnotatedString(
                        stringResource(Res.string.reports_assets_amount, data.money(assets)),
                        data.displaySettings?.currencyFractionDigits ?: 2,
                    ),
                    style = tabularTextStyle,
                    color = tandemPalette.positive,
                    fontSize = TandemTypography.caption,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Icon(
                    Lucide.CreditCard,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = tandemPalette.negative,
                )
                Text(
                    amountAnnotatedString(
                        stringResource(Res.string.reports_debts_amount, data.money(debts)),
                        data.displaySettings?.currencyFractionDigits ?: 2,
                    ),
                    style = tabularTextStyle,
                    color = tandemPalette.negative,
                    fontSize = TandemTypography.caption,
                )
            }
        }
    } else {
        Text(
            amountAnnotatedString(reportSummary(kind, data).resolve(), data.displaySettings?.currencyFractionDigits ?: 2),
            style = tabularTextStyle,
            color = reportSummaryColor(kind, data),
            fontSize = if (compact) TandemTypography.body else TandemTypography.action,
            lineHeight = if (compact) TandemTypography.bodyLineHeight else TandemTypography.actionLineHeight,
            fontWeight = if (compact) FontWeight.Normal else FontWeight.Medium,
        )
    }
}

@Composable
internal fun ReportChart(
    kind: ReportKind,
    data: ReportDataBundle,
    height: Dp,
    compact: Boolean,
    drillDown: ReportDrillDownTarget,
    onNetWorthSelectionChange: (Int?) -> Unit = {},
) {
    when (kind) {
        ReportKind.SPENDING_OVER_TIME, ReportKind.INCOME_AND_SPENDING, ReportKind.NET_WORTH -> {
            TimeSeriesReportChart(kind, data, height, drillDown, onNetWorthSelectionChange)
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            BudgetedSpentChart(data, if (compact) 5 else null) { categoryId, category ->
                drillDown.openActivity(categoryId, category, drillDown.window)
            }
        }

        ReportKind.SPENDING_BY_CATEGORY -> {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                ReportCanvas(kind, data, Modifier.fillMaxWidth().height(height), drillDown = drillDown)
                if (!compact) CategoryRingLegend(data.categories, drillDown)
            }
        }
    }
}

/** Names each slice of the category ring with its colour and share; a named slice opens its transactions. */
@Composable
private fun CategoryRingLegend(
    categories: List<CategorySpendingPoint>,
    drillDown: ReportDrillDownTarget,
) {
    val points = remember(categories) { categoryChartPoints(categories) }
    if (points.isEmpty()) return
    val total = points.sumOf(CategorySpendingPoint::spendingMinor)
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        points.withIndex().chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large),
            ) {
                pair.forEach { (index, point) ->
                    val isOther = point.categoryId == OTHER_CATEGORY_CHART_ID
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = MIN_TOUCH_TARGET)
                            .clip(RoundedCornerShape(TandemShapes.control))
                            .clickable(
                                enabled = !isOther,
                                role = Role.Button,
                                onClickLabel = stringResource(Res.string.reports_view_category_activity, point.category),
                            ) { drillDown.openActivity(point.categoryId, point.category, drillDown.window) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
                        ) {
                            Box(
                                Modifier
                                    .size(10.dp)
                                    .background(categorySliceColor(index, isOther, palette), CircleShape),
                            )
                            Text(
                                point.category,
                                Modifier.weight(1f),
                                color = palette.text,
                                fontSize = TandemTypography.caption,
                            )
                            Text(
                                categoryPercentage(point.spendingMinor, total),
                                color = palette.muted,
                                fontSize = TandemTypography.caption,
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun TimeSeriesReportChart(
    kind: ReportKind,
    data: ReportDataBundle,
    height: Dp,
    drillDown: ReportDrillDownTarget? = null,
    onNetWorthSelectionChange: (Int?) -> Unit = {},
) {
    val monthly = monthlyPoints(kind, data)
    val monthIds = if (kind == ReportKind.NET_WORTH) data.netWorth.map(NetWorthPoint::monthId) else monthly.map(MonthlyMoneyPoint::monthId)
    val axisValues = reportChartAxisValues(kind, data)
    val selectionCallback by rememberUpdatedState(onNetWorthSelectionChange)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.Top,
    ) {
        ReportYAxis(
            axisValues.map { reportAxisValue(it, data) },
            Modifier.height(height),
        )
        BoxWithConstraints(Modifier.weight(1f)) {
            val viewportWidth = maxOf(1.dp, maxWidth)
            val slotWidth = viewportWidth / reportVisibleMonths(viewportWidth)
            val chartWidth = maxOf(viewportWidth, slotWidth * monthIds.size.coerceAtLeast(1))
            val viewportWidthPx = with(LocalDensity.current) { viewportWidth.toPx() }
            val scrollState = rememberScrollState()
            LaunchedEffect(monthIds, chartWidth) {
                withFrameNanos { }
                scrollState.scrollTo(scrollState.maxValue)
            }
            LaunchedEffect(scrollState) {
                snapshotFlow { scrollState.value }.drop(1).collect { selectionCallback(null) }
            }
            Column(Modifier.wheelScrollsHorizontally(scrollState, tandemReduceMotion).horizontalScroll(scrollState)) {
                ReportCanvas(
                    kind,
                    data,
                    modifier = Modifier.width(chartWidth).height(height),
                    showMonthlyGuides = true,
                    axisValues = axisValues,
                    drillDown = drillDown,
                    onNetWorthSelectionChange = onNetWorthSelectionChange,
                    calloutViewportStart = { scrollState.value.toFloat() },
                    calloutViewportWidthPx = viewportWidthPx,
                    holdToScrub = chartWidth > viewportWidth,
                )
                ReportMonthAxis(monthIds, chartWidth, chartWidth / monthIds.size.coerceAtLeast(1))
            }
        }
    }
}

/** Value labels for the chart's gridlines, each centred on its line and as wide as the widest label needs. */
@Composable
internal fun ReportYAxis(
    labels: List<String>,
    modifier: Modifier,
) {
    Layout(
        content = {
            labels.forEach { label ->
                Text(
                    label,
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.caption,
                    style = tabularTextStyle,
                )
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val labelConstraints =
            Constraints(maxWidth = if (constraints.hasBoundedWidth) (constraints.maxWidth * 0.4f).toInt() else Constraints.Infinity)
        val placeables = measurables.map { it.measure(labelConstraints) }
        val width = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = constraints.maxHeight
        val inset = ReportChartInset.toPx()
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val top = reportAxisLabelTop(index, placeables.size, height.toFloat(), inset, placeable.height.toFloat())
                placeable.placeRelative(width - placeable.width, top.roundToInt())
            }
        }
    }
}

/** A gridline's value in short form ($2.5K), masked while Hide amounts is on. */
internal fun reportAxisValue(
    amountMinor: Long,
    data: ReportDataBundle,
): String = if (data.hideAmounts) HIDDEN_AMOUNT else formatCompactReportCurrency(amountMinor, data.displaySettings)

internal fun reportChartAxisValues(
    kind: ReportKind,
    data: ReportDataBundle,
): List<Long> {
    if (kind == ReportKind.NET_WORTH) {
        val values = data.netWorth.map(NetWorthPoint::allAccountsMinor)
        if (values.isEmpty()) return listOf(0L, 0L, 0L, 0L, 0L)
        val (minimum, maximum) = netWorthValueRange(values)
        return roundedReportAxisValues(minimum, maximum)
    }
    val values =
        monthlyPoints(kind, data).map { point ->
            if (kind == ReportKind.SPENDING_OVER_TIME) point.spendingMinor else maxOf(point.incomeMinor, point.spendingMinor)
        }
    val maximum = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    return roundedReportAxisValues(0.0, maximum.toDouble())
}

internal fun netWorthValueRange(values: List<Long>): Pair<Double, Double> {
    val observedMin = (values.minOrNull() ?: 0L).toDouble()
    val observedMax = (values.maxOrNull() ?: 0L).toDouble()
    val observedSpread = observedMax - observedMin
    val padding = if (observedSpread == 0.0) maxOf(abs(observedMin) * 0.05, 1.0) else maxOf(observedSpread * 0.08, 1.0)
    return (observedMin - padding) to (observedMax + padding)
}

@Composable
internal fun ReportMonthAxis(
    monthIds: List<String>,
    width: Dp,
    slotWidth: Dp,
) {
    val currentMonthId = monthIdOf(platformTodayIsoDate())
    Row(Modifier.width(width), verticalAlignment = Alignment.CenterVertically) {
        monthIds.forEachIndexed { index, monthId ->
            val isCurrentMonth = monthId == currentMonthId
            Text(
                reportMonthAxisLabel(monthId, withYear = index == 0).resolve(),
                modifier = Modifier.width(slotWidth),
                color = if (isCurrentMonth) tandemPalette.accent else tandemPalette.muted,
                fontSize = TandemTypography.caption,
                fontWeight = if (isCurrentMonth) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            )
        }
    }
}

internal fun roundedReportAxisValues(
    minimum: Double,
    maximum: Double,
    intervalCount: Int = 4,
): List<Long> {
    require(intervalCount > 0)
    val low = minOf(minimum, maximum)
    val high = maxOf(minimum, maximum)
    if (low == 0.0 && high == 0.0) return List(intervalCount + 1) { 0L }

    val rawStep = ((high - low) / intervalCount).coerceAtLeast(1.0)
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val normalizedStep = rawStep / magnitude
    val roundedStep =
        when {
            normalizedStep <= 1.0 -> 1.0
            normalizedStep <= 2.0 -> 2.0
            normalizedStep <= 2.5 -> 2.5
            normalizedStep <= 5.0 -> 5.0
            else -> 10.0
        } * magnitude
    val step = roundedStep.coerceAtLeast(1.0)
    val first = floor(low / step) * step
    val last = ceil(high / step) * step
    val tickCount = ((last - first) / step).toInt() + 1
    return (0 until tickCount).map { index -> (last - index * step).toLong() }
}
