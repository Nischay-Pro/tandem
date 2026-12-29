package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemBrandPurple
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemScenery

/**
 * The village, snowy where the season is, the Christmas tree or plain trees, and the tandem on its road. Everything is
 * sized to this canvas, so nothing above it can be reached however tall the words get.
 */
internal fun DrawScope.drawPosterVillage(
    scenery: TandemScenery,
    scene: YearReviewSceneColors,
    style: YearReviewPosterStyle,
) {
    val christmas = style == YearReviewPosterStyle.CHRISTMAS
    val road = size.height - GROUND.toPx()
    val snow = scenery.snowflake
    val snowy = scenery.snow > 0f

    fun covered(
        color: Color,
        share: Float,
    ) = if (snowy) lerp(color, snow, share) else color
    drift(covered(scenery.farHill, FAR_SNOW), left = 0.5f, crest = 0.2f, right = 0.45f)
    drift(covered(scenery.middleHill, MIDDLE_SNOW), left = 0.55f, crest = 0.75f, right = 0.5f)
    HOUSES.forEach { (across, down) -> drawHouse(scenery, Offset(size.width * across, size.height * down), alpha = 1f) }
    drawRect(covered(scenery.frontHill, GROUND_SNOW), Offset(0f, road), Size(size.width, size.height - road))
    drawLine(covered(scenery.road, ROAD_SNOW), Offset(0f, road), Offset(size.width, road), ROAD_WIDTH.toPx())
    val treeHeight = minOf(TREE_HEIGHT.toPx(), road * TREE_SHARE)
    val treeFoot = road + ROAD_WIDTH.toPx()
    if (christmas) {
        drawChristmasTree(scenery, Offset(size.width * TREE_AT, treeFoot), treeHeight)
    } else {
        FIRS.forEachIndexed { index, (across, share) ->
            drawTree(scenery, Offset(size.width * across, treeFoot), treeHeight * share, alpha = 1f, index)
        }
    }
    val width = minOf(BIKE_WIDTH.toPx(), (road - BIKE_HEADROOM.toPx()) / BIKE_TALL)
    if (width > 0f) {
        drawStandingBicycle(
            Offset(size.width * BIKE_AT, road),
            width,
            distance = 0f,
            backwards = false,
            TandemBrandPurple,
            scene,
            festive = christmas,
            saving = true,
        )
    }
    repeat(if (snowy) FLAKES else 0) { index ->
        val at = Offset(yearReviewScatter(index, salt = 21) * size.width, yearReviewScatter(index, salt = 22) * size.height)
        drawCircle(snow, FLAKE.toPx() * (FLAKE_FLOOR + yearReviewScatter(index, salt = 23)), at, alpha = FLAKE_ALPHA)
    }
}

/** A snow bank across the whole width, its edge heights given as shares of the canvas from the top. */
private fun DrawScope.drift(
    color: Color,
    left: Float,
    crest: Float,
    right: Float,
) {
    val path =
        Path().apply {
            moveTo(0f, size.height * left)
            quadraticTo(size.width / 2f, size.height * crest, size.width, size.height * right)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    drawPath(path, color)
}

private fun DrawScope.drawChristmasTree(
    scenery: TandemScenery,
    base: Offset,
    height: Float,
) {
    drawLine(TandemIllustrationColors.wood, base, base - Offset(0f, height * TRUNK_TALL), height * TRUNK_WIDE)
    TIERS.forEach { (top, bottom, half) ->
        val branch =
            Path().apply {
                moveTo(base.x, base.y - height * top)
                lineTo(base.x + height * half, base.y - height * bottom)
                lineTo(base.x - height * half, base.y - height * bottom)
                close()
            }
        drawPath(branch, TandemIllustrationColors.green)
        val edge = base.y - height * (bottom + 0.05f)
        val garland =
            Path().apply {
                moveTo(base.x - height * half * 0.7f, edge - height * 0.04f)
                quadraticTo(base.x, edge + height * 0.04f, base.x + height * half * 0.7f, edge - height * 0.04f)
            }
        drawPath(garland, TandemIllustrationColors.gold, style = Stroke(height * GARLAND, cap = StrokeCap.Round))
    }
    LIGHTS.forEachIndexed { index, (across, up) ->
        val color = if (index % 2 == 0) TandemIllustrationColors.red else scenery.window
        val at = base + Offset(height * across, -height * up)
        drawCircle(color, height * LIGHT_GLOW, at, alpha = LIGHT_GLOW_ALPHA)
        drawCircle(color, height * LIGHT, at)
    }
    COIN_BAUBLES.forEach { (across, up) -> drawCoin(base + Offset(height * across, -height * up), height * COIN) }
    drawStar(base - Offset(0f, height), height * STAR)
}

/** A plain gold coin: no sign on it, as the currency is anyone's. */
private fun DrawScope.drawCoin(
    center: Offset,
    radius: Float,
) {
    drawCircle(TandemIllustrationColors.gold, radius, center)
    drawCircle(TandemIllustrationColors.goldShade, radius * COIN_RIM, center, style = Stroke(radius * COIN_RIM_WIDTH))
    drawCircle(TandemIllustrationColors.goldShine, radius * COIN_GLINT, center - Offset(radius, radius) * COIN_GLINT)
}

private fun DrawScope.drawStar(
    center: Offset,
    reach: Float,
) {
    drawCircle(TandemIllustrationColors.goldShine, reach * STAR_GLOW, center, alpha = STAR_GLOW_ALPHA)
    val star =
        Path().apply {
            moveTo(center.x, center.y - reach)
            STAR_POINTS.forEach { (x, y) -> lineTo(center.x + x * reach, center.y + y * reach) }
            close()
        }
    drawPath(star, TandemIllustrationColors.goldShine)
}

private val GROUND = 14.dp
private val ROAD_WIDTH = 8.dp
private val TREE_HEIGHT = 132.dp
private val BIKE_WIDTH = 180.dp
private val BIKE_HEADROOM = 4.dp
private val FLAKE = 1.5.dp
private const val FAR_SNOW = 0.25f
private const val MIDDLE_SNOW = 0.45f
private const val GROUND_SNOW = 0.75f
private const val ROAD_SNOW = 0.35f
private const val TREE_SHARE = 0.88f
private const val TREE_AT = 0.85f
private val FIRS = listOf(0.92f to 0.68f, 0.81f to 0.9f)
private const val BIKE_AT = 0.42f

/** The bicycle's height in Santa hats, as a share of its width. */
private const val BIKE_TALL = 0.83f
private const val FLAKES = 36
private const val FLAKE_ALPHA = 0.7f
private const val FLAKE_FLOOR = 0.5f
private const val TRUNK_TALL = 0.2f
private const val TRUNK_WIDE = 0.1f
private const val GARLAND = 0.015f
private const val LIGHT = 0.028f
private const val LIGHT_GLOW = 0.06f
private const val LIGHT_GLOW_ALPHA = 0.25f
private const val COIN = 0.05f
private const val COIN_RIM = 0.65f
private const val COIN_RIM_WIDTH = 0.22f
private const val COIN_GLINT = 0.22f
private const val STAR = 0.1f
private const val STAR_GLOW = 1.6f
private const val STAR_GLOW_ALPHA = 0.22f
private val HOUSES = listOf(0.07f to 0.72f, 0.17f to 0.68f, 0.66f to 0.69f)

/** Top, bottom and half width of each tier, as shares of the tree's height. */
private val TIERS = listOf(Triple(0.62f, 0.12f, 0.34f), Triple(0.79f, 0.36f, 0.27f), Triple(0.94f, 0.58f, 0.2f))
private val LIGHTS =
    listOf(
        0.08f to 0.19f,
        -0.04f to 0.34f,
        -0.14f to 0.46f,
        0.02f to 0.57f,
        -0.09f to 0.68f,
        0f to 0.83f,
    )
private val COIN_BAUBLES = listOf(-0.18f to 0.22f, 0.21f to 0.21f, 0.11f to 0.43f, 0.08f to 0.69f)
private val STAR_POINTS =
    listOf(
        0.24f to -0.32f,
        0.95f to -0.31f,
        0.38f to 0.12f,
        0.59f to 0.81f,
        0f to 0.4f,
        -0.59f to 0.81f,
        -0.38f to 0.12f,
        -0.95f to -0.31f,
        -0.24f to -0.32f,
    )
