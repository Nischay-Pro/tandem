@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF_TURN_DEGREES
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.blend
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/**
 * Santa crossing the night sky on the last page, in the free sky under its buttons, over the hills if the sky there is
 * narrow; where the page reaches the road he is left out. Decoration only. The clock is read while drawing, so nothing
 * recomposes.
 */
@Composable
internal fun YearReviewSleigh(ride: YearReviewRide) {
    val crossing = remember { mutableFloatStateOf(NOT_FLYING) }
    val last = ride.sceneries.lastIndex
    val awake = rememberUpdatedState(LocalWindowInfo.current.isWindowFocused && !LocalYearReviewCovered.current)
    LaunchedEffect(ride.moving, last) {
        crossing.floatValue = NOT_FLYING
        if (!ride.moving) return@LaunchedEffect
        snapshotFlow { ride.position() > last - ARRIVING }.collectLatest { near ->
            crossing.floatValue = NOT_FLYING
            if (!near) return@collectLatest
            // He sets off once the page rests; a later touch leaves him flying.
            snapshotFlow { ride.settled() && ride.position() > last - ARRIVED }.first { it }
            delay(FIRST_PAUSE_MILLIS)
            while (true) {
                flyAcross(awake) { crossing.floatValue = it }
                crossing.floatValue = NOT_FLYING
                delay(CALM_PAUSE_MILLIS)
            }
        }
    }
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val position = ride.position().coerceIn(0f, last.toFloat())
        val shown = ((position - last) / ARRIVING + 1f).coerceIn(0f, 1f) * (1f - ride.recede())
        val done = crossing.floatValue
        ride.drawn("santa", Rect.Zero)
        if (shown <= 0f || (ride.moving && done == NOT_FLYING)) return@Canvas
        val from = floor(position).toInt()
        val scenery = ride.sceneries[from].blend(ride.sceneries[(from + 1).coerceAtMost(last)], position - from)
        val world = YearReviewWorld(size, ride, position, density)
        val team = flySleigh(scenery, world, ride.clearTop(), done.takeIf { ride.moving }, shown)
        ride.drawn("santa", team ?: Rect.Zero)
    }
}

/** One crossing, told how far it is every frame; it holds still while the story is not [awake]. */
private suspend fun flyAcross(
    awake: State<Boolean>,
    onDone: (Float) -> Unit,
) {
    var done = 0f
    var last = withFrameMillis { it }
    while (done < 1f) {
        if (!awake.value) {
            snapshotFlow { awake.value }.first { it }
            last = withFrameMillis { it }
        }
        withFrameMillis {
            done += (it - last) / CROSSING_MILLIS
            last = it
        }
        onDone(done)
    }
}

/**
 * Draws the team [done] of the way across, or standing beside the moon when [done] is null, and tells the box it takes,
 * or null where the sky has no room for it.
 */
private fun DrawScope.flySleigh(
    scenery: TandemScenery,
    world: YearReviewWorld,
    clearTop: Float,
    done: Float?,
    alpha: Float,
): Rect? {
    val skyline = (0..SKYLINE_STEPS).minOf { farSkyline(world, size.width * it / SKYLINE_STEPS) }
    // As large as the free sky allows.
    val grown = ((skyline - clearTop) / (2 * TEAM_HALF_HEIGHT.dp.toPx())).coerceIn(1f, LARGEST)
    val half = Size(TEAM_HALF_WIDTH.dp.toPx() * grown, TEAM_HALF_HEIGHT.dp.toPx() * grown)
    val highest = clearTop + SANTA_GAP.dp.toPx() + half.height
    val aboveRiders = world.ridersTop?.let { it - half.height } ?: (size.height - world.foot - ROAD_ROOM.dp.toPx())
    if (highest > aboveRiders) return null
    val lowest = minOf(maxOf(skyline - half.height, highest), aboveRiders)
    val moon = yearReviewMoon(scenery, world, clearTop)
    val x =
        if (done == null) {
            (moon.left - half.width - BESIDE_MOON.dp.toPx()).coerceAtLeast(half.width)
        } else {
            -half.width + done * (size.width + 2 * half.width)
        }
    val apex = Offset(moon.center.x, moon.center.y.coerceIn(highest, lowest))
    val flight = yearReviewFlight(x, size.width, apex, lowest, ARC_DEPTH.dp.toPx(), half.width)
    val unit = 1.dp.toPx() * grown
    withTransform({
        translate(x, flight.x)
        rotate(flight.y, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        if (done != null) drawSparkles(done, alpha)
        drawTeam((done ?: 0f) * CROSSING_MILLIS / MILLIS_PER_SECOND, done != null, scenery.dark, alpha)
    }
    return Rect(x - half.width, flight.x - half.height, x + half.width, flight.x + half.height)
}

/** The team at rest around [center], [scale] pixels to the unit, for a picture that stands still. */
internal fun DrawScope.drawStandingSleigh(
    center: Offset,
    scale: Float,
) {
    withTransform({
        translate(center.x, center.y)
        scale(scale, scale, Offset.Zero)
    }) {
        drawTeam(seconds = 0f, moving = false, dark = true, alpha = 1f)
    }
}

private fun DrawScope.drawTeam(
    seconds: Float,
    moving: Boolean,
    dark: Boolean,
    alpha: Float,
) {
    val strides = seconds * STRIDES_PER_SECOND
    val rear = yearReviewStride(strides, 0f, moving)
    val lead = yearReviewStride(strides, LEAD_LAG, moving)
    val sway = yearReviewSleighSway(seconds)
    val tip = yearReviewSleighTip(seconds)
    translate(left = -TEAM_CENTRE) {
        drawReins(inSleigh(HAND, sway, tip), yearReviewBob(rear), yearReviewBob(lead), alpha)
        translate(top = sway) {
            rotate(tip, SLEIGH_PIVOT) {
                drawSleigh(alpha)
                drawSanta(seconds, alpha)
            }
        }
        drawReindeer(REAR_DEER, rear, dark, lead = false, alpha)
        drawReindeer(LEAD_DEER, lead, dark, lead = true, alpha)
    }
}

/** Where [point] of the sleigh is once the sleigh has swayed and tipped. */
private fun inSleigh(
    point: Offset,
    sway: Float,
    tip: Float,
): Offset {
    val angle = tip * PI.toFloat() / HALF_TURN_DEGREES
    val arm = point - SLEIGH_PIVOT
    return SLEIGH_PIVOT + Offset(arm.x * cos(angle) - arm.y * sin(angle), arm.x * sin(angle) + arm.y * cos(angle) + sway)
}

// Everything below is drawn in dp around the middle of the team, which faces right.

private fun DrawScope.drawSparkles(
    done: Float,
    alpha: Float,
) {
    SPARKLES.forEachIndexed { index, at ->
        val twinkle = 0.5f + 0.5f * sin(done * TWINKLES * PI.toFloat() + index * 2f)
        val reach = SPARKLE_REACH * (0.6f + 0.4f * twinkle)
        val strength = alpha * twinkle * (1f - index / (SPARKLES.size + 1f))
        roundLine(at - Offset(reach, 0f), at + Offset(reach, 0f), TandemIllustrationColors.goldShine, THIN, strength)
        roundLine(at - Offset(0f, reach), at + Offset(0f, reach), TandemIllustrationColors.goldShine, THIN, strength)
    }
}

/** From Santa's [hand] to each collar, sagging between them. */
private fun DrawScope.drawReins(
    hand: Offset,
    rear: Float,
    lead: Float,
    alpha: Float,
) {
    val first = Offset(x = REAR_DEER + COLLAR_X, y = COLLAR_Y + rear)
    drawRein(hand, first, alpha)
    drawRein(first, Offset(x = LEAD_DEER + COLLAR_X, y = COLLAR_Y + lead), alpha)
}

private fun DrawScope.drawRein(
    from: Offset,
    to: Offset,
    alpha: Float,
) {
    val low = (from + to) / 2f + Offset(0f, REIN_SAG)
    var last = from
    for (step in 1..REIN_STEPS) {
        val t = step.toFloat() / REIN_STEPS
        val next = from * ((1f - t) * (1f - t)) + low * (2f * t * (1f - t)) + to * (t * t)
        roundLine(last, next, TandemIllustrationColors.gold, THIN, alpha)
        last = next
    }
}

private fun DrawScope.drawSleigh(alpha: Float) {
    drawPath(sleighBody, TandemIllustrationColors.redShade, alpha)
    drawPath(sleighBody, TandemIllustrationColors.gold, alpha, sleighEdge)
    drawPath(sleighRunner, TandemIllustrationColors.gold, alpha, runnerStroke)
    roundLine(Offset(x = -43f, y = 8f), Offset(x = -43f, y = 13f), TandemIllustrationColors.gold, RUNNER, alpha)
    roundLine(Offset(x = -27f, y = 8f), Offset(x = -27f, y = 13f), TandemIllustrationColors.gold, RUNNER, alpha)
}

/** Santa holding the reins in one hand and waving with the other. */
private fun DrawScope.drawSanta(
    seconds: Float,
    alpha: Float,
) {
    val hand = Offset(x = -45f + sin(seconds * 2f * PI.toFloat() / WAVE_SECONDS) * WAVE, y = -18f)
    drawCircle(TandemIllustrationColors.green, radius = 6f, center = Offset(x = -45f, y = -8f), alpha = alpha)
    roundLine(Offset(x = -37f, y = -9f), hand, TandemIllustrationColors.red, ARM, alpha)
    drawCircle(TandemBicycle.face, radius = 1.8f, center = hand, alpha = alpha)
    drawCircle(TandemIllustrationColors.red, radius = 7f, center = Offset(x = -34f, y = -7f), alpha = alpha)
    roundLine(Offset(x = -32f, y = -9f), Offset(x = -26f, y = -8f), TandemIllustrationColors.red, ARM, alpha)
    drawCircle(TandemBicycle.face, radius = 4.2f, center = Offset(x = -33f, y = -17f), alpha = alpha)
    drawCircle(TandemIllustrationColors.cream, radius = 3.6f, center = Offset(x = -31f, y = -13.5f), alpha = alpha)
    drawPath(santaHat, TandemIllustrationColors.red, alpha)
    roundLine(Offset(x = -37.5f, y = -19.5f), Offset(x = -29f, y = -20f), TandemIllustrationColors.cream, BRIM, alpha)
    drawCircle(TandemIllustrationColors.cream, radius = 2.2f, center = Offset(x = -42f, y = -26f), alpha = alpha)
}

private val sleighBody by lazy {
    Path().apply {
        moveTo(x = -54f, y = -12f)
        cubicTo(x1 = -48f, y1 = -17f, x2 = -43f, y2 = -11f, x3 = -42f, y3 = -4f)
        lineTo(x = -27f, y = -4f)
        quadraticTo(x1 = -21f, y1 = -4f, x2 = -20f, y2 = -11f)
        cubicTo(x1 = -12f, y1 = -8f, x2 = -15f, y2 = 7f, x3 = -26f, y3 = 8f)
        lineTo(x = -44f, y = 8f)
        cubicTo(x1 = -53f, y1 = 7f, x2 = -56f, y2 = -2f, x3 = -54f, y3 = -12f)
        close()
    }
}

private val sleighRunner by lazy {
    Path().apply {
        moveTo(x = -52f, y = 13f)
        lineTo(x = -20f, y = 13f)
        cubicTo(x1 = -12f, y1 = 13f, x2 = -10f, y2 = 6f, x3 = -15f, y3 = 5f)
    }
}

private val santaHat by lazy {
    Path().apply {
        moveTo(x = -37.5f, y = -19f)
        quadraticTo(x1 = -35f, y1 = -26f, x2 = -42f, y2 = -26f)
        quadraticTo(x1 = -30f, y1 = -28f, x2 = -29f, y2 = -19.5f)
        close()
    }
}

private val sleighEdge = Stroke(THIN)
private val runnerStroke = Stroke(RUNNER, cap = StrokeCap.Round)
private val SPARKLES = listOf(Offset(-73f, 6f), Offset(-82f, -2f), Offset(-90f, 9f), Offset(-100f, 3f))
private val HAND = Offset(-26f, -8f)
private val SLEIGH_PIVOT = Offset(-36f, 2f)

private const val REAR_DEER = 10f
private const val LEAD_DEER = 56f
private const val TEAM_HALF_WIDTH = 68f
private const val TEAM_CENTRE = 12f
private const val COLLAR_X = 9f
private const val COLLAR_Y = -3f
private const val REIN_SAG = 4f
private const val REIN_STEPS = 8
private const val TEAM_HALF_HEIGHT = 28f
private const val LARGEST = 1.5f
private const val THIN = 1f
private const val RUNNER = 2f
private const val ARM = 3.2f
private const val BRIM = 2.4f
private const val WAVE = 2.5f
private const val WAVE_SECONDS = 1.5f
private const val STRIDES_PER_SECOND = 1.5f
private const val LEAD_LAG = 0.35f
private const val SPARKLE_REACH = 2.6f
private const val TWINKLES = 14f
private const val ARC_DEPTH = 120f
private const val BESIDE_MOON = 6f
private const val SKYLINE_STEPS = 12
private const val ROAD_ROOM = 120f
private const val SANTA_GAP = 8f
private const val NOT_FLYING = -1f
private const val ARRIVED = 0.01f
private const val ARRIVING = 0.5f
private const val FIRST_PAUSE_MILLIS = 300L
private const val CROSSING_MILLIS = 5_000f
private const val CALM_PAUSE_MILLIS = 7_000L
