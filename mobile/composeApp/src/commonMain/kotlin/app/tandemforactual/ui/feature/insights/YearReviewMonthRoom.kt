package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.design.theme.TandemTypography
import kotlin.math.abs

/**
 * How the month chart's height is shared out from the top: the mountain over [ground], a strip of meadow, then from
 * [stripTop] the twelve bars, [bars] high, over their names at [namesTop].
 */
internal class YearReviewMonthRoom(
    val ground: Float,
    val tallest: Float,
    val bike: Float,
    val stripTop: Float,
    val bars: Float,
    val namesTop: Float,
)

/**
 * The room in a chart whose names, [names] high, have to end above [bottom]. The mountain is only as tall as keeps the
 * flank of the largest change between two months, [shares] apart, round enough to ride.
 */
internal fun Density.yearReviewMonthRoom(
    bottom: Float,
    names: Float,
    shares: List<Float>,
): YearReviewMonthRoom {
    val namesTop = bottom - names - YEAR_REVIEW_STRIP_PADDING.toPx()
    val wanted = minOf(WIDEST_BIKE.toPx(), bottom * BIKE_SHARE)
    // Riders too small to recognise are left out and the bars take the height.
    val bike = if (wanted < SMALLEST_BIKE.toPx()) 0f else wanted
    val share = if (bike > 0f) BARS_SHARE else BARS_ALONE_SHARE
    val bars = minOf(BARS.toPx(), bottom * share)
    val stripTop = namesTop - bars - YEAR_REVIEW_STRIP_PADDING.toPx() * 2
    val ground = stripTop - minOf(MEADOW.toPx(), bottom * MEADOW_SHARE)
    val sharpest = shares.zipWithNext { from, to -> abs(to - from) }.maxOfOrNull { it } ?: 0f
    val gentle = if (sharpest > 0f) MONTH_WIDTH.toPx() * STEEPEST_RISE / sharpest else Float.MAX_VALUE
    val tallest = minOf(ground - bike * HEADROOM_PER_BIKE, TALLEST.toPx(), gentle).coerceAtLeast(0f)
    return YearReviewMonthRoom(ground, tallest, bike, stripTop, bars, namesTop)
}

/** The height under which the bars and names no longer fit and would be drawn above the chart. */
@Composable
internal fun yearReviewLeastMonthChart(): Dp {
    val density = LocalDensity.current
    val names =
        with(density) {
            rememberTextMeasurer()
                .measure("M", TextStyle(fontSize = TandemTypography.label))
                .size.height
                .toDp()
        }
    return (names + YEAR_REVIEW_STRIP_PADDING * LEAST_PADDINGS) / (1f - BARS_ALONE_SHARE)
}

/** A flag planted on the summit at [foot], just behind where the rear wheel stops on the highest month. */
internal fun DrawScope.drawSummitFlag(
    foot: Offset,
    bike: Float,
    scene: YearReviewSceneColors,
) {
    val top = foot - Offset(0f, bike * FLAG_PER_BIKE)
    drawLine(scene.content, foot, top, 2.dp.toPx(), StrokeCap.Round)
    val width = FLAG_WIDTH.toPx()
    val flag =
        Path().apply {
            moveTo(top.x, top.y)
            lineTo(top.x - width, top.y + width * FLAG_DIP)
            lineTo(top.x, top.y + width * FLAG_DIP * 2)
            close()
        }
    drawPath(flag, scene.highlight)
}

/** The meadow from the mountain's foot down, with the season's trees and ground cover, along the ride. */
internal fun DrawScope.drawMonthMeadow(
    range: YearReviewRange,
    scene: YearReviewSceneColors,
) {
    drawPath(range.land { range.ground }, scene.hill)
    val spacing = COVER_SPACING.toPx()
    val moved = range.camera * NEAR_PACE
    val first = ((moved - range.reach) / spacing).toInt() - 1
    for (index in first..first + ((size.width + range.reach * 2) / spacing).toInt() + 2) {
        val x = (index + yearReviewScatter(index, SPREAD_SALT)) * spacing - moved
        val y = range.down(x, range.ground) + COVER_DROP.toPx() * (1f + yearReviewScatter(index, FOOT_SALT) * 2)
        if (index % TREE_EVERY == 0) {
            val height = TREE.toPx() * (SMALLEST_TREE + yearReviewScatter(index, TREE_SALT))
            with(range) { tree(scene.scenery, Offset(x, y), height, index) }
        } else {
            drawGroundCover(scene.scenery, Offset(x, y), index, 1f)
        }
    }
}

/** All twelve months at once, to the same scale as each other, on a card with the [selected] or passing one picked out. */
internal fun DrawScope.drawMonthBars(
    room: YearReviewMonthRoom,
    shares: List<Float>,
    selected: Int,
    inset: Float,
    scene: YearReviewSceneColors,
    quiet: Color,
    start: Float,
) {
    val corner = CornerRadius(CARD_CORNER.toPx())
    val side = inset - YEAR_REVIEW_STRIP_PADDING.toPx()
    val card = Size(size.width - start - side * 2, size.height - room.stripTop)
    drawRoundRect(scene.card, Offset(start + side, room.stripTop), card, corner)
    val cell = (size.width - start - 2 * inset) / shares.size
    val foot = room.namesTop - YEAR_REVIEW_STRIP_PADDING.toPx() / 2
    shares.forEachIndexed { month, share ->
        val height = (room.bars * share).coerceAtLeast(EMPTY_BAR.toPx())
        val width = minOf(cell * BAR_WIDTH, WIDEST_BAR.toPx())
        drawRoundRect(
            if (month == selected) scene.highlight else quiet,
            Offset(start + inset + cell * (month + HALF) - width / 2, foot - height),
            Size(width, height),
            CornerRadius(width * BAR_ROUNDING),
        )
    }
}

/** Marks the bars as what the arrow keys move in. */
internal fun DrawScope.drawMonthFocus(
    room: YearReviewMonthRoom,
    inset: Float,
    color: Color,
    start: Float,
) {
    val side = inset - YEAR_REVIEW_STRIP_PADDING.toPx()
    val card = Size(size.width - start - side * 2, size.height - room.stripTop)
    val corner = CornerRadius(CARD_CORNER.toPx())
    drawRoundRect(color, Offset(start + side, room.stripTop), card, corner, style = Stroke(FOCUS_LINE.toPx()))
}

internal val MONTH_WIDTH = 132.dp

private const val STEEPEST_RISE = 0.7f
private const val BARS_SHARE = 0.14f
private const val MEADOW_SHARE = 0.09f
private const val BIKE_SHARE = 0.25f
private const val BARS_ALONE_SHARE = 0.4f
private const val LEAST_PADDINGS = 3
private const val HEADROOM_PER_BIKE = 1.15f
private const val FLAG_PER_BIKE = 0.7f
private const val FLAG_DIP = 0.35f
private const val NEAR_PACE = 1.1f
private const val SMALLEST_TREE = 0.6f
private const val TREE_EVERY = 3
private const val TREE_SALT = 41
private const val FOOT_SALT = 42
private const val SPREAD_SALT = 43
private const val BAR_WIDTH = 0.55f
private const val BAR_ROUNDING = 0.25f
internal val YEAR_REVIEW_STRIP_PADDING = 8.dp
private val BARS = 44.dp
private val MEADOW = 36.dp
private val WIDEST_BIKE = 84.dp
private val SMALLEST_BIKE = 32.dp
private val TALLEST = 190.dp
private val FLAG_WIDTH = 16.dp
private val TREE = 22.dp
private val COVER_SPACING = 30.dp
private val COVER_DROP = 8.dp
private val CARD_CORNER = 18.dp
private val FOCUS_LINE = 2.dp
private val WIDEST_BAR = 18.dp
private val EMPTY_BAR = 2.dp
