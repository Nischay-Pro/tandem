package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemScenery
import kotlin.math.floor
import kotlin.math.sin

/** A stable pseudo-random share for the [index]th thing of a kind. */
internal fun yearReviewScatter(
    index: Int,
    salt: Int,
): Float {
    val x = sin(index * SCATTER_A + salt * SCATTER_B) * SCATTER_C
    return x - floor(x)
}

internal fun DrawScope.drawSky(scenery: TandemScenery) {
    drawRect(Brush.verticalGradient(listOf(scenery.skyTop, scenery.skyMiddle, scenery.skyHorizon), 0f, size.height * HORIZON))
}

/** How solid something drifting at [y] is: nothing where the words end at [top], whole a little below. */
private fun DrawScope.fadeIn(
    y: Float,
    top: Float,
): Float = ((y - top) / FADE.toPx()).coerceIn(0f, 1f)

/** Stars between [top], above which a page has text, and the hills. */
internal fun DrawScope.drawStars(
    scenery: TandemScenery,
    seconds: Float,
    top: Float,
) {
    if (scenery.stars <= 0f) return
    val band = size.height * STAR_BAND
    repeat(STAR_COUNT) { index ->
        val twinkle = TWINKLE_FLOOR + (1f - TWINKLE_FLOOR) * sin(seconds * TWINKLE_SPEED + index)
        val at = Offset(yearReviewScatter(index, 1) * size.width, yearReviewScatter(index, 2) * band)
        val radius = STAR_RADIUS.toPx() * (0.5f + yearReviewScatter(index, 3))
        drawCircle(scenery.snowflake, radius, at, (scenery.stars * twinkle).coerceIn(0f, 1f) * fadeIn(at.y, top))
    }
}

/**
 * How strong a layer of the sky is, as x, and where the words above it end, as y, [fraction] of the way between two
 * pages. It never drops below the weaker page, and a page without room for the layer doesn't pull it towards itself.
 */
internal fun yearReviewSkyBetween(
    fraction: Float,
    fromStrength: Float,
    toStrength: Float,
    fromTop: Float,
    toTop: Float,
): Offset {
    val from = (1f - fraction) * fromStrength
    val to = fraction * toStrength
    val strength = from + to
    val top = if (strength > 0f) (from * fromTop + to * toTop) / strength else fromTop + (toTop - fromTop) * fraction
    return Offset(strength, top)
}

private fun DrawScope.skyLayer(
    ride: YearReviewRide,
    position: Float,
    amount: (TandemScenery) -> Float,
): Offset {
    val from = floor(position).toInt()
    val to = (from + 1).coerceAtMost(ride.sceneries.lastIndex)

    fun strength(page: Int) = amount(ride.sceneries[page]) * roomFor(size.height * CLOUD_BAND - ride.pageTop(page))
    return yearReviewSkyBetween(position - from, strength(from), strength(to), ride.pageTop(from), ride.pageTop(to))
}

/** The story's one set of clouds, behind every page: each keeps its size and its share of the free sky. */
internal fun DrawScope.drawClouds(
    scenery: TandemScenery,
    ride: YearReviewRide,
    position: Float,
    seconds: Float,
    scroll: Float,
    shapes: List<Path>,
) {
    val layer = skyLayer(ride, position) { it.clouds }
    val top = layer.y
    if (layer.x <= 0f) return
    val room = CLOUD_ROOM.toPx()
    val free = (size.height * CLOUD_BAND - top - room).coerceAtLeast(0f)
    val margin = 160.dp.toPx()
    val span = size.width + 2 * margin
    repeat(YEAR_REVIEW_CLOUDS) { index ->
        val drift = yearReviewScatter(index, 8) * span + seconds * CLOUD_SPEED.toPx() - scroll * CLOUD_PARALLAX
        val x = drift.mod(span) - margin
        val share = yearReviewScatter(index, 9)
        val y = top + room / 2 + free * share
        val speed = if (ride.moving) size.width * CLOUD_PARALLAX else 0f
        val strength =
            layer.x *
                ride.between(position) { page ->
                    // Where the cloud stands once that page rests.
                    val its = ride.pageTop(page)
                    val height = its + room / 2 + (size.height * CLOUD_BAND - its - room).coerceAtLeast(0f) * share
                    ride.clearOfWords(page, x + (position - page) * speed - room / 2, height - room / 2, WORDS_RAMP.toPx())
                }
        if (strength > 0f) translate(x, y) { drawPath(shapes[index], scenery.cloud, strength) }
    }
}

internal fun DrawScope.drawBirds(
    scenery: TandemScenery,
    ride: YearReviewRide,
    position: Float,
    seconds: Float,
    scroll: Float,
    bird: Path,
) {
    val layer = skyLayer(ride, position) { it.birds }
    if (layer.x <= 0f) return
    val top = layer.y
    val band = (size.height * CLOUD_BAND - top).coerceAtLeast(0f)
    val span = size.width * 1.4f
    repeat(BIRD_COUNT) { index ->
        val x = (size.width * 0.55f + index * 22.dp.toPx() + seconds * BIRD_SPEED.toPx() - scroll * CLOUD_PARALLAX).mod(span)
        val y = top + band * (0.3f + 0.2f * yearReviewScatter(index, 11)) + sin(seconds * 1.3f + index) * 4.dp.toPx()
        val wing = 6.dp.toPx()
        val lift = wing * (0.5f + 0.25f * sin(seconds * 6f + index * 2))
        val speed = if (ride.moving) size.width * CLOUD_PARALLAX else 0f
        val clear =
            ride.between(position) { page ->
                ride.clearOfWords(page, x + (position - page) * speed - wing, y - lift, WORDS_RAMP.toPx())
            }
        if (clear <= 0f) return@repeat
        bird.rewind()
        bird.moveTo(x - wing, y - lift)
        bird.quadraticTo(x - wing / BIRD_BEND, y - lift, x, y)
        bird.quadraticTo(x + wing / BIRD_BEND, y - lift, x + wing, y - lift)
        drawPath(
            path = bird,
            color = scenery.trunk,
            alpha = layer.x * clear * 0.8f,
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

/** Snow, petals or leaves coming down. One season's fall thins out while the next one's thickens. */
internal fun DrawScope.drawFalling(
    scenery: TandemScenery,
    seconds: Float,
    top: Float,
    ride: YearReviewRide,
) {
    drawFall(scenery.snowflake, scenery.snow, seconds, top, ride, tumbling = false)
    drawFall(scenery.snowflake, maxOf(scenery.petals, scenery.leaves), seconds, top, ride, tumbling = true)
}

private fun DrawScope.drawFall(
    color: Color,
    weight: Float,
    seconds: Float,
    top: Float,
    ride: YearReviewRide,
    tumbling: Boolean,
) {
    if (weight <= 0f) return
    repeat(if (tumbling) FALLING_COUNT / 2 else FALLING_COUNT) { index ->
        val speed = 0.015f + 0.025f * yearReviewScatter(index, 12)
        val y = top + (yearReviewScatter(index, 13) + seconds * speed).mod(1f) * (size.height - top)
        val x = yearReviewScatter(index, 14) * size.width + sin(seconds * 0.7f + index) * 14.dp.toPx()
        val radius = (1.5f + 2f * yearReviewScatter(index, 15)).dp.toPx()
        val clear = ride.between(ride.position()) { page -> ride.clearOfWords(page, x, y, WORDS_RAMP.toPx()) }
        val strength = clear * weight * FALLING_ALPHA * fadeIn(y, top)
        if (tumbling) {
            val turn = 0.6f + 0.35f * sin(seconds * 2f + index)
            drawOval(color, Offset(x, y), Size(width = radius * 3f, height = radius * 2f * turn), strength)
        } else {
            drawCircle(color, radius, Offset(x, y), strength)
        }
    }
}

/** How far a sky [band] high has room for clouds and birds: none at half of what they need, all of them at the whole. */
private fun DrawScope.roomFor(band: Float): Float = (band * 2f / CLOUD_ROOM.toPx() - 1f).coerceIn(0f, 1f)

private const val SCATTER_A = 12.9898f
private const val SCATTER_B = 78.233f
private const val SCATTER_C = 437.5453f
private const val HORIZON = 0.86f
private const val STAR_COUNT = 130
private const val STAR_BAND = 0.78f
private const val TWINKLE_SPEED = 1.6f
private const val TWINKLE_FLOOR = 0.65f
private const val CLOUD_BAND = 0.72f
internal const val YEAR_REVIEW_CLOUDS = 4
private const val CLOUD_PARALLAX = 0.08f
private const val BIRD_COUNT = 3
private const val BIRD_BEND = 3
private const val FALLING_COUNT = 44
private const val FALLING_ALPHA = 0.75f
private val CLOUD_SPEED = 5.dp
private val BIRD_SPEED = 9.dp
private val STAR_RADIUS = 1.2.dp
private val FADE = 110.dp
private val WORDS_RAMP = 12.dp
private val CLOUD_ROOM = 90.dp
