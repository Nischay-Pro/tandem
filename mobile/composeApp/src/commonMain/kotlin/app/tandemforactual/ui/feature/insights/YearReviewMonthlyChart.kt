@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.charts.chartScrubbing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.inkOn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.date_picker_next_month
import app.tandemforactual.ui.generated.resources.date_picker_previous_month
import app.tandemforactual.ui.generated.resources.insights_year_review_monthly_spending
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/**
 * The months as one mountain whose ridge is the spending, drawn to scale from the ground. The view follows the bicycle
 * along it, and the bars below show the whole year at once. Tap a month, or hold and drag along the bars, to ride there.
 * [under] is the room at the bottom kept clear, [clear] the width on the left that words take, beside which the range
 * lies down and the bars start; the words end [words] px down.
 */
@Composable
internal fun YearReviewMonthChart(
    state: AppState,
    months: List<YearReviewMonth>,
    selected: Int,
    modifier: Modifier,
    under: Dp,
    clear: Dp = 0.dp,
    words: Int = 0,
    onSelected: (Int) -> Unit,
) {
    val names = months.map { formatShortMonthName(it.month) }
    val values = months.map { yearReviewSpokenAmount(state, it.spendingMinor) }
    val summary =
        stringResource(Res.string.insights_year_review_monthly_spending) + ". " +
            names.indices.joinToString("; ") { "${names[it]}: ${values[it]}" }
    val previous = stringResource(Res.string.date_picker_previous_month)
    val next = stringResource(Res.string.date_picker_next_month)
    val description =
        Modifier.semantics {
            contentDescription = summary
            stateDescription = "${names[selected]}: ${values[selected]}"
            customActions =
                listOfNotNull(
                    CustomAccessibilityAction(previous) {
                        onSelected(selected - 1)
                        true
                    }.takeIf { selected > 0 },
                    CustomAccessibilityAction(next) {
                        onSelected(selected + 1)
                        true
                    }.takeIf { selected < months.lastIndex },
                )
        }
    val spending = months.map { it.spendingMinor }
    YearReviewMountains(spending, names, selected, modifier.then(description), under, clear, words, onSelected)
}

/** Where the months lie across a canvas whose leading [clear] px are beside the page's words. All in px. */
private class YearReviewChartSpan(
    val cell: Float,
    val clear: Float,
    val inset: Float,
    val count: Int,
) {
    /** How far the range is moved so that [month] is in the middle of the free width. */
    fun camera(
        width: Float,
        month: Float,
    ): Float = cell * (month + HALF) - (clear + width) / 2

    fun barAt(
        x: Float,
        width: Float,
    ): Int = yearReviewMonthAt(x - clear - inset, width - clear - 2 * inset, count)
}

@Composable
private fun YearReviewMountains(
    spending: List<Long>,
    names: List<String>,
    selected: Int,
    modifier: Modifier,
    under: Dp,
    clear: Dp,
    words: Int,
    onSelected: (Int) -> Unit,
) {
    val drawn = LocalYearReviewDrawn.current
    val scene = yearReviewScene
    val accent = tandemPalette.accent
    val ride = rememberYearReviewRideTo(selected)
    val page = LocalYearReviewPage.current
    val onCard = readableOn(scene.content, listOf(scene.card), inkOn(scene.card))
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = onCard, fontSize = TandemTypography.label)
    val labels = names.map { measurer.measure(it, style) }
    val chosen = measurer.measure(names[selected], style.copy(fontWeight = FontWeight.Bold))
    val shares = yearReviewMountainShares(spending)
    var area by remember { mutableStateOf(IntSize.Zero) }
    var focused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val span =
        with(density) { YearReviewChartSpan(MONTH_WIDTH.toPx(), clear.toPx(), SIDE_INSET.toPx(), spending.size) }

    fun room(height: Float) = with(density) { yearReviewMonthRoom(height - under.toPx(), chosen.size.height.toFloat(), shares) }
    Canvas(
        modifier
            .fillMaxWidth()
            .onSizeChanged { area = it }
            // Takes the tap so that it chooses a month and never turns the page.
            .pointerInput(spending, area, span) {
                detectTapGestures { at ->
                    if (at.y < room(area.height.toFloat()).stripTop) {
                        val across = at.x + span.camera(area.width.toFloat(), ride.month.value)
                        onSelected(yearReviewMonthAt(across, span.cell * spending.size, spending.size))
                    }
                }
            }.chartScrubbing(
                spending,
                holdToScrub = true,
                onScrub = { at ->
                    if (at.y >= room(area.height.toFloat()).stripTop) onSelected(span.barAt(at.x, area.width.toFloat()))
                },
                onEnd = {},
            ).onFocusChanged { focused = it.isFocused }
            .yearReviewMonthKeys(selected, spending.lastIndex, onSelected)
            .focusable(),
    ) {
        val room = room(size.height)
        val camera = span.camera(size.width, ride.month.value)
        val heights = shares.map { it * room.tallest }
        val line = YearReviewRidgeLine(-camera, span.cell * spending.size, heights.map { room.ground - it }, room.ground)
        val reach = yearReviewEdgeReach(page?.shown?.invoke() ?: 0f, size.width, LONGEST_REACH.toPx())
        val range = YearReviewRange(line, room.ground, room.tallest, span.cell, camera, size, reach, span.clear, words.toFloat(), drawn)
        drawMonthDistance(range, scene)
        drawMonthMountain(range, heights, scene)
        drawSlopeTrees(range, scene)
        drawMonthMeadow(range, scene)
        val peak = range.monthX(spending.indices.maxBy { spending[it] })
        val turned = page?.turned?.invoke() ?: 0f
        if (room.bike > 0f) drawSummitRide(range, room, peak, ride.backwards, accent, scene, turned)
        val passing = ride.month.value.roundToInt()
        drawMonthBars(room, shares, passing, span.inset, scene, lerp(scene.card, onCard, QUIET_BAR), span.clear)
        drawn("chart card", Rect(span.clear, room.stripTop, size.width, size.height))
        if (focused) drawMonthFocus(room, span.inset, scene.highlight, span.clear)
        drawMonthLabels(labels, selected, chosen, span, room.namesTop)
    }
}

/** The flag behind the highest month's stop, and the tandem in the middle of the free width. */
private fun DrawScope.drawSummitRide(
    range: YearReviewRange,
    room: YearReviewMonthRoom,
    peak: Float,
    backwards: Boolean,
    accent: Color,
    scene: YearReviewSceneColors,
    turned: Float,
) {
    val flag = peak - room.bike * FLAG_BEHIND
    if (flag >= range.clear) drawSummitFlag(Offset(flag, range.ridge(flag)), room.bike, scene)
    val middle = (range.clear + size.width) / 2
    val stance = yearReviewStance(range.line, middle, room.bike * WHEELBASE_HALF)
    rotate(stance.degrees, stance.middle) {
        drawStandingBicycle(stance.middle, room.bike, range.camera + middle, backwards, accent, scene, turned = turned)
    }
}

/** Left and Right choose the month before and after; past the first and the last they turn the page. */
@Composable
private fun Modifier.yearReviewMonthKeys(
    selected: Int,
    last: Int,
    onSelected: (Int) -> Unit,
): Modifier {
    val page = LocalYearReviewPage.current
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return onKeyEvent { event ->
        val step =
            when (event.key) {
                Key.DirectionRight -> 1
                Key.DirectionLeft -> -1
                else -> 0
            }
        if (step != 0 && event.type == KeyEventType.KeyDown) {
            val target = selected + step
            if (target in 0..last) onSelected(target) else page?.turn?.invoke(step * forward)
        }
        step != 0
    }
}

/** Where the bicycle is, in months, and whether it is heading back. */
private class YearReviewRideTo(
    val month: State<Float>,
    val backwards: Boolean,
)

/** Rides in from the first month when the page is first seen, then to whichever month is chosen, at one speed. */
@Composable
private fun rememberYearReviewRideTo(selected: Int): YearReviewRideTo {
    val page = LocalYearReviewPage.current
    val still = tandemReduceMotion
    val arrived = page == null || page.revealed || still
    val month = remember { Animatable(if (arrived) selected.toFloat() else 0f) }
    var left by remember { mutableStateOf(false) }
    var backwards by remember { mutableStateOf(false) }
    val current = page?.isCurrent != false
    LaunchedEffect(selected, current, still) {
        val target = selected.toFloat()
        if (still || (current && left)) {
            left = false
            month.snapTo(target)
        } else if (current) {
            backwards = target < month.value
            val millis = yearReviewRideMillis(month.value, target)
            val ramp = yearReviewRideRamp(millis)
            month.animateTo(target, tween(millis, easing = Easing { yearReviewRideShare(it, ramp) }))
        } else {
            // Left in the middle of a ride: it has arrived by the time the page is back.
            left = month.isRunning
        }
    }
    return YearReviewRideTo(month.asState(), backwards)
}

/** The month under [x] in a chart [width] wide of [count] months. */
internal fun yearReviewMonthAt(
    x: Float,
    width: Float,
    count: Int,
): Int = if (width <= 0f) 0 else (x / width * count).toInt().coerceIn(0, count - 1)

/** Month names under their mountains, thinned out when they would run into each other. */
private fun DrawScope.drawMonthLabels(
    labels: List<TextLayoutResult>,
    selected: Int,
    chosen: TextLayoutResult,
    span: YearReviewChartSpan,
    top: Float,
) {
    val cell = (size.width - span.clear - 2 * span.inset) / labels.size
    val step = ceil((labels.maxOf { it.size.width } + LABEL_GAP.toPx()) / cell).toInt().coerceAtLeast(1)
    labels.forEachIndexed { index, label ->
        // Every step-th from the chosen month, so the names left out are left out evenly.
        if (abs(index - selected) % step == 0) {
            val shown = if (index == selected) chosen else label
            val middle = span.clear + span.inset + cell * (index + HALF)
            // Inside the panel, which starts its padding before the first month.
            val edge = span.inset - YEAR_REVIEW_STRIP_PADDING.toPx() + LABEL_MARGIN.toPx()
            val last = size.width - edge - shown.size.width
            val x = (middle - shown.size.width / 2f).coerceIn(minOf(span.clear + edge, last), last)
            drawText(shown, topLeft = Offset(x, top))
        }
    }
}

private const val QUIET_BAR = 0.35f
private const val WHEELBASE_HALF = 0.31f
private const val FLAG_BEHIND = 0.5f
private val SIDE_INSET = 16.dp
private val LONGEST_REACH = 200.dp
private val LABEL_GAP = 8.dp
private val LABEL_MARGIN = 4.dp
