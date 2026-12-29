package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.design.theme.TandemScenery
import kotlin.math.floor
import kotlin.math.sin

/** The long and the short swell of one layer of hills. */
private class HillShape(
    val phase: Float,
    val stretch: Float,
    val offset: Float,
    val main: Float,
)

private fun rolling(
    u: Float,
    shape: HillShape,
): Float = sin(u + shape.phase) * shape.main + sin(u * shape.stretch + shape.offset) * (1f - shape.main)

/** The far hills' height under [x] on screen. */
internal fun DrawScope.farSkyline(
    world: YearReviewWorld,
    x: Float,
): Float {
    val u = (x + world.scroll * FAR_PARALLAX) / FAR_LENGTH.toPx()
    return size.height * (FAR_BASE - FAR_LIFT * world.tall - FAR_RISE * rolling(u, FAR_SHAPE))
}

/** Tells a test how high on the screen something is drawn. */
private fun YearReviewWorld.drawnHeight(
    what: String,
    y: Float,
) = drawn(what, Rect(0f, y, 1f, y + 1f))

internal fun DrawScope.drawFarHills(
    scenery: TandemScenery,
    world: YearReviewWorld,
    alpha: Float,
    path: Path,
) {
    val crest = size.height * (FAR_BASE - FAR_LIFT * world.tall - FAR_RISE)

    fun height(x: Float): Float = world.lowered(farSkyline(world, x), crest, 2 * size.height * FAR_RISE)
    drawHill(path, scenery.farHill, alpha, ::height)
    world.drawnHeight("far hill", height(size.width / 2))
}

internal fun DrawScope.drawMiddleHills(
    scenery: TandemScenery,
    world: YearReviewWorld,
    alpha: Float,
    path: Path,
) {
    val shift = world.scroll * MIDDLE_PARALLAX
    val length = MIDDLE_LENGTH.toPx()

    fun height(x: Float): Float {
        val u = (x + shift) / length
        val own = size.height * (MIDDLE_BASE - MIDDLE_LIFT * world.tall - MIDDLE_RISE * rolling(u, MIDDLE_SHAPE))
        val crest = size.height * (MIDDLE_BASE - MIDDLE_LIFT * world.tall - MIDDLE_RISE)
        return world.lowered(own, crest, 2 * size.height * MIDDLE_RISE)
    }
    drawHill(path, scenery.middleHill, alpha, ::height)
    world.drawnHeight("middle hill", height(size.width / 2))
    forEachInWorld(shift, MIDDLE_SPACING.toPx()) { index, x ->
        val base = Offset(x, height(x) + 3.dp.toPx())
        val reach = MIDDLE_TREE.toPx() * TALLEST_TREE
        val house = index % HOUSE_EVERY == HOUSE_EVERY - 1
        val needed = if (house) MIDDLE_TREE.toPx() else reach
        val shown = alpha * world.standing(x - reach / 2, base.y - reach, base.y - needed, MIDDLE_PARALLAX)
        if (shown <= 0f) {
            world.drawn("middle tree $index", Rect.Zero)
        } else if (house) {
            drawHouse(scenery, base, shown)
        } else {
            val height = MIDDLE_TREE.toPx() * (1f + TREE_GROWTH * world.tall) * (0.7f + yearReviewScatter(index = index, salt = 4) * 0.6f)
            drawTree(scenery, base, height, shown, index)
        }
    }
}

internal fun DrawScope.drawRidge(
    scenery: TandemScenery,
    world: YearReviewWorld,
    alpha: Float,
    path: Path,
) {
    val treeScale = (1f + TREE_GROWTH * world.tall) * (1f - TREE_SHRINK * world.recede)
    forEachInWorld(world.scroll * YEAR_REVIEW_NEAR_PARALLAX, NEAR_SPACING.toPx()) { index, x ->
        val base = Offset(x, world.ridge(x) + 4.dp.toPx())
        val height = NEAR_TREE.toPx() * treeScale * (0.7f + yearReviewScatter(index = index, salt = 5) * 0.5f)
        val box = Rect(x - height / 2, base.y - height, x + height / 2, base.y)
        val shown = world.standing(box.left, box.top, box.top, YEAR_REVIEW_NEAR_PARALLAX)
        if (shown > 0f) drawTree(scenery, base, height, alpha * shown, index + 1)
        world.drawn("near tree $index", if (shown > 0f) box else Rect.Zero)
    }
    drawHill(path, scenery.nearHill, alpha, world::ridge)
    world.drawnHeight("near hill", world.ridge(size.width / 2))
    val road = ridgePath(path) { world.ridge(it) + ROAD_DROP.toPx() }
    val shown = world.roadShown
    drawPath(road, scenery.road, shown, style = Stroke(ROAD_WIDTH.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    val dash = 10.dp.toPx()
    val dashes = PathEffect.dashPathEffect(floatArrayOf(dash, dash), (world.scroll * YEAR_REVIEW_NEAR_PARALLAX).mod(2 * dash))
    drawPath(road, scenery.roadLine, shown, style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
    repeat(MONTHS_PER_YEAR) { month ->
        val x = world.monthX(month)
        if (x in 0f..size.width) drawMarker(scenery, Offset(x, world.ridge(x) - 1.dp.toPx()), month, shown)
    }
}

/** A distance post standing beside the road for [month], with one more notch for each quarter passed. */
private fun DrawScope.drawMarker(
    scenery: TandemScenery,
    at: Offset,
    month: Int,
    alpha: Float,
) {
    val top = at - Offset(0f, MARKER_HEIGHT.toPx())
    val half = 2.5.dp.toPx()
    // Edged in the road's colour: a bare white post is lost against the sky and its notches seem to float.
    val edge = 1.dp.toPx()
    drawLine(scenery.road, at, top, (half + edge) * 2, StrokeCap.Butt, alpha = alpha)
    drawCircle(scenery.road, half + edge, top, alpha)
    drawLine(scenery.roadLine, at, top, half * 2, StrokeCap.Butt, alpha = alpha)
    drawCircle(scenery.roadLine, half, top, alpha)
    repeat(month / MONTHS_IN_QUARTER + 1) { notch ->
        val y = top.y + notch * 3.dp.toPx()
        drawLine(scenery.trunk, Offset(at.x - half, y), Offset(at.x + half, y), 1.5.dp.toPx(), alpha = alpha)
    }
}

internal fun DrawScope.drawFrontHills(
    scenery: TandemScenery,
    world: YearReviewWorld,
    alpha: Float,
    path: Path,
) {
    val shift = world.scroll * FRONT_PARALLAX
    val length = FRONT_LENGTH.toPx()

    fun height(x: Float): Float {
        val u = (x + shift) / length
        val own = size.height * (FRONT_BASE - FRONT_LIFT * world.tall - FRONT_RISE * rolling(u, FRONT_SHAPE))
        return maxOf(own, world.ridge(x) + BELOW_ROAD.toPx())
    }
    drawHill(path, scenery.frontHill, alpha, ::height)
    forEachInWorld(shift, COVER_SPACING.toPx()) { index, x ->
        val base = Offset(x, height(x) + (8 + 20 * yearReviewScatter(index, 6)).dp.toPx())
        drawGroundCover(scenery, base, index, alpha)
    }
}

/** Calls [draw] for every slot of [spacing] that is on screen once the world has moved by [shift]. */
private inline fun DrawScope.forEachInWorld(
    shift: Float,
    spacing: Float,
    draw: (index: Int, x: Float) -> Unit,
) {
    val first = floor(shift / spacing).toInt() - 1
    val count = (size.width / spacing).toInt() + 3
    for (index in first until first + count) {
        if (index >= 0) draw(index, (index + yearReviewScatter(index = index, salt = 7) * JITTER) * spacing - shift)
    }
}

/** The line along [height], written into [path] so that drawing it again makes no new one. */
private inline fun DrawScope.ridgePath(
    path: Path,
    height: (Float) -> Float,
): Path {
    val step = size.width / HILL_STEPS
    path.rewind()
    path.moveTo(-step, height(-step))
    for (index in 0..HILL_STEPS + 1) path.lineTo(index * step, height(index * step))
    return path
}

private inline fun DrawScope.drawHill(
    path: Path,
    color: Color,
    alpha: Float,
    height: (Float) -> Float,
) {
    ridgePath(path, height)
    path.lineTo(size.width * 2, size.height * 2)
    path.lineTo(-size.width, size.height * 2)
    path.close()
    drawPath(path, color, alpha)
}

private val BELOW_ROAD = 24.dp
private const val TALLEST_TREE = 1.3f
private val FAR_SHAPE = HillShape(phase = 1.3f, stretch = 2.3f, offset = 0f, main = 0.6f)
private val MIDDLE_SHAPE = HillShape(phase = 0.4f, stretch = 1.9f, offset = 2f, main = 0.7f)
private val FRONT_SHAPE = HillShape(phase = 4f, stretch = 2.8f, offset = 0f, main = 0.7f)
private const val JITTER = 0.7f
private const val FAR_LIFT = 0.14f
private const val MIDDLE_LIFT = 0.12f
private const val FRONT_LIFT = 0.04f
private const val TREE_GROWTH = 0.4f
private const val TREE_SHRINK = 0.6f
private const val MONTHS_IN_QUARTER = 3
private const val FAR_PARALLAX = 0.1f
private const val MIDDLE_PARALLAX = 0.25f
private const val FRONT_PARALLAX = 1f
private const val FAR_BASE = 0.775f
private const val FAR_RISE = 0.035f
private const val MIDDLE_BASE = 0.825f
private const val MIDDLE_RISE = 0.025f
private const val NEAR_BASE = 0.9f
private const val FRONT_BASE = 0.955f
private const val FRONT_RISE = 0.014f
private const val HILL_STEPS = 160
private const val HOUSE_EVERY = 5
private val FAR_LENGTH = 70.dp
private val MIDDLE_LENGTH = 52.dp
private val FRONT_LENGTH = 64.dp
private val MIDDLE_SPACING = 58.dp
private val NEAR_SPACING = 140.dp
private val COVER_SPACING = 46.dp
private val MIDDLE_TREE = 26.dp
private val NEAR_TREE = 44.dp
private val ROAD_DROP = 4.dp
private val ROAD_WIDTH = 10.dp
private val MARKER_HEIGHT = 14.dp
