package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemIllustrationColors

/** A Santa hat on a rider's [head], in the bicycle's own units. */
internal fun DrawScope.drawSantaHat(head: Offset) {
    val hat =
        Path().apply {
            moveTo(head.x - 6f, head.y - 3f)
            quadraticTo(head.x - 3f, head.y - 14f, head.x - 12f, head.y - 10f)
            quadraticTo(head.x + 3f, head.y - 16f, head.x + 6.5f, head.y - 3f)
            close()
        }
    drawPath(hat, TandemIllustrationColors.red)
    drawLine(
        color = TandemIllustrationColors.cream,
        start = head + Offset(x = -6f, y = -3.5f),
        end = head + Offset(x = 6.5f, y = -3.5f),
        strokeWidth = 3f,
        cap = StrokeCap.Round,
    )
    drawCircle(color = TandemIllustrationColors.cream, radius = 2.4f, center = head + Offset(x = -12f, y = -9.5f))
}

/** A piggy bank between two wrapped presents in the front basket, in the bicycle's own units. */
internal fun DrawScope.drawBasketPresents() {
    present(Offset(x = 24f, y = -56f), Size(width = 8f, height = 13f), TandemIllustrationColors.green)
    present(Offset(x = 45f, y = -52f), Size(width = 7f, height = 9f), TandemIllustrationColors.ceramic)
    drawPiggyBank()
}

/** Facing the way the bicycle does, a coin halfway into its slot. */
internal fun DrawScope.drawPiggyBank() {
    val coin = Offset(x = 35f, y = -59f)
    drawCircle(TandemIllustrationColors.gold, radius = 4.2f, center = coin)
    drawCircle(TandemIllustrationColors.goldShade, radius = 2.6f, center = coin, style = Stroke(width = 1f))
    val ear =
        Path().apply {
            moveTo(39f, -54f)
            lineTo(42.5f, -60f)
            lineTo(45f, -53f)
            close()
        }
    drawPath(ear, PIG_SHADE)
    drawOval(PIG, Offset(x = 27f, y = -57f), Size(width = 20f, height = 16f))
    drawLine(
        PIG_SHADE,
        Offset(x = 32f, y = -56f),
        Offset(x = 38f, y = -56f),
        strokeWidth = 1.4f,
        cap = StrokeCap.Round,
    )
    drawOval(PIG_SHADE, Offset(x = 43.5f, y = -52f), Size(width = 6f, height = 7f))
    drawCircle(TandemIllustrationColors.redShade, radius = 0.7f, center = Offset(x = 45.6f, y = -48.5f))
    drawCircle(TandemIllustrationColors.redShade, radius = 0.7f, center = Offset(x = 47.6f, y = -48.5f))
    drawCircle(TandemBicycle.lineOnLight, radius = 1.2f, center = Offset(x = 41f, y = -51f))
}

private fun DrawScope.present(
    corner: Offset,
    size: Size,
    paper: Color,
) {
    val middle = corner.x + size.width / 2f
    drawRect(paper, corner, size)
    drawLine(TandemIllustrationColors.gold, Offset(middle, corner.y), Offset(middle, corner.y + size.height), strokeWidth = 1.6f)
    drawCircle(color = TandemIllustrationColors.gold, radius = 1.4f, center = Offset(middle - BOW, corner.y - 1f))
    drawCircle(color = TandemIllustrationColors.gold, radius = 1.4f, center = Offset(middle + BOW, corner.y - 1f))
}

private const val BOW = 1.4f

/** Pink, mixed from the bicycle's scarf and its white. */
private val PIG = lerp(TandemBicycle.scarf, TandemBicycle.lineOnDark, 0.5f)
private val PIG_SHADE = lerp(TandemBicycle.scarf, TandemBicycle.lineOnDark, 0.25f)
