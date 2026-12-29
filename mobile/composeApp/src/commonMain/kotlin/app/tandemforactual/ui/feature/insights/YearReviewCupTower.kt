@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A tower beside what it is compared with, both to one scale. The pieces are drawn large enough to read, so there are
 * fewer than were counted; the height is what is true. Decoration only.
 */
@Composable
internal fun YearReviewTower(
    piece: YearReviewPiece,
    count: Long,
    heightCm: Long,
    beside: YearReviewBeside?,
    modifier: Modifier = Modifier,
) {
    val shadow = yearReviewScene.content
    val outline = yearReviewScene.secondary
    Canvas(modifier) {
        val ground = size.height - GROUND.toPx()
        val whale = beside?.silhouette == YearReviewSilhouette.WHALE
        val each = piece.drawnHeight.toPx()
        val perCm =
            if (beside == null) {
                minOf(ground, count * each) / heightCm
            } else {
                val tallest = ground / maxOf(heightCm, beside.heightCm)
                if (whale) minOf(tallest, size.width * WHALE_SHARE / beside.heightCm) else tallest
            }
        val height = heightCm * perCm
        val at = size.width * (if (beside == null) CENTRE else TOWER_AT)
        val half = CUP_WIDE.toPx()
        hill(ground, from = if (whale) WHALE_HILL_FROM else HILL_FROM, until = HILL_UNTIL)
        drawOval(
            shadow,
            Offset(at - half, ground - half * SHADOW_HALF_TALL),
            Size(half * 2, half * SHADOW_HALF_TALL * 2),
            alpha = SHADOW_ALPHA,
        )
        val drawn = (height / each).roundToInt().coerceAtLeast(1).coerceAtMost(count.coerceAtMost(MOST_DRAWN).toInt())
        tower(piece, Offset(at, ground), height, drawn)
        if (beside == null) return@Canvas
        val reach = beside.heightCm * perCm
        val foot = Offset(size.width * LANDMARK_AT, ground)
        when (beside.silhouette) {
            YearReviewSilhouette.HOOP -> hoop(foot, reach)
            YearReviewSilhouette.GIRAFFE -> giraffe(clearOfTower(foot, at - half, reach * GIRAFFE_AHEAD), reach)
            YearReviewSilhouette.WHALE -> whale(Offset((at - half - reach).coerceAtLeast(0f), ground), reach)
            else -> landmark(beside.silhouette, foot, reach, outline)
        }
    }
}

/** [foot], or far enough back that a figure reaching [ahead] of it stops short of the tower at [edge]. */
private fun clearOfTower(
    foot: Offset,
    edge: Float,
    ahead: Float,
): Offset = Offset(minOf(foot.x, edge - ahead), foot.y)

/** A soft rise under both, level on top so each stands on the same line; [from] and [until] are shares of the width. */
private fun DrawScope.hill(
    ground: Float,
    from: Float,
    until: Float,
) {
    val left = size.width * from
    val right = size.width * until
    val slope = size.width * HILL_SLOPE
    val path =
        Path().apply {
            moveTo(left - slope, size.height)
            quadraticTo(left - slope / 2, ground, left, ground)
            lineTo(right, ground)
            quadraticTo(right + slope / 2, ground, right + slope, size.height)
            close()
        }
    drawPath(path, TandemIllustrationColors.green, alpha = HILL_ALPHA)
}

/** [count] pieces, one centred on the one below with the slightest sway, [height] tall from [base]. */
private fun DrawScope.tower(
    piece: YearReviewPiece,
    base: Offset,
    height: Float,
    count: Int,
) {
    val each = height / count
    repeat(count) { index ->
        val sway = sin(index * SWAY_STEP) * SWAY.toPx() * index / count
        val foot = Offset(base.x + sway, base.y - index * each)
        when (piece) {
            YearReviewPiece.CUP -> paperCup(foot, minOf(each, piece.drawnHeight.toPx()) * CUP_WIDTH_SHARE, each)
            YearReviewPiece.COIN -> coin(foot, each)
        }
    }
}

private fun DrawScope.coin(
    base: Offset,
    tall: Float,
) {
    val wide = COIN_WIDE.toPx()
    val corner = Offset(base.x - wide / 2, base.y - tall)
    drawRoundRect(TandemIllustrationColors.gold, corner, Size(wide, tall), CornerRadius(tall / 2))
    drawRoundRect(TandemIllustrationColors.goldShade, corner, Size(wide, tall), CornerRadius(tall / 2), style = Stroke(EDGE.toPx()))
}

/** A tapered white cup with a brown sleeve and a flat lid, standing on [base]. */
private fun DrawScope.paperCup(
    base: Offset,
    wide: Float,
    tall: Float,
) {
    val lid = tall * LID_SHARE
    val body = tall - lid
    val top = base.y - body

    fun band(
        from: Float,
        to: Float,
    ): Path {
        val lower = wide / 2 * (NARROWING + (1f - NARROWING) * from)
        val upper = wide / 2 * (NARROWING + (1f - NARROWING) * to)
        return Path().apply {
            moveTo(base.x - lower, base.y - body * from)
            lineTo(base.x + lower, base.y - body * from)
            lineTo(base.x + upper, base.y - body * to)
            lineTo(base.x - upper, base.y - body * to)
            close()
        }
    }
    drawPath(band(from = 0f, to = 1f), TandemIllustrationColors.cream)
    drawPath(band(from = SLEEVE_FROM, to = SLEEVE_TO), TandemIllustrationColors.kraft)
    drawPath(band(from = 0f, to = 1f), TandemIllustrationColors.metal, style = Stroke(EDGE.toPx()))
    val rim = wide * LID_OVERHANG
    drawRect(TandemIllustrationColors.blank, Offset(base.x - rim / 2, top - lid), Size(rim, lid))
    drawRect(TandemIllustrationColors.metal, Offset(base.x - rim / 2, top - lid), Size(rim, lid), style = Stroke(EDGE.toPx()))
}

/** A giraffe facing the tower and looking up at it, [tall] to the tips of its horns. */
private fun DrawScope.giraffe(
    base: Offset,
    tall: Float,
) {
    val unit = tall / FIGURE_UNITS

    fun at(
        x: Float,
        y: Float,
    ) = base + Offset(x, -y) * unit

    fun limb(
        from: Offset,
        to: Offset,
        width: Float,
    ) = drawLine(TandemIllustrationColors.bun, from, to, width * unit)

    fun oval(
        corner: Offset,
        width: Float,
        height: Float,
    ) = drawOval(TandemIllustrationColors.bun, corner, Size(width, height) * unit)
    GIRAFFE_LEGS.forEach { (hip, hoof) -> limb(at(hip, y = HIP_HEIGHT), at(hoof, y = 0f), width = 4f) }
    limb(at(x = -18f, y = 45f), at(x = -25f, y = 26f), width = 1.5f)
    oval(at(x = -20f, y = 52f), width = 40f, height = 22f)
    limb(at(x = 11f, y = 46f), at(x = 24f, y = 86f), width = 9f)
    oval(at(x = 18f, y = 93f), width = 19f, height = 10f)
    limb(at(x = 23f, y = 90f), at(x = 20f, y = 99f), width = 2f)
    limb(at(x = 27f, y = 91f), at(x = 26f, y = 100f), width = 2f)
    GIRAFFE_SPOTS.forEach { (spot, radius) ->
        drawCircle(TandemIllustrationColors.kraftShade, radius * unit, at(spot.x, spot.y))
    }
    drawCircle(TandemIllustrationColors.metal, EYE * unit, at(x = 29f, y = 90f))
}

/** A basketball hoop on its pole, [tall] to the rim, the rim turned towards the tower. */
private fun DrawScope.hoop(
    base: Offset,
    tall: Float,
) {
    val unit = tall / FIGURE_UNITS

    fun at(
        x: Float,
        y: Float,
    ) = base + Offset(x, -y) * unit
    val board = at(x = -8f, y = 130f)
    val boardSize = Size(BOARD_WIDE, BOARD_TALL) * unit
    drawLine(TandemIllustrationColors.metal, at(x = -8f, y = 0f), at(x = -8f, y = 108f), POLE * unit)
    drawRect(TandemIllustrationColors.cream, board, boardSize)
    drawRect(TandemIllustrationColors.metal, board, boardSize, style = Stroke(EDGE.toPx()))
    drawLine(TandemIllustrationColors.red, at(x = 0f, y = 100f), at(x = 30f, y = 100f), POLE * unit)
    NET.forEach { (top, bottom) ->
        drawLine(TandemIllustrationColors.metal, at(top, y = RIM), at(bottom, y = NET_FOOT), EDGE.toPx())
    }
    drawCircle(TandemIllustrationColors.tea, BALL * unit, at(x = 28f, y = 10f))
}

/** A blue whale lying along the ground from [base], [long] from tail to nose, its nose towards the tower. */
private fun DrawScope.whale(
    base: Offset,
    long: Float,
) {
    val unit = long / FIGURE_UNITS

    fun x(value: Float) = base.x + value * unit

    fun y(value: Float) = base.y - value * unit
    val body =
        Path().apply {
            moveTo(x(value = 100f), y(value = 8f))
            cubicTo(x(value = 98f), y(value = 24f), x(value = 60f), y(value = 26f), x(value = 14f), y(value = 8f))
            lineTo(x(value = 0f), y(value = 18f))
            quadraticTo(x(value = 6f), y(value = 8f), x(value = 0f), y(value = 0f))
            lineTo(x(value = 14f), y(value = 5f))
            cubicTo(x(value = 50f), y(value = -2f), x(value = 92f), y(value = -2f), x(value = 100f), y(value = 8f))
            close()
        }
    drawPath(body, TandemIllustrationColors.ceramic)
    val belly = Offset(x(value = 60f), y(value = 4f))
    drawLine(TandemIllustrationColors.ceramicLight, belly, Offset(x(value = 99f), y(value = 7f)), BELLY * unit)
    drawCircle(TandemIllustrationColors.cream, EYE * unit, Offset(x(value = 85f), y(value = 12f)))
}

private val GROUND = 12.dp
private val CUP_WIDE = 17.dp
private val COIN_WIDE = 26.dp
private val SWAY = 2.dp
private val EDGE = 1.dp
private const val SWAY_STEP = 1.3f
private const val MOST_DRAWN = 200L
private const val CUP_WIDTH_SHARE = 0.9f
private const val LID_SHARE = 0.17f
private const val LID_OVERHANG = 1.12f
private const val NARROWING = 0.68f
private const val SLEEVE_FROM = 0.28f
private const val SLEEVE_TO = 0.68f
private const val CENTRE = 0.5f
private const val TOWER_AT = 0.62f
private const val LANDMARK_AT = 0.43f
private const val HILL_FROM = 0.3f
private const val WHALE_HILL_FROM = 0.08f
private const val HILL_UNTIL = 0.68f
private const val HILL_SLOPE = 0.14f
private const val HILL_ALPHA = 0.55f
private const val WHALE_SHARE = 0.55f
private const val SHADOW_ALPHA = 0.16f
private const val FIGURE_UNITS = 100f
private const val SHADOW_HALF_TALL = 0.16f
private const val HIP_HEIGHT = 40f

/** How far the giraffe's nose is ahead of its feet, as a share of its height. */
private const val GIRAFFE_AHEAD = 0.37f
private const val EYE = 1.6f
private const val POLE = 4f
private const val BOARD_WIDE = 8f
private const val BOARD_TALL = 36f
private const val RIM = 100f
private const val NET_FOOT = 80f
private const val BALL = 10f
private const val BELLY = 2.5f

/** Where each cord of the net leaves the rim and where it ends. */
private val NET = listOf(2f to 8f, 10f to 13f, 20f to 17f, 28f to 22f)
private val GIRAFFE_LEGS = listOf(-15f to -18f, -8f to -7f, 8f to 7f, 15f to 18f)
private val GIRAFFE_SPOTS =
    listOf(
        Offset(-11f, 44f) to 3.5f,
        Offset(-1f, 39f) to 3f,
        Offset(8f, 45f) to 3.5f,
        Offset(-3f, 48f) to 2.2f,
        Offset(15f, 57f) to 2.6f,
        Offset(19f, 69f) to 2.4f,
        Offset(22f, 79f) to 2f,
    )
