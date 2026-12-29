package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.sceneryLight

internal fun DrawScope.drawTree(
    scenery: TandemScenery,
    base: Offset,
    height: Float,
    alpha: Float,
    index: Int,
) {
    drawLine(
        color = scenery.trunk,
        start = base,
        end = Offset(x = base.x, y = base.y - height * 0.45f),
        strokeWidth = height * 0.1f,
        cap = StrokeCap.Round,
        alpha = alpha,
    )
    val round = alpha * (1f - scenery.pines)
    if (round > 0f) {
        val crown = if (index % 3 == 0) scenery.foliage else scenery.foliageAlt
        val center = Offset(base.x, base.y - height * 0.65f)
        drawCircle(color = crown, radius = height * 0.34f, center = center, alpha = round)
        drawCircle(
            color = lerp(start = crown, stop = sceneryLight, fraction = 0.18f),
            radius = height * 0.2f,
            center =
                center - Offset(x = height * 0.1f, y = height * 0.1f),
            alpha = round,
        )
    }
    if (scenery.pines > 0f) drawPine(scenery, base, height, alpha * scenery.pines)
}

private fun DrawScope.drawPine(
    scenery: TandemScenery,
    base: Offset,
    height: Float,
    alpha: Float,
) {
    repeat(PINE_TIERS) { tier ->
        val top = base.y - height * (0.62f + tier * 0.22f)
        val bottom = base.y - height * (0.18f + tier * 0.22f)
        val half = height * (0.32f - tier * 0.06f)
        drawPath(triangle(Offset(base.x, top), half, bottom), scenery.foliage, alpha)
        if (scenery.snow > 0f) {
            val cap = top + (bottom - top) * PINE_SNOW
            drawPath(path = triangle(Offset(base.x, top), half * PINE_SNOW, cap), color = scenery.snowflake, alpha = alpha * scenery.snow)
        }
    }
}

private fun triangle(
    top: Offset,
    half: Float,
    bottom: Float,
): Path =
    Path().apply {
        moveTo(top.x, top.y)
        lineTo(top.x + half, bottom)
        lineTo(top.x - half, bottom)
        close()
    }

internal fun DrawScope.drawHouse(
    scenery: TandemScenery,
    base: Offset,
    alpha: Float,
) {
    val width = 22.dp.toPx()
    val height = 14.dp.toPx()
    val corner = Offset(base.x - width / 2, base.y - height)
    drawRect(lerp(start = scenery.road, stop = scenery.roadLine, fraction = 0.45f), corner, Size(width, height), alpha)
    val roof = triangle(Offset(base.x, corner.y - 10.dp.toPx()), width / 2 + 3.dp.toPx(), corner.y)
    drawPath(roof, lerp(start = scenery.trunk, stop = scenery.snowflake, fraction = scenery.snow * 0.7f), alpha)
    val pane = Size(5.dp.toPx(), 5.dp.toPx())
    val glass = lerp(scenery.trunk, scenery.window, scenery.windows)
    repeat(2) { side ->
        val at = Offset(corner.x + width * (0.16f + 0.46f * side), corner.y + 4.dp.toPx())
        if (scenery.windows > 0f) {
            drawCircle(
                color = scenery.window,
                radius = pane.width * 1.6f,
                center = at + Offset(pane.width / 2, pane.height / 2),
                alpha =
                    alpha * scenery.windows * 0.25f,
            )
        }
        drawRect(glass, at, pane, alpha)
    }
}

private const val PINE_TIERS = 3
private const val PINE_SNOW = 0.4f
