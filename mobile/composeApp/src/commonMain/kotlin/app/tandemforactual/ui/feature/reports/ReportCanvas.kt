@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.charts.ChartScrubEnd
import app.tandemforactual.ui.design.charts.chartScrubbing
import app.tandemforactual.ui.design.feedback.HapticEvent
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.report_view_transactions
import app.tandemforactual.ui.generated.resources.reports_selected_amount
import app.tandemforactual.ui.generated.resources.reports_selected_income
import app.tandemforactual.ui.generated.resources.reports_selected_net_worth
import app.tandemforactual.ui.generated.resources.reports_selected_spending
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReportCanvas(
    kind: ReportKind,
    data: ReportDataBundle,
    modifier: Modifier,
    showMonthlyGuides: Boolean = false,
    axisValues: List<Long>? = null,
    drillDown: ReportDrillDownTarget? = null,
    onNetWorthSelectionChange: (Int?) -> Unit = {},
    calloutViewportStart: () -> Float = { 0f },
    calloutViewportWidthPx: Float? = null,
    holdToScrub: Boolean = false,
) {
    val monthly = monthlyPoints(kind, data)
    val chartCategories = remember(data.categories) { categoryChartPoints(data.categories) }
    var selection by remember(kind, monthly, chartCategories, data.netWorth) {
        mutableStateOf<ReportChartSelection?>(null)
    }
    val selectionCallback by rememberUpdatedState(onNetWorthSelectionChange)
    val viewportStart by rememberUpdatedState(calloutViewportStart)
    LaunchedEffect(kind, monthly, chartCategories, data.netWorth) { snapshotFlow { viewportStart() }.drop(1).collect { selection = null } }
    val selectedCategory = selection?.takeIf { kind == ReportKind.SPENDING_BY_CATEGORY }?.let { chartCategories.getOrNull(it.index) }
    val callout = reportCallout(kind, selection, selectedCategory, monthly, chartCategories, data)
    val viewTransactions =
        drillDown?.let { target ->
            reportDrillDown(kind, selection, chartCategories, monthly, target.window)?.let { drill -> { target.open(drill) } }
        }
    val description = reportChartDescription(kind, data)
    val accessibilityPointCount = reportAccessibilityPointCount(kind, chartCategories, monthly, data.netWorth)
    val lastAccessibilityPosition = accessibilityPointCount - 1
    val accessibilityPosition =
        (selection?.let { reportAccessibilityPosition(kind, it) } ?: lastAccessibilityPosition)
            .coerceIn(0, lastAccessibilityPosition.coerceAtLeast(0))
    val selectedAccessibilityDescription =
        reportSelectedAccessibilityDescription(kind, accessibilityPosition, chartCategories, monthly, data)
    val selectAccessibilityPoint: (Int) -> Unit = { position ->
        reportAccessibilitySelection(kind, position, chartCategories, monthly, data.netWorth)?.let { nextSelection ->
            selection = nextSelection
            if (kind == ReportKind.NET_WORTH) selectionCallback(nextSelection.index)
        }
    }
    var chartSize by remember { mutableStateOf(IntSize.Zero) }
    var calloutSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val gap = with(density) { 8.dp.toPx() }
    val chartWidth = chartSize.width.toFloat()
    val chartHeight = chartSize.height.toFloat()
    val calloutOffset: (() -> IntOffset)? =
        selection
            ?.takeIf { selectedCategory == null }
            ?.let { reportSelectionAnchor(kind, it, monthly, data.netWorth, axisValues, chartWidth, chartHeight, gap, density.density) }
            ?.let { anchor -> { reportCalloutOffset(anchor, chartSize, calloutSize, gap, viewportStart(), calloutViewportWidthPx) } }
    ReportCanvasContent(
        modifier = modifier,
        kind = kind,
        data = data,
        monthly = monthly,
        chartCategories = chartCategories,
        selection = selection,
        axisValues = axisValues,
        showMonthlyGuides = showMonthlyGuides,
        selectedCategory = selectedCategory,
        callout = callout,
        onViewTransactions = viewTransactions,
        calloutOffset = calloutOffset,
        chartSizeChanged = { chartSize = it },
        calloutSizeChanged = { calloutSize = it },
        accessibilityDescription = description,
        selectedAccessibilityDescription = selectedAccessibilityDescription,
        accessibilityPointCount = accessibilityPointCount,
        accessibilityPosition = accessibilityPosition,
        lastAccessibilityPosition = lastAccessibilityPosition,
        selectAccessibilityPoint = selectAccessibilityPoint,
        holdToScrub = holdToScrub,
        onSelection = { nextSelection ->
            selection = nextSelection
            if (kind == ReportKind.NET_WORTH) selectionCallback(nextSelection?.index)
        },
    )
}

@Composable
private fun ReportCanvasContent(
    modifier: Modifier,
    kind: ReportKind,
    data: ReportDataBundle,
    monthly: List<MonthlyMoneyPoint>,
    chartCategories: List<CategorySpendingPoint>,
    selection: ReportChartSelection?,
    axisValues: List<Long>?,
    showMonthlyGuides: Boolean,
    selectedCategory: CategorySpendingPoint?,
    callout: String?,
    onViewTransactions: (() -> Unit)?,
    calloutOffset: (() -> IntOffset)?,
    chartSizeChanged: (IntSize) -> Unit,
    calloutSizeChanged: (IntSize) -> Unit,
    accessibilityDescription: String,
    selectedAccessibilityDescription: String?,
    accessibilityPointCount: Int,
    accessibilityPosition: Int,
    lastAccessibilityPosition: Int,
    selectAccessibilityPoint: (Int) -> Unit,
    holdToScrub: Boolean,
    onSelection: (ReportChartSelection?) -> Unit,
) {
    val palette = tandemPalette
    val reveal = remember(kind, monthly, chartCategories, data.netWorth) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(reveal) {
        reveal.animateTo(1f, if (reduceMotion) snap() else tween(TandemMotion.CHART_REVEAL_MILLIS, easing = LinearEasing))
    }
    Box(modifier.onSizeChanged(chartSizeChanged)) {
        Spacer(
            Modifier
                .fillMaxSize()
                .reportAccessibilitySemantics(
                    accessibilityDescription,
                    selectedAccessibilityDescription,
                    accessibilityPointCount,
                    accessibilityPosition,
                    lastAccessibilityPosition,
                    selectAccessibilityPoint,
                ).reportScrubbing(
                    kind,
                    monthly,
                    chartCategories,
                    data.netWorth,
                    axisValues,
                    selection,
                    holdToScrub,
                    onSelection,
                ).reportAccessibilityKeyboard(
                    accessibilityPointCount,
                    accessibilityPosition,
                    lastAccessibilityPosition,
                    selectAccessibilityPoint,
                ).drawWithCache {
                    val cache = reportDrawCache(kind, data, axisValues)
                    onDrawBehind {
                        val progress = reveal.value
                        drawReport(kind, data, monthly, chartCategories, selection, axisValues, showMonthlyGuides, palette, progress, cache)
                    }
                },
        )
        if (callout != null) {
            ReportCallout(
                callout = callout,
                fractionDigits = data.displaySettings?.currencyFractionDigits ?: 2,
                onViewTransactions = onViewTransactions,
                offset = calloutOffset,
                onSizeChange = calloutSizeChanged,
                modifier = Modifier.align(if (selectedCategory != null) Alignment.Center else Alignment.TopStart),
            )
        }
    }
}

/** The finger's state through one touch on a report chart. */
private class ReportTouch {
    var active = false
    var dragging = false
    var before: ReportChartSelection? = null
    var last: ReportChartSelection? = null
    var width = 0f
    var height = 0f
}

/**
 * A tap selects the bar, point or slice under the finger, and dragging moves the selection along a time chart with a
 * tick per step. A page scroll that starts on the chart puts the selection back as it was.
 */
@Composable
private fun Modifier.reportScrubbing(
    kind: ReportKind,
    monthly: List<MonthlyMoneyPoint>,
    categories: List<CategorySpendingPoint>,
    netWorth: List<NetWorthPoint>,
    axisValues: List<Long>?,
    selection: ReportChartSelection?,
    holdToScrub: Boolean,
    onSelection: (ReportChartSelection?) -> Unit,
): Modifier {
    val haptics = rememberTandemHaptics()
    val touch = remember { ReportTouch() }
    val density = LocalDensity.current.density
    val pointCount = if (kind == ReportKind.NET_WORTH) netWorth.size else monthly.size
    return onSizeChanged {
        touch.width = it.width.toFloat()
        touch.height = it.height.toFloat()
    }.chartScrubbing(
        kind,
        holdToScrub = holdToScrub,
        onHold = {
            touch.dragging = true
            haptics.perform(HapticEvent.LONG_PRESS)
        },
        onScrub = { at ->
            if (!touch.active) {
                touch.active = true
                touch.before = selection
                touch.last = selection
            }
            val next =
                if (touch.dragging && kind != ReportKind.SPENDING_BY_CATEGORY) {
                    reportScrubSelectionAt(kind, pointCount, at.x, touch.width, density)
                } else {
                    reportSelectionAt(kind, categories, monthly, netWorth, axisValues, at, touch.width, touch.height, density)
                }
            if (next != touch.last) {
                if (touch.dragging && next != null) haptics.perform(HapticEvent.SELECTION)
                touch.last = next
                onSelection(next)
            }
            touch.dragging = true
        },
        onEnd = { end ->
            if (end == ChartScrubEnd.CANCEL && touch.active) onSelection(touch.before)
            touch.active = false
            touch.dragging = false
        },
    )
}

private fun Modifier.reportAccessibilitySemantics(
    description: String,
    selectedDescription: String?,
    pointCount: Int,
    position: Int,
    lastPosition: Int,
    selectPoint: (Int) -> Unit,
): Modifier =
    semantics {
        contentDescription = description
        selectedDescription?.let { stateDescription = it }
        if (pointCount > 1) {
            progressBarRangeInfo =
                ProgressBarRangeInfo(
                    current = position.toFloat(),
                    range = 0f..lastPosition.toFloat(),
                    steps = pointCount - 2,
                )
            setProgress { value ->
                selectPoint(value.roundToInt().coerceIn(0, lastPosition))
                true
            }
        }
    }

private fun Modifier.reportAccessibilityKeyboard(
    pointCount: Int,
    position: Int,
    lastPosition: Int,
    selectPoint: (Int) -> Unit,
): Modifier =
    onKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown || pointCount < 2) {
            false
        } else {
            val next =
                when (event.key) {
                    Key.DirectionLeft, Key.DirectionDown -> position - 1
                    Key.DirectionRight, Key.DirectionUp -> position + 1
                    else -> return@onKeyEvent false
                }
            selectPoint(next.coerceIn(0, lastPosition))
            true
        }
    }.then(if (pointCount > 0) Modifier.focusable() else Modifier)

private fun reportAccessibilityPointCount(
    kind: ReportKind,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
): Int =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> categories.size
        ReportKind.SPENDING_OVER_TIME -> monthly.size
        ReportKind.INCOME_AND_SPENDING -> monthly.size * 2
        ReportKind.NET_WORTH -> netWorth.size
        ReportKind.BUDGETED_AND_SPENT -> 0
    }

@Composable
private fun reportSelectedAccessibilityDescription(
    kind: ReportKind,
    position: Int,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    data: ReportDataBundle,
): String? {
    val selection = reportAccessibilitySelection(kind, position, categories, monthly, data.netWorth)
    return selection?.let { reportAccessibilityPointDescription(kind, it, categories, monthly, data) }
}

private fun reportAccessibilitySelection(
    kind: ReportKind,
    position: Int,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    netWorth: List<NetWorthPoint>,
): ReportChartSelection? {
    if (position !in 0 until reportAccessibilityPointCount(kind, categories, monthly, netWorth)) return null
    return when (kind) {
        ReportKind.SPENDING_BY_CATEGORY, ReportKind.SPENDING_OVER_TIME, ReportKind.NET_WORTH -> ReportChartSelection(position)
        ReportKind.INCOME_AND_SPENDING -> ReportChartSelection(position / 2, income = position % 2 == 0)
        ReportKind.BUDGETED_AND_SPENT -> null
    }
}

private fun reportAccessibilityPosition(
    kind: ReportKind,
    selection: ReportChartSelection,
): Int =
    when (kind) {
        ReportKind.INCOME_AND_SPENDING -> selection.index * 2 + if (selection.income) 0 else 1
        else -> selection.index
    }

@Composable
private fun reportAccessibilityPointDescription(
    kind: ReportKind,
    selection: ReportChartSelection,
    categories: List<CategorySpendingPoint>,
    monthly: List<MonthlyMoneyPoint>,
    data: ReportDataBundle,
): String? =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> {
            categories.getOrNull(selection.index)?.let {
                stringResource(Res.string.reports_selected_amount, it.category, data.money(it.spendingMinor))
            }
        }

        ReportKind.SPENDING_OVER_TIME -> {
            monthly.getOrNull(selection.index)?.let {
                stringResource(Res.string.reports_selected_amount, it.month, data.money(it.spendingMinor))
            }
        }

        ReportKind.INCOME_AND_SPENDING -> {
            monthly.getOrNull(selection.index)?.let { point ->
                if (selection.income) {
                    stringResource(Res.string.reports_selected_income, point.month, data.money(point.incomeMinor))
                } else {
                    stringResource(Res.string.reports_selected_spending, point.month, data.money(point.spendingMinor))
                }
            }
        }

        ReportKind.NET_WORTH -> {
            data.netWorth.getOrNull(selection.index)?.let { point ->
                val assets = point.allAccountsAssetsMinor
                val debts = point.allAccountsDebtsMinor
                stringResource(
                    Res.string.reports_selected_net_worth,
                    point.month,
                    data.money(assets - debts),
                    data.money(assets),
                    data.money(debts),
                )
            }
        }

        ReportKind.BUDGETED_AND_SPENT -> {
            null
        }
    }

/** The pill that shows the selected chart element's month and amount, opening its transactions when it can. */
@Composable
private fun ReportCallout(
    callout: String,
    fractionDigits: Int,
    onViewTransactions: (() -> Unit)?,
    offset: (() -> IntOffset)?,
    onSizeChange: (IntSize) -> Unit,
    modifier: Modifier,
) {
    val viewLabel = stringResource(Res.string.report_view_transactions)
    Column(
        modifier =
            modifier
                .then(if (offset != null) Modifier.offset { offset() } else Modifier)
                .onSizeChanged(onSizeChange)
                .clip(RoundedCornerShape(TandemShapes.medium))
                .background(tandemPalette.raised)
                .then(
                    if (onViewTransactions != null) {
                        Modifier
                            .heightIn(min = MIN_TOUCH_TARGET)
                            .clickable(role = Role.Button, onClickLabel = viewLabel, onClick = onViewTransactions)
                    } else {
                        Modifier
                    },
                ).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            amountAnnotatedString(callout, fractionDigits),
            style = tabularTextStyle,
            color = tandemPalette.text,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.SemiBold,
        )
        if (onViewTransactions != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(viewLabel, color = tandemPalette.accent, fontSize = TandemTypography.caption)
                Icon(
                    Lucide.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.small),
                    tint = tandemPalette.accent,
                )
            }
        }
    }
}

internal fun reportCallout(
    kind: ReportKind,
    selection: ReportChartSelection?,
    selectedCategory: CategorySpendingPoint?,
    monthly: List<MonthlyMoneyPoint>,
    chartCategories: List<CategorySpendingPoint>,
    data: ReportDataBundle,
): String? {
    val selectedValue: Pair<String, Long>? =
        selection?.let { selected ->
            when (kind) {
                ReportKind.SPENDING_OVER_TIME, ReportKind.INCOME_AND_SPENDING -> {
                    monthly.getOrNull(selected.index)?.let { point ->
                        val income = kind == ReportKind.INCOME_AND_SPENDING && selected.income
                        point.monthId to positiveAmount(if (income) point.incomeMinor else point.spendingMinor)
                    }
                }

                ReportKind.NET_WORTH -> {
                    data.netWorth.getOrNull(selected.index)?.let { it.monthId to it.allAccountsMinor }
                }

                else -> {
                    null
                }
            }
        }
    val categoryTotal = chartCategories.sumOf { it.spendingMinor.coerceAtLeast(0L) }
    return selectedCategory?.let { point ->
        "${categoryPercentage(point.spendingMinor, categoryTotal)} · ${data.money(positiveAmount(point.spendingMinor))}"
    } ?: selectedValue?.let { (monthId, amount) -> "${reportMonthLabelShort(monthId)} · ${data.money(amount)}" }
}

private fun reportCalloutOffset(
    anchor: Offset,
    chartSize: IntSize,
    calloutSize: IntSize,
    gap: Float,
    calloutViewportStartPx: Float,
    calloutViewportWidthPx: Float?,
): IntOffset {
    val visibleLeft = calloutViewportStartPx.coerceIn(0f, chartSize.width.toFloat())
    val visibleRight =
        (visibleLeft + (calloutViewportWidthPx ?: chartSize.width.toFloat()))
            .coerceAtMost(chartSize.width.toFloat())
            .coerceAtLeast(visibleLeft)
    val rightLimit = (visibleRight - calloutSize.width).coerceAtLeast(visibleLeft)
    val x = (anchor.x - calloutSize.width / 2f).coerceIn(visibleLeft, rightLimit)
    val above = anchor.y - calloutSize.height - gap
    val y =
        if (above >= 0f) {
            above
        } else {
            (anchor.y + gap).coerceAtMost((chartSize.height - calloutSize.height).coerceAtLeast(0).toFloat())
        }
    return IntOffset(x.toInt(), y.toInt())
}
