package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemScenery

/** Where the picture's moon or sun hangs, and how large it and Santa's team are drawn. */
internal class YearReviewPosterMoon(
    val across: Float,
    val down: Dp,
    val scale: Float,
) {
    val radius: Dp get() = MOON_RADIUS * scale
    val halo: Dp get() = radius * MOON_GLOW
}

/** With amounts the title sits high, so the moon goes smaller and beside the year. */
internal fun yearReviewPosterMoon(withAmounts: Boolean): YearReviewPosterMoon =
    if (withAmounts) {
        YearReviewPosterMoon(across = 0.85f, down = 40.dp, scale = 0.75f)
    } else {
        YearReviewPosterMoon(across = 0.73f, down = 44.dp, scale = 0.88f)
    }

/** A big moon, at Christmas with Santa passing in front of it. The stars up here stay above the words. */
internal fun DrawScope.drawPosterMoon(
    scenery: TandemScenery,
    style: YearReviewPosterStyle,
    place: YearReviewPosterMoon,
) {
    drawStars(scenery, seconds = 0f, top = 0f)
    val moon = Offset(size.width * place.across, place.down.toPx())
    val radius = place.radius.toPx()
    drawCircle(scenery.sun, place.halo.toPx(), moon, alpha = GLOW_ALPHA)
    drawCircle(scenery.sun, radius, moon)
    CRATERS.forEach { (at, share) -> drawCircle(scenery.trunk, radius * share, moon + at * radius, alpha = CRATER_ALPHA) }
    if (style == YearReviewPosterStyle.CHRISTMAS) {
        drawStandingSleigh(moon - Offset(SLEIGH_LEAD.toPx() * place.scale, 0f), SLEIGH_UNIT.toPx() * place.scale)
    }
}

private val MOON_RADIUS = 30.dp
private val SLEIGH_LEAD = 12.dp
private val SLEIGH_UNIT = 1.dp
private const val MOON_GLOW = 1.35f
private const val GLOW_ALPHA = 0.14f
private const val CRATER_ALPHA = 0.08f
private val CRATERS = listOf(Offset(0.4f, -0.35f) to 0.18f, Offset(-0.45f, 0.4f) to 0.12f)
