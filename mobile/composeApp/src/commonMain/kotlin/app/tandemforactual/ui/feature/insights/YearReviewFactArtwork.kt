@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.tandemforactual.ui.design.theme.TandemIllustrationColors as Art
import app.tandemforactual.ui.design.theme.tandemPalette

/** Decoration only: the text beside it says everything. */
@Composable
internal fun YearReviewIllustration(
    art: YearReviewArt,
    modifier: Modifier = Modifier,
) {
    val palette = tandemPalette
    Canvas(modifier) {
        groundShadow(yearReviewPaper(palette).ink)
        when (art) {
            YearReviewArt.CUP -> cup(tea = false)
            YearReviewArt.TEA_CUP -> cup(tea = true)
            YearReviewArt.BAG -> bag()
            YearReviewArt.BOWL -> bowl()
            YearReviewArt.HOUSE -> house()
            YearReviewArt.GIFT -> gift()
            YearReviewArt.HOTDOG -> hotDog()
            YearReviewArt.CALENDAR -> calendar()
            YearReviewArt.COINS -> coins()
            YearReviewArt.COIN_STACK -> coinStack()
        }
    }
}

private fun DrawScope.cup(tea: Boolean) {
    drawOval(Art.ceramicShade, at(x = 0.12f, y = 0.76f), area(width = 0.76f, height = 0.15f))
    drawOval(Art.ceramicLight, at(x = 0.14f, y = 0.74f), area(width = 0.72f, height = 0.13f))
    ring(color = Art.ceramicShade, topLeft = at(x = 0.66f, y = 0.45f), area = area(width = 0.22f, height = 0.24f), width = 0.065f)
    shape(Art.ceramic) { w, h ->
        moveTo(x = w * 0.2f, y = h * 0.4f)
        lineTo(x = w * 0.76f, y = h * 0.4f)
        cubicTo(x1 = w * 0.75f, y1 = h * 0.68f, x2 = w * 0.66f, y2 = h * 0.82f, x3 = w * 0.48f, y3 = h * 0.82f)
        cubicTo(x1 = w * 0.3f, y1 = h * 0.82f, x2 = w * 0.21f, y2 = h * 0.68f, x3 = w * 0.2f, y3 = h * 0.4f)
        close()
    }
    shape(Art.ceramicShade) { w, h ->
        moveTo(x = w * 0.56f, y = h * 0.4f)
        lineTo(x = w * 0.76f, y = h * 0.4f)
        cubicTo(x1 = w * 0.75f, y1 = h * 0.68f, x2 = w * 0.66f, y2 = h * 0.82f, x3 = w * 0.48f, y3 = h * 0.82f)
        cubicTo(x1 = w * 0.6f, y1 = h * 0.72f, x2 = w * 0.62f, y2 = h * 0.58f, x3 = w * 0.56f, y3 = h * 0.4f)
        close()
    }
    drawOval(Art.ceramicLight, at(x = 0.2f, y = 0.34f), area(width = 0.56f, height = 0.13f))
    drawOval(if (tea) Art.tea else Art.coffee, at(x = 0.24f, y = 0.36f), area(width = 0.48f, height = 0.09f))
    line(color = Art.ceramicLight, from = at(x = 0.27f, y = 0.52f), to = at(x = 0.32f, y = 0.68f), width = 0.035f)
    steam()
    if (tea) {
        line(color = Art.ceramicShade, from = at(x = 0.66f, y = 0.39f), to = at(x = 0.8f, y = 0.62f), width = 0.015f)
        block(color = Art.gold, x = 0.74f, y = 0.6f, width = 0.13f, height = 0.15f, corner = 0.02f)
    }
}

private fun DrawScope.bag() {
    drawOval(Art.green, at(x = 0.26f, y = 0.12f), area(width = 0.2f, height = 0.3f))
    drawCircle(color = Art.red, radius = size.minDimension * 0.12f, center = at(x = 0.6f, y = 0.34f))
    block(color = Art.gold, x = 0.44f, y = 0.1f, width = 0.12f, height = 0.38f, corner = 0.06f)
    shape(Art.kraft) { w, h ->
        moveTo(x = w * 0.2f, y = h * 0.36f)
        lineTo(x = w * 0.8f, y = h * 0.36f)
        lineTo(x = w * 0.76f, y = h * 0.9f)
        lineTo(x = w * 0.24f, y = h * 0.9f)
        close()
    }
    shape(Art.kraftShade) { w, h ->
        moveTo(x = w * 0.66f, y = h * 0.36f)
        lineTo(x = w * 0.8f, y = h * 0.36f)
        lineTo(x = w * 0.76f, y = h * 0.9f)
        lineTo(x = w * 0.64f, y = h * 0.9f)
        close()
    }
    block(color = Art.kraftLight, x = 0.19f, y = 0.36f, width = 0.62f, height = 0.08f, corner = 0.02f)
    drawCircle(color = Art.cream, radius = size.minDimension * 0.1f, center = at(x = 0.44f, y = 0.65f))
    line(Art.kraftShade, at(x = 0.39f, y = 0.65f), at(x = 0.43f, y = 0.69f))
    line(Art.kraftShade, at(x = 0.43f, y = 0.69f), at(x = 0.5f, y = 0.61f))
}

private fun DrawScope.bowl() {
    line(Art.wood, at(x = 0.52f, y = 0.5f), at(x = 0.82f, y = 0.1f))
    line(Art.wood, at(x = 0.6f, y = 0.52f), at(x = 0.92f, y = 0.18f))
    drawOval(Art.wallShade, at(x = 0.14f, y = 0.4f), area(width = 0.72f, height = 0.22f))
    drawCircle(color = Art.green, radius = size.minDimension * 0.08f, center = at(x = 0.36f, y = 0.48f))
    drawCircle(color = Art.red, radius = size.minDimension * 0.07f, center = at(x = 0.52f, y = 0.46f))
    drawCircle(color = Art.gold, radius = size.minDimension * 0.08f, center = at(x = 0.66f, y = 0.49f))
    shape(Art.ceramic) { w, h ->
        moveTo(x = w * 0.1f, y = h * 0.51f)
        cubicTo(x1 = w * 0.3f, y1 = h * 0.6f, x2 = w * 0.7f, y2 = h * 0.6f, x3 = w * 0.9f, y3 = h * 0.51f)
        cubicTo(x1 = w * 0.86f, y1 = h * 0.76f, x2 = w * 0.7f, y2 = h * 0.88f, x3 = w * 0.5f, y3 = h * 0.88f)
        cubicTo(x1 = w * 0.3f, y1 = h * 0.88f, x2 = w * 0.14f, y2 = h * 0.76f, x3 = w * 0.1f, y3 = h * 0.51f)
        close()
    }
    block(color = Art.ceramicShade, x = 0.34f, y = 0.85f, width = 0.32f, height = 0.07f, corner = 0.03f)
    line(color = Art.ceramicLight, from = at(x = 0.19f, y = 0.64f), to = at(x = 0.33f, y = 0.79f), width = 0.035f)
}

private fun DrawScope.house() {
    block(color = Art.wood, x = 0.66f, y = 0.18f, width = 0.11f, height = 0.24f, corner = 0.01f)
    block(color = Art.wall, x = 0.2f, y = 0.46f, width = 0.6f, height = 0.44f, corner = 0.02f)
    block(color = Art.wallShade, x = 0.62f, y = 0.46f, width = 0.18f, height = 0.44f, corner = 0.01f)
    shape(Art.red) { w, h ->
        moveTo(x = w * 0.1f, y = h * 0.5f)
        lineTo(x = w * 0.5f, y = h * 0.14f)
        lineTo(x = w * 0.9f, y = h * 0.5f)
        close()
    }
    line(color = Art.redShade, from = at(x = 0.1f, y = 0.5f), to = at(x = 0.5f, y = 0.14f), width = 0.045f)
    block(color = Art.wood, x = 0.42f, y = 0.64f, width = 0.16f, height = 0.26f, corner = 0.06f)
    block(color = Art.glass, x = 0.25f, y = 0.57f, width = 0.12f, height = 0.13f, corner = 0.02f)
    block(color = Art.glass, x = 0.65f, y = 0.57f, width = 0.11f, height = 0.13f, corner = 0.02f)
}

private fun DrawScope.gift() {
    block(color = Art.red, x = 0.18f, y = 0.46f, width = 0.64f, height = 0.44f)
    block(color = Art.redShade, x = 0.62f, y = 0.46f, width = 0.2f, height = 0.44f, corner = 0.02f)
    block(color = Art.redShade, x = 0.18f, y = 0.46f, width = 0.64f, height = 0.07f, corner = 0.01f)
    block(color = Art.red, x = 0.13f, y = 0.34f, width = 0.74f, height = 0.14f, corner = 0.03f)
    block(color = Art.gold, x = 0.43f, y = 0.34f, width = 0.14f, height = 0.56f, corner = 0.01f)
    ring(color = Art.gold, topLeft = at(x = 0.27f, y = 0.17f), area = area(width = 0.22f, height = 0.18f), width = 0.065f)
    ring(color = Art.gold, topLeft = at(x = 0.51f, y = 0.17f), area = area(width = 0.22f, height = 0.18f), width = 0.065f)
    block(color = Art.goldShade, x = 0.44f, y = 0.28f, width = 0.12f, height = 0.08f, corner = 0.03f)
}

private fun DrawScope.hotDog() {
    bun(Art.bunLight) { w, h ->
        moveTo(x = w * 0.13f, y = h * 0.62f)
        cubicTo(x1 = w * 0.06f, y1 = h * 0.38f, x2 = w * 0.2f, y2 = h * 0.34f, x3 = w * 0.5f, y3 = h * 0.34f)
        cubicTo(x1 = w * 0.8f, y1 = h * 0.34f, x2 = w * 0.94f, y2 = h * 0.38f, x3 = w * 0.87f, y3 = h * 0.62f)
        close()
    }
    block(color = Art.sausageShade, x = 0.02f, y = 0.45f, width = 0.96f, height = 0.21f, corner = 0.105f)
    block(color = Art.sausage, x = 0.02f, y = 0.45f, width = 0.96f, height = 0.17f, corner = 0.085f)
    line(color = Art.sausageShine, from = at(x = 0.07f, y = 0.51f), to = at(x = 0.12f, y = 0.485f), width = 0.025f)
    val mustard =
        Path().apply {
            moveTo(size.width * MUSTARD_FROM, size.height * 0.54f)
            repeat(MUSTARD_WAVES) { index ->
                val start = MUSTARD_FROM + index * MUSTARD_STEP
                val crest = size.height * if (index % 2 == 0) 0.47f else 0.61f
                cubicTo(
                    size.width * (start + MUSTARD_STEP * 0.3f),
                    crest,
                    size.width * (start + MUSTARD_STEP * 0.7f),
                    crest,
                    size.width * (start + MUSTARD_STEP),
                    size.height * 0.54f,
                )
            }
        }
    drawPath(mustard, Art.mustard, style = Stroke(width = size.minDimension * 0.045f, cap = StrokeCap.Round))
    bun(Art.bun) { w, h ->
        moveTo(x = w * 0.11f, y = h * 0.6f)
        cubicTo(x1 = w * 0.3f, y1 = h * 0.65f, x2 = w * 0.7f, y2 = h * 0.65f, x3 = w * 0.89f, y3 = h * 0.6f)
        cubicTo(x1 = w * 0.96f, y1 = h * 0.64f, x2 = w * 0.9f, y2 = h * 0.86f, x3 = w * 0.72f, y3 = h * 0.86f)
        lineTo(x = w * 0.28f, y = h * 0.86f)
        cubicTo(x1 = w * 0.1f, y1 = h * 0.86f, x2 = w * 0.04f, y2 = h * 0.64f, x3 = w * 0.11f, y3 = h * 0.6f)
        close()
    }
    line(color = Art.bunLight, from = at(x = 0.2f, y = 0.7f), to = at(x = 0.34f, y = 0.72f), width = 0.035f)
}

private fun DrawScope.bun(
    fill: Color,
    outline: Path.(w: Float, h: Float) -> Unit,
) {
    val path = Path().apply { outline(size.width, size.height) }
    drawPath(path, fill)
    drawPath(path, Art.bunShade, style = Stroke(width = size.minDimension * 0.025f))
}

private fun DrawScope.calendar() {
    block(color = Art.metal, x = 0.15f, y = 0.2f, width = 0.74f, height = 0.7f, corner = 0.08f)
    block(color = Art.cream, x = 0.12f, y = 0.17f, width = 0.74f, height = 0.7f, corner = 0.08f)
    block(color = Art.red, x = 0.12f, y = 0.17f, width = 0.74f, height = 0.2f, corner = 0.08f)
    CALENDAR_RINGS_AT.forEach { block(color = Art.metal, x = it, y = 0.09f, width = 0.07f, height = 0.17f, corner = 0.04f) }
    repeat(CALENDAR_DAYS) { index ->
        val marked = index % 3 != 1
        block(
            color = if (marked) Art.gold else Art.blank,
            x = 0.2f + (index % CALENDAR_COLUMNS) * 0.155f,
            y = 0.45f + (index / CALENDAR_COLUMNS) * 0.19f,
            width = 0.11f,
            height = 0.13f,
            corner = 0.025f,
        )
    }
}

private fun DrawScope.coins() {
    COIN_PILES.forEach { (count, x) ->
        repeat(count) { index ->
            val y = 0.78f - index * 0.11f
            drawOval(Art.goldShade, at(x = x, y = y + 0.035f), area(width = 0.22f, height = 0.1f))
            drawOval(Art.gold, at(x, y), area(width = 0.22f, height = 0.1f))
            ring(
                color = Art.goldShine,
                topLeft = at(x = x + 0.05f, y = y + 0.022f),
                area = area(width = 0.12f, height = 0.055f),
                width = 0.01f,
            )
        }
    }
    line(color = Art.green, from = at(x = 0.34f, y = 0.14f), to = at(x = 0.78f, y = 0.48f), width = 0.055f)
    line(color = Art.green, from = at(x = 0.78f, y = 0.48f), to = at(x = 0.78f, y = 0.33f), width = 0.055f)
    line(color = Art.green, from = at(x = 0.78f, y = 0.48f), to = at(x = 0.63f, y = 0.48f), width = 0.055f)
}

private val CALENDAR_RINGS_AT = listOf(0.29f, 0.66f)

/** How many coins each pile holds and where it stands. */
private val COIN_PILES = listOf(5 to 0.12f, 3 to 0.4f, 1 to 0.68f)
private const val CALENDAR_DAYS = 8
private const val CALENDAR_COLUMNS = 4
private const val MUSTARD_FROM = 0.14f
private const val MUSTARD_STEP = 0.12f
private const val MUSTARD_WAVES = 6
