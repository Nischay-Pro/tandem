@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import kotlin.math.sqrt

/**
 * How tall a place's shop stands against the first place's, 0 to 1: it grows with the root of the amount from a height
 * that still reads. With amounts hidden every shop stands the same.
 */
internal fun yearReviewShopHeight(
    amountMinor: Long,
    largestMinor: Long,
    hidden: Boolean,
): Float =
    if (hidden) {
        SHOP_HIDDEN_HEIGHT
    } else {
        SHOP_SMALLEST_HEIGHT + (1f - SHOP_SMALLEST_HEIGHT) * sqrt(yearReviewFraction(amountMinor, largestMinor))
    }

/** What one shop looks like: whose it is, its category's colour, and its place, which varies the details. */
internal data class YearReviewShopLook(
    val name: String,
    val rank: Int,
    val color: Color,
    val category: YearReviewCategory?,
)

/** A shop front with the merchant's sign on its fascia. */
@Composable
internal fun YearReviewShop(
    state: AppState,
    look: YearReviewShopLook,
    size: DpSize,
    modifier: Modifier = Modifier,
) {
    val scenery = yearReviewScene.scenery
    val dim = if (scenery.dark) lerp(TandemIllustrationColors.cream, scenery.skyTop, NIGHT_DIM) else TandemIllustrationColors.cream
    val sign = (size.height * SIGN_SHARE).coerceIn(SMALLEST_SIGN, LARGEST_SIGN)
    Box(modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            drawShopWalls(look, dim)
            drawShopFront(look, dim)
            drawShopAwning(look, dim)
        }
        Box(Modifier.align(Alignment.TopCenter).offset(y = size.height * FASCIA_MIDDLE - sign / 2)) {
            YearReviewPayeeDisc(state, look.name, look.rank, sign, look.color, look.category)
        }
    }
}

/** A point at these shares of the drawing's width and height. */
private fun DrawScope.spot(
    x: Float,
    y: Float,
) = Offset(size.width * x, size.height * y)

/** The walls, the roof in one of three shapes, and the fascia board that carries the sign. */
private fun DrawScope.drawShopWalls(
    look: YearReviewShopLook,
    cream: Color,
) {
    val wall = lerp(look.color, cream, WALL_PALE)
    val roof = lerp(look.color, TandemIllustrationColors.wood, ROOF_DEEP)
    drawRect(wall, spot(x = WALL_INSET, y = ROOF_BOTTOM), area(width = 1f - 2 * WALL_INSET, height = 1f - ROOF_BOTTOM))
    when (look.rank % ROOF_SHAPES) {
        0 -> {
            val gable = Path()
            gable.moveTo(0f, size.height * ROOF_BOTTOM)
            gable.lineTo(size.width / 2, 0f)
            gable.lineTo(size.width, size.height * ROOF_BOTTOM)
            gable.close()
            drawPath(gable, roof)
        }

        1 -> {
            drawRect(roof, spot(x = 0f, y = ROOF_BOTTOM / 2), area(width = 1f, height = ROOF_BOTTOM / 2))
            drawRect(wall, spot(x = 0.3f, y = 0f), area(width = 0.4f, height = ROOF_BOTTOM / 2))
        }

        else -> {
            val crown = CornerRadius(size.height * ROOF_BOTTOM)
            drawRoundRect(roof, spot(x = 0f, y = 0f), area(width = 1f, height = ROOF_BOTTOM * 1.6f), crown)
            drawRect(wall, spot(x = WALL_INSET, y = ROOF_BOTTOM), area(width = 1f - 2 * WALL_INSET, height = ROOF_BOTTOM))
        }
    }
    val board = area(width = FASCIA_WIDTH, height = FASCIA_HEIGHT)
    drawRoundRect(look.color, spot(x = (1f - FASCIA_WIDTH) / 2, y = FASCIA_TOP), board, CornerRadius(4.dp.toPx()))
}

/** The display window, the door on one side or the other, and a potted plant at two doors of every three. */
private fun DrawScope.drawShopFront(
    look: YearReviewShopLook,
    cream: Color,
) {
    val doorLeft = look.rank % 2 == 0
    val glass = lerp(TandemIllustrationColors.glass, cream, GLASS_SHEEN)
    val pane = area(width = 0.46f, height = 0.24f)
    val window = spot(x = if (doorLeft) 0.42f else 0.12f, y = FRONT_TOP)
    val frame = 2.dp.toPx()
    drawRect(cream, window - Offset(frame, frame), Size(pane.width + 2 * frame, pane.height + 2 * frame))
    drawRect(glass, window, pane)
    drawLine(cream, window + Offset(pane.width / 2, 0f), window + Offset(pane.width / 2, pane.height), frame)
    val door = spot(x = if (doorLeft) 0.12f else 0.66f, y = FRONT_TOP)
    val leaf = area(width = DOOR_WIDTH, height = 1f - FRONT_TOP)
    drawRect(lerp(look.color, TandemIllustrationColors.wood, DOOR_DEEP), door, leaf)
    drawRect(glass, door + Offset(leaf.width / DOOR_PARTS, frame), Size(leaf.width * (DOOR_PARTS - 2) / DOOR_PARTS, leaf.height / 2))
    val knob = if (doorLeft) leaf.width - 2 * frame else 2 * frame
    drawCircle(TandemIllustrationColors.gold, frame, door + Offset(knob, leaf.height * KNOB_DROP))
    if (look.rank % ROOF_SHAPES != 0) drawShopPlant(spot(x = if (doorLeft) 0.37f else 0.63f, y = 1f))
}

private fun DrawScope.drawShopPlant(base: Offset) {
    val pot = area(width = 0.07f, height = 0.07f)
    drawCircle(TandemIllustrationColors.green, radius = pot.width * 0.8f, base - Offset(0f, pot.height + pot.width / 2))
    drawRect(TandemIllustrationColors.kraftShade, base - Offset(pot.width / 2, pot.height), pot)
}

/** A striped awning with a scalloped hem, in more or fewer stripes from shop to shop. */
private fun DrawScope.drawShopAwning(
    look: YearReviewShopLook,
    cream: Color,
) {
    val stripes = FEWEST_STRIPES + 2 * (look.rank % ROOF_SHAPES)
    val stripe = size.width / stripes
    val top = size.height * AWNING_TOP
    val drop = size.height * AWNING_DROP
    val hem = Size(stripe, stripe * 2 / 3)
    repeat(stripes) { index ->
        val color = if (index % 2 == 0) look.color else cream
        val left = index * stripe
        drawRect(color, Offset(left, top), Size(stripe, drop))
        drawArc(color, startAngle = 0f, sweepAngle = 180f, useCenter = true, Offset(left, top + drop - hem.height / 2), hem)
    }
    drawLine(TandemIllustrationColors.metal, Offset(0f, top), Offset(size.width, top), 2.dp.toPx())
}

/** The paving a row of shops stands on. */
@Composable
internal fun YearReviewPavement() {
    val scenery = yearReviewScene.scenery
    val slab = lerp(scenery.road, scenery.roadLine, PAVEMENT_PALE)
    Canvas(Modifier.fillMaxWidth().height(PAVEMENT)) {
        drawRoundRect(slab, size = size, cornerRadius = CornerRadius(3.dp.toPx()))
        drawLine(scenery.road, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx())
        var at = JOINT.toPx()
        while (at < size.width) {
            drawLine(scenery.road, Offset(at, 0f), Offset(at - size.height / 2, size.height), 1.dp.toPx())
            at += JOINT.toPx()
        }
    }
}

/** Summer around the first place's shop: a tree on either side, and [bunting] overhead for a clearly good year. */
@Composable
internal fun YearReviewStreetTrimmings(
    bunting: Boolean,
    modifier: Modifier = Modifier,
) {
    val scenery = yearReviewScene.scenery
    val flags = List(FLAG_COLORS) { yearReviewItemColor(it) }
    // Lifted towards the text colour, so that the string shows against a night sky too.
    val cord = lerp(scenery.trunk, yearReviewScene.content, CORD_LIFT)
    Canvas(if (bunting) modifier.testTag(YEAR_REVIEW_BUNTING_TAG) else modifier) {
        drawTree(scenery, spot(x = 0.09f, y = 1f), size.height * TALL_TREE, 1f, 0)
        drawTree(scenery, spot(x = 0.91f, y = 1f), size.height * SHORT_TREE, 1f, 1)
        if (!bunting) return@Canvas
        val string = Path()
        string.moveTo(0f, 0f)
        string.quadraticTo(size.width / 2, size.height * BUNTING_SAG * 2, size.width, 0f)
        drawPath(string, cord, style = Stroke(1.dp.toPx()))
        val half = FLAG_HALF.toPx()
        repeat(FLAGS) { index ->
            val t = (2 * index + 1) / (2f * FLAGS)
            val x = size.width * t
            val y = size.height * BUNTING_SAG * 2 * 2 * t * (1f - t)
            val flag = Path()
            flag.moveTo(x - half, y)
            flag.lineTo(x + half, y)
            flag.lineTo(x, y + half * 2)
            flag.close()
            drawPath(flag, flags[index % flags.size])
        }
    }
}

/** A street lamp standing between two shops. */
@Composable
internal fun YearReviewStreetLamp(modifier: Modifier = Modifier) {
    val post = lerp(TandemIllustrationColors.metal, yearReviewScene.scenery.trunk, POST_TRUNK)
    Canvas(modifier) {
        val glow = spot(x = 0.5f, y = LAMP_HEIGHT)
        val cap = Size(LAMP_WIDTH.toPx(), 3.dp.toPx())
        drawLine(post, spot(x = 0.5f, y = 1f), glow, cap.height)
        drawCircle(TandemIllustrationColors.goldShine, radius = cap.width * 0.4f, glow)
        drawRect(post, glow - Offset(cap.width / 2, cap.width / 2), cap)
    }
}

internal const val YEAR_REVIEW_BUNTING_TAG = "year-review-bunting"

private const val SHOP_SMALLEST_HEIGHT = 0.35f
private const val SHOP_HIDDEN_HEIGHT = 0.75f
private const val ROOF_BOTTOM = 0.14f
private const val ROOF_SHAPES = 3
private const val FASCIA_TOP = 0.17f
private const val FASCIA_WIDTH = 0.82f
private const val FASCIA_HEIGHT = 0.32f
private const val FASCIA_MIDDLE = FASCIA_TOP + FASCIA_HEIGHT / 2
private const val AWNING_TOP = 0.52f
private const val FRONT_TOP = 0.69f
private const val SIGN_SHARE = 0.34f
private const val WALL_PALE = 0.62f
private const val WALL_INSET = 0.04f
private const val GLASS_SHEEN = 0.15f
private const val DOOR_WIDTH = 0.22f
private const val DOOR_PARTS = 5
private const val KNOB_DROP = 0.6f
private const val AWNING_DROP = 0.1f
private const val TALL_TREE = 0.56f
private const val SHORT_TREE = 0.44f
private const val POST_TRUNK = 0.3f
private const val LAMP_HEIGHT = 0.3f
private const val ROOF_DEEP = 0.45f
private const val DOOR_DEEP = 0.5f
private const val NIGHT_DIM = 0.3f
private const val FEWEST_STRIPES = 5
private const val PAVEMENT_PALE = 0.5f
private const val FLAGS = 13
private const val FLAG_COLORS = 4
private const val CORD_LIFT = 0.45f
private const val BUNTING_SAG = 0.08f
private val SMALLEST_SIGN = 26.dp
private val LARGEST_SIGN = 52.dp
private val PAVEMENT = 8.dp
private val JOINT = 28.dp
private val FLAG_HALF = 5.dp
private val LAMP_WIDTH = 16.dp
