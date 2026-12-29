package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemScenery

/**
 * What lies on the front hill at [base]: a bush, or flowers, fallen leaves or a snow mound as the season has it. Some
 * places stay bare so the spacing is uneven.
 */
internal fun DrawScope.drawGroundCover(
    scenery: TandemScenery,
    base: Offset,
    index: Int,
    alpha: Float,
) {
    val kind = yearReviewScatter(index, KIND_SALT)
    if (kind < BARE_SHARE) return
    val scale = SMALLEST + yearReviewScatter(index, SIZE_SALT) * SIZE_RANGE
    val snowed = (scenery.snow * SEASON_GAIN).coerceIn(0f, 1f)
    val fallen = (scenery.leaves * SEASON_GAIN).coerceIn(0f, 1f) * (1f - snowed)
    drawMound(scenery.snowflake, base, MOUND_RADIUS.toPx() * scale, alpha * snowed * SNOW_ALPHA)
    if (kind < BUSH_SHARE) {
        drawBush(scenery.foliageAlt, base, BUSH_RADIUS.toPx() * scale, alpha * (1f - snowed))
    } else {
        drawFlowers(scenery, base, scale, alpha * (1f - snowed - fallen).coerceAtLeast(0f))
        drawLeaves(scenery.snowflake, base, scale, alpha * fallen)
    }
}

/** A rounded heap: the upper half of an oval twice as wide as it is high. */
private fun DrawScope.drawMound(
    color: Color,
    base: Offset,
    radius: Float,
    alpha: Float,
) {
    if (alpha <= 0f) return
    drawArc(
        color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = true,
        topLeft = base - Offset(radius, radius * MOUND_HEIGHT),
        size = Size(radius * 2f, radius * MOUND_HEIGHT * 2f),
        alpha = alpha,
    )
}

private fun DrawScope.drawBush(
    color: Color,
    base: Offset,
    radius: Float,
    alpha: Float,
) {
    if (alpha <= 0f) return
    drawMound(color, base - Offset(radius, 0f), radius * SIDE_LEFT, alpha)
    drawMound(color, base + Offset(radius * SIDE_REACH, 0f), radius * SIDE_RIGHT, alpha)
    drawCircle(color, radius * CROWN, base - Offset(0f, radius * CROWN_LIFT), alpha)
    drawMound(color, base, radius * MIDDLE_HEAP, alpha)
}

/** A few flower heads lying in the grass. */
private fun DrawScope.drawFlowers(
    scenery: TandemScenery,
    base: Offset,
    scale: Float,
    alpha: Float,
) {
    if (alpha <= 0f) return
    FLOWERS_AT.forEach { (x, y) ->
        val head = base + Offset(x.dp.toPx(), y.dp.toPx()) * scale
        drawCircle(scenery.snowflake, FLOWER_RADIUS.toPx() * scale, head, alpha)
        drawCircle(scenery.window, FLOWER_CENTRE.toPx() * scale, head, alpha)
    }
}

private fun DrawScope.drawLeaves(
    color: Color,
    base: Offset,
    scale: Float,
    alpha: Float,
) {
    if (alpha <= 0f) return
    val leaf = Size(LEAF_LENGTH.toPx() * scale, LEAF_WIDTH.toPx() * scale)
    FLOWERS_AT.forEach { (x, y) ->
        drawOval(color, base + Offset(x.dp.toPx(), y.dp.toPx()) * scale, leaf, alpha)
    }
}

private val FLOWERS_AT = listOf(-7 to -2, 0 to -6, 8 to 0)
private const val KIND_SALT = 9
private const val SIZE_SALT = 8
private const val BARE_SHARE = 0.25f
private const val BUSH_SHARE = 0.6f
private const val SMALLEST = 0.6f
private const val SIZE_RANGE = 0.8f
private const val SEASON_GAIN = 2f
private const val SNOW_ALPHA = 0.8f
private const val MOUND_HEIGHT = 0.6f
private const val SIDE_LEFT = 0.9f
private const val SIDE_RIGHT = 0.8f
private const val SIDE_REACH = 1.1f
private const val CROWN = 0.8f
private const val CROWN_LIFT = 0.6f
private const val MIDDLE_HEAP = 1.3f
private val MOUND_RADIUS = 14.dp
private val BUSH_RADIUS = 6.dp
private val FLOWER_RADIUS = 3.dp
private val FLOWER_CENTRE = 1.2.dp
private val LEAF_LENGTH = 8.dp
private val LEAF_WIDTH = 4.5.dp
