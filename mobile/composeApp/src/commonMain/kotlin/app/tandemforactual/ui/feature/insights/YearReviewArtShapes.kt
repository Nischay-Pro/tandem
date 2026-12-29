package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.tandemforactual.ui.design.theme.TandemIllustrationColors as Art

internal fun DrawScope.at(
    x: Float,
    y: Float,
): Offset = Offset(size.width * x, size.height * y)

internal fun DrawScope.area(
    width: Float,
    height: Float,
): Size = Size(size.width * width, size.height * height)

internal fun DrawScope.shape(
    color: Color,
    build: Path.(w: Float, h: Float) -> Unit,
) = drawPath(Path().apply { build(size.width, size.height) }, color)

internal fun DrawScope.block(
    color: Color,
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    corner: Float = 0.04f,
) = drawRoundRect(color, at(x, y), area(width, height), CornerRadius(size.minDimension * corner))

internal fun DrawScope.line(
    color: Color,
    from: Offset,
    to: Offset,
    width: Float = 0.03f,
) = drawLine(color, from, to, size.minDimension * width, StrokeCap.Round)

internal fun DrawScope.ring(
    color: Color,
    topLeft: Offset,
    area: Size,
    width: Float,
) = drawOval(color, topLeft, area, style = Stroke(size.minDimension * width))

internal fun DrawScope.steam() {
    STEAM_AT.forEach { x ->
        val curl =
            Path().apply {
                moveTo(size.width * x, size.height * 0.29f)
                cubicTo(
                    size.width * (x - 0.09f),
                    size.height * 0.21f,
                    size.width * (x + 0.09f),
                    size.height * 0.16f,
                    size.width * x,
                    size.height * 0.07f,
                )
            }
        drawPath(curl, Art.steam, style = Stroke(width = size.minDimension * 0.035f, cap = StrokeCap.Round))
    }
}

internal fun DrawScope.groundShadow(ink: Color) {
    drawOval(ink.copy(alpha = SHADOW_ALPHA), at(x = 0.14f, y = 0.86f), area(width = 0.72f, height = 0.1f))
}

private const val SHADOW_ALPHA = 0.16f
private val STEAM_AT = listOf(0.38f, 0.54f)
