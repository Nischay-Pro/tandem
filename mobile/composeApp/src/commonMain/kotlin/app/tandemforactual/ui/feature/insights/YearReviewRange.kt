package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.sceneryLight
import app.tandemforactual.ui.design.theme.sceneryShade
import kotlin.math.abs
import kotlin.math.sin

/**
 * The month chart's mountain as it is on screen: the [line] ridden over, the [ground] a month without spending lies on,
 * the room [tallest] above it, one month's width [cell] and how far the view has moved along, [camera]. Past the sides
 * of the [page] the land runs on for [reach] and comes down to its foot, so that it never ends in a wall. Words stand
 * beside the leading [clear] px, where the range lies down to leave them the sky.
 */
internal class YearReviewRange(
    val line: YearReviewRidgeLine,
    val ground: Float,
    val tallest: Float,
    val cell: Float,
    val camera: Float,
    val page: Size,
    val reach: Float,
    val clear: Float = 0f,
    /** Where the words beside the range end. */
    val words: Float = 0f,
    val drawn: (String, Rect) -> Unit = { _, _ -> },
) {
    /** Draws a tree [height] high standing on [foot], unless it would be under the words, beside or above the range. */
    fun DrawScope.tree(
        scenery: TandemScenery,
        foot: Offset,
        height: Float,
        index: Int,
    ) {
        val box = Rect(foot.x - height / 2, foot.y - height, foot.x + height / 2, foot.y)
        val shown = box.top >= 0f && (box.left >= clear || box.top >= words + WORDS_GAP.toPx())
        if (shown) drawTree(scenery, foot, height, 1f, index)
        drawn("chart tree ${foot.x.toInt()} ${foot.y.toInt()} $index", if (shown) box else Rect.Zero)
    }

    fun monthX(month: Int): Float = cell * (month + HALF) - camera

    /** The ridge's height at [x] on screen. */
    fun ridge(x: Float): Float = calmed(x, line.at(x))

    /** Where something at [y] above the ground is once the range has lain down for the words. */
    fun calmed(
        x: Float,
        y: Float,
    ): Float = ground - (ground - y) * yearReviewCalm(x, clear, cell)

    /** Where land that lies at [y] within the page is at [x]. */
    fun down(
        x: Float,
        y: Float,
    ): Float = y + (page.height - y) * yearReviewEdgeFall(x, page.width, reach)

    /** The points along [y] from one end of the land to the other, [steps] apart. */
    fun along(
        steps: Int,
        y: (Float) -> Float,
    ): List<Offset> =
        List(steps + 1) {
            val x = (page.width + reach * 2) * it / steps - reach
            Offset(x, down(x, y(x)))
        }

    /** The land under [y], down to the foot of the page. */
    fun land(
        steps: Int = RANGE_STEPS,
        y: (Float) -> Float,
    ): Path =
        Path().apply {
            moveTo(-reach, page.height)
            along(steps, y).forEach { lineTo(it.x, it.y) }
            lineTo(page.width + reach, page.height)
            close()
        }
}

/** The highest month, and none when nothing was spent or every month with spending is nearly the same. */
internal fun yearReviewSnowPeak(heights: List<Float>): Int? {
    val spent = heights.filter { it > 0f }
    val highest = spent.maxOfOrNull { it } ?: return null
    if (spent.size > 1 && spent.all { it >= highest * NEARLY_LEVEL }) return null
    return heights.indexOfFirst { it == highest }
}

/** Each month's height as a share of the tallest one allowed. A year of equal months stops short of the top. */
internal fun yearReviewMountainShares(spending: List<Long>): List<Float> {
    val amounts = spending.map { it.coerceAtLeast(0L) }
    val top = amounts.maxOfOrNull { it } ?: 0L
    if (top == 0L) return amounts.map { 0f }
    val full = if (amounts.all { it == top }) LEVEL_YEAR_SHARE else 1f
    return amounts.map { it.toFloat() / top * full }
}

/** Two paler ranges behind the ride, which pass more slowly the further off they are. */
internal fun DrawScope.drawMonthDistance(
    range: YearReviewRange,
    scene: YearReviewSceneColors,
) {
    val sky = scene.scenery.skyHorizon
    drawFarRange(range, lerp(scene.distantHill, sky, FAR_HAZE), FAR_PACE, FAR_SHARE)
    drawFarRange(range, lerp(scene.distantHill, scene.hill, MIDDLE_DEPTH), MIDDLE_PACE, MIDDLE_SHARE)
}

private fun DrawScope.drawFarRange(
    range: YearReviewRange,
    color: Color,
    pace: Float,
    share: Float,
) {
    val length = RANGE_LENGTH.toPx() * (1f + share)
    val ridge = { x: Float ->
        val u = (x + range.camera * pace) / length + share * RANGE_OFFSET
        val swell = abs(sin(u)) * MAIN_SWELL + abs(sin(u * SECOND_WAVE)) * (1f - MAIN_SWELL)
        range.ground - range.tallest * share * (RANGE_FLOOR + (1f - RANGE_FLOOR) * swell)
    }
    drawPath(range.land { range.calmed(it, ridge(it)) }, color)
}

/** The mountain under the ridge, lit from the left, with snow on the highest month and the trail along its top. */
internal fun DrawScope.drawMonthMountain(
    range: YearReviewRange,
    heights: List<Float>,
    scene: YearReviewSceneColors,
) {
    val steps = ((size.width + range.reach * 2) / RIDGE_STEP.toPx()).toInt() + 1
    val points = range.along(steps, range::ridge)
    val crest = Path()
    crest.moveTo(points.first().x, points.first().y)
    points.forEach { crest.lineTo(it.x, it.y) }
    val mountain = range.land(steps, range::ridge)
    val rock = lerp(scene.hill, scene.scenery.trunk, ROCK)
    val foot = lerp(scene.hill, sceneryShade, FOOT_SHADE)
    drawPath(mountain, Brush.verticalGradient(listOf(rock, foot), range.ground - range.tallest, range.ground))
    clipPath(mountain) {
        drawFlanks(range, heights)
        yearReviewSnowPeak(heights)?.let { drawSnowCap(range, it, lerp(rock, sceneryLight, SNOW_WHITE)) }
    }
    drawPath(crest, scene.road, style = Stroke(TRAIL_WIDTH.toPx(), cap = StrokeCap.Round))
}

/** A lit flank and a shaded one below every month that stands above its neighbours. */
private fun DrawScope.drawFlanks(
    range: YearReviewRange,
    heights: List<Float>,
) {
    heights.forEachIndexed { month, height ->
        val before = heights.getOrElse(month - 1) { 0f }
        val after = heights.getOrElse(month + 1) { 0f }
        if (height <= 0f || height < before || height < after) return@forEachIndexed
        val x = range.monthX(month)
        val top = range.ridge(x)
        val drop = range.ground - top
        listOf(-1f to sceneryLight, 1f to sceneryShade).forEach { (side, tint) ->
            val flank =
                Path().apply {
                    moveTo(x, top)
                    FLANK.forEach { lineTo(x + side * range.cell * it.x, top + drop * it.y) }
                    close()
                }
            drawPath(flank, tint, FLANK_ALPHA)
        }
    }
}

private fun DrawScope.drawSnowCap(
    range: YearReviewRange,
    month: Int,
    color: Color,
) {
    val middle = range.monthX(month)
    val top = range.ridge(middle)
    val depth = (range.tallest * SNOW_DEPTH).coerceAtMost(SNOW_DEEPEST.toPx())
    val half = range.cell * SNOW_HALF
    val cap =
        Path().apply {
            moveTo(middle - half, top - depth)
            lineTo(middle - half, top)
            for (fold in 0..SNOW_FOLDS) {
                val along = fold.toFloat() / SNOW_FOLDS
                val dip = if (fold % 2 == 0) 1f else SNOW_SHALLOW
                lineTo(middle - half + half * 2 * along, top + depth * dip)
            }
            lineTo(middle + half, top)
            lineTo(middle + half, top - depth)
            close()
        }
    drawPath(cap, color)
}

/** Trees on the lower slopes, wherever the mountain is high enough to carry them. */
internal fun DrawScope.drawSlopeTrees(
    range: YearReviewRange,
    scene: YearReviewSceneColors,
) {
    val spacing = SLOPE_TREE_SPACING.toPx()
    val first = ((range.camera - range.reach) / spacing).toInt() - 1
    for (index in first..first + ((size.width + range.reach * 2) / spacing).toInt() + 2) {
        val x = (index + yearReviewScatter(index, TREE_SALT)) * spacing - range.camera
        val drop = range.ground - range.ridge(x)
        if (drop < SLOPE_TREE_ROOM.toPx()) continue
        val foot = range.ground - drop * SLOPE_REACH * yearReviewScatter(index, FOOT_SALT)
        val height = SLOPE_TREE.toPx() * (SMALLEST + yearReviewScatter(index, SIZE_SALT))
        with(range) { tree(scene.scenery, Offset(x, down(x, foot)), height, index) }
    }
}

/** A flank from the summit: how far out in months, and how far down towards the ground. */
private val FLANK =
    listOf(Offset(0.45f, 0.3f), Offset(0.62f, 1f), Offset(0.12f, 1f), Offset(0.2f, 0.58f), Offset(0.03f, 0.3f))

private val WORDS_GAP = 8.dp
private const val LEVEL_YEAR_SHARE = 0.6f
private const val NEARLY_LEVEL = 0.9f
private const val SMALLEST = 0.7f
private const val FAR_HAZE = 0.55f
private const val FAR_PACE = 0.25f
private const val FAR_SHARE = 0.95f
private const val MIDDLE_DEPTH = 0.3f
private const val MIDDLE_PACE = 0.5f
private const val MIDDLE_SHARE = 0.6f
private const val TREE_SALT = 63
private const val FOOT_SALT = 64
private const val SIZE_SALT = 65
private const val RANGE_STEPS = 90
private const val RANGE_OFFSET = 4f
private const val MAIN_SWELL = 0.7f
private const val SECOND_WAVE = 2.3f
private const val RANGE_FLOOR = 0.35f
private const val ROCK = 0.35f
private const val FOOT_SHADE = 0.07f
private const val FLANK_ALPHA = 0.11f
private const val SNOW_WHITE = 0.85f
private const val SNOW_DEPTH = 0.16f
private const val SNOW_HALF = 0.3f
private const val SNOW_SHALLOW = 0.55f
private const val SNOW_FOLDS = 6
private const val SLOPE_REACH = 0.4f
private val RANGE_LENGTH = 70.dp
private val RIDGE_STEP = 3.dp
private val TRAIL_WIDTH = 4.dp
private val SNOW_DEEPEST = 30.dp
private val SLOPE_TREE = 17.dp
private val SLOPE_TREE_SPACING = 34.dp
private val SLOPE_TREE_ROOM = 40.dp
