@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.design.theme.TandemBicycle
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.tandemPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** The colours of the bicycle and its two riders. */
internal class TandemColors(
    val line: Color,
    val frame: Color,
    val frontShirt: Color,
    val rearShirt: Color,
    val helmet: Color,
    /** The same trousers on both riders, never tinted by their shirts. */
    val leg: Color,
    val farLeg: Color,
) {
    fun rider(shirt: Color) = TandemRiderColors(shirt, lerp(shirt, TandemBicycle.lineOnLight, FAR_SLEEVE_SHADE), leg, farLeg)
}

/** What one rider wears, on the near side and on the far one. */
internal data class TandemRiderColors(
    val shirt: Color,
    val farSleeve: Color,
    val leg: Color,
    val farLeg: Color,
)

/** How far the wheels and pedals have turned, in radians, the wind in the scarf, and whether it is Christmas. */
private class TandemPose(
    val wheel: Float,
    val pedal: Float,
    val flutter: Float,
    val festive: Boolean = false,
    /** A piggy bank rides in the basket, so the shared picture reads as budgeting. */
    val saving: Boolean = false,
)

/** The tandem on the landscape's road. */
internal fun DrawScope.drawYearReviewTandem(
    scenery: TandemScenery,
    world: YearReviewWorld,
    accent: Color,
    seconds: Float,
) {
    val unit = BIKE_WIDTH.toPx() / BIKE_UNITS * world.bikeScale
    val stance = world.stance(WHEEL_X * unit)
    val wheel = world.wheelAngle
    val flutter = sin(seconds * FLUTTER_SPEED + wheel * FLUTTER_PER_TURN)
    val top = world.ridersTop
    val half = BIKE_WIDTH.toPx() * world.bikeScale / 2
    val riders = top?.let { Rect(world.bikeX - half, it, world.bikeX + half, stance.middle.y) }
    world.drawn("riders", riders ?: Rect.Zero)
    if (world.bikeRoom <= 0f || world.roadShown <= 0f) return
    val faded = world.bikeRoom < 1f
    if (faded) drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = world.bikeRoom })
    withTransform({
        translate(stance.middle.x, stance.middle.y)
        rotate(stance.degrees, Offset.Zero)
        scale(unit, unit, Offset.Zero)
    }) {
        drawBicycle(tandemColors(accent, scenery.dark), TandemPose(wheel, wheel * PEDAL_RATIO, flutter))
    }
    if (faded) drawContext.canvas.restore()
}

/**
 * The tandem for a page that draws its own road: it fits [modifier]'s box (106 by 84), wheels resting on the bottom
 * edge and facing right. [phase] is how far the page's own ride has turned the wheels in radians, added to what the
 * pages have turned them; both are read while drawing.
 */
@Composable
internal fun YearReviewBicycle(
    modifier: Modifier = Modifier,
    phase: () -> Float = { 0f },
) {
    val accent = tandemPalette.accent
    val dark = yearReviewScene.background.luminance() < HALF_LUMINANCE
    val page = LocalYearReviewPage.current
    Canvas(modifier) {
        val unit = minOf(size.width / VIEW_WIDTH, size.height / VIEW_HEIGHT)
        val wheel = phase() + (page?.turned?.invoke() ?: 0f)
        withTransform({
            translate(size.width / 2f, size.height)
            scale(unit, unit, Offset.Zero)
        }) {
            drawBicycle(tandemColors(accent, dark), TandemPose(wheel, wheel * PEDAL_RATIO, sin(wheel)))
        }
    }
}

/** The tandem standing on a level road at [ground], [width] wide, its wheels turned as far as [distance] takes them. */
internal fun DrawScope.drawStandingBicycle(
    ground: Offset,
    width: Float,
    distance: Float,
    backwards: Boolean,
    accent: Color,
    scene: YearReviewSceneColors,
    festive: Boolean = false,
    turned: Float = 0f,
    saving: Boolean = false,
) {
    val unit = width / VIEW_WIDTH
    val facing = if (backwards) -1f else 1f
    val wheel = facing * distance / (WHEEL_RADIUS * unit) + turned
    val dark = scene.background.luminance() < HALF_LUMINANCE
    withTransform({
        translate(ground.x, ground.y)
        scale(facing * unit, unit, Offset.Zero)
    }) {
        drawBicycle(tandemColors(accent, dark), TandemPose(wheel, wheel * PEDAL_RATIO, sin(wheel), festive, saving))
    }
}

internal fun tandemColors(
    accent: Color,
    dark: Boolean,
): TandemColors {
    val line = if (dark) TandemBicycle.lineOnDark else TandemBicycle.lineOnLight
    return TandemColors(
        line = line,
        frame = lerp(accent, line, if (dark) FRAME_LIFT else 0f),
        frontShirt = lerp(accent, TandemBicycle.lineOnDark, SHIRT_TINT),
        rearShirt = lerp(TandemBicycle.bread, TandemBicycle.scarf, SHIRT_WARMTH),
        helmet = TandemBicycle.bread,
        leg = line,
        farLeg = lerp(line, if (dark) TandemBicycle.lineOnLight else TandemBicycle.lineOnDark, FAR_LEG_SHADE),
    )
}

private fun DrawScope.drawBicycle(
    colors: TandemColors,
    pose: TandemPose,
) {
    drawRider(colors, pose, REAR_SEAT, REAR_CRANK, REAR_GRIP, colors.rearShirt, far = true)
    drawRider(colors, pose, FRONT_SEAT, FRONT_CRANK, FRONT_GRIP, colors.frontShirt, far = true)
    drawWheel(colors, Offset(-WHEEL_X, -WHEEL_RADIUS), pose.wheel)
    drawWheel(colors, Offset(WHEEL_X, -WHEEL_RADIUS), pose.wheel)
    drawFrame(colors)
    drawBasket(colors, pose)
    drawScarf(pose)
    drawRider(colors, pose, REAR_SEAT, REAR_CRANK, REAR_GRIP, colors.rearShirt, far = false)
    drawRider(colors, pose, FRONT_SEAT, FRONT_CRANK, FRONT_GRIP, colors.frontShirt, far = false)
}

private fun DrawScope.drawWheel(
    colors: TandemColors,
    hub: Offset,
    turn: Float,
) {
    drawCircle(color = colors.line, radius = WHEEL_RADIUS - 1.6f, center = hub, style = Stroke(width = 3.2f))
    drawCircle(color = colors.line, radius = WHEEL_RADIUS - 4.4f, center = hub, alpha = 0.45f, style = Stroke(width = 0.9f))
    repeat(SPOKES) { index ->
        val angle = turn + index * PI.toFloat() * 2 / SPOKES
        val end = hub + Offset(cos(angle), sin(angle)) * (WHEEL_RADIUS - 3f)
        drawLine(color = colors.line, start = hub, end = end, strokeWidth = 0.7f, alpha = 0.55f)
    }
    drawCircle(color = colors.frame, radius = 2.4f, center = hub)
    val fender = Offset(hub.x - WHEEL_RADIUS - 2f, hub.y - WHEEL_RADIUS - 2f)
    val span = Size(2 * WHEEL_RADIUS + 4f, 2 * WHEEL_RADIUS + 4f)
    drawArc(
        color = colors.frame,
        startAngle = -160f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = fender,
        size = span,
        style = Stroke(2f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawFrame(colors: TandemColors) {
    fun tube(
        from: Offset,
        to: Offset,
        width: Float = 3f,
        color: Color = colors.frame,
    ) = drawLine(color, from, to, width, StrokeCap.Round)

    val rearHub = Offset(-WHEEL_X, -WHEEL_RADIUS)
    val headTop = Offset(23f, -41f)
    val headBottom = Offset(26f, -33f)
    tube(rearHub, REAR_CRANK)
    tube(rearHub, REAR_SEAT)
    tube(REAR_CRANK, REAR_SEAT)
    tube(FRONT_CRANK, FRONT_SEAT)
    tube(REAR_SEAT, FRONT_SEAT)
    tube(FRONT_SEAT, headTop)
    tube(REAR_CRANK, FRONT_CRANK)
    tube(from = REAR_CRANK, to = FRONT_SEAT, width = 2.4f)
    tube(FRONT_CRANK, headBottom)
    tube(from = headTop, to = headBottom, width = 3.6f)
    tube(from = headBottom, to = Offset(WHEEL_X, -WHEEL_RADIUS), width = 2.6f)
    tube(headTop, FRONT_GRIP, 2f, colors.line)
    tube(FRONT_SEAT + Offset(x = 0f, y = 3f), REAR_GRIP, 2f, colors.line)
    tube(from = REAR_SEAT + Offset(x = -4f, y = -1f), to = REAR_SEAT + Offset(x = 3f, y = -1f), width = 3f, color = colors.line)
    tube(from = FRONT_SEAT + Offset(x = -4f, y = -1f), to = FRONT_SEAT + Offset(x = 3f, y = -1f), width = 3f, color = colors.line)
    tube(from = rearHub, to = FRONT_CRANK, width = 0.9f, color = colors.line)
    drawCircle(color = colors.line, radius = 3.4f, center = REAR_CRANK, style = Stroke(width = 1.2f))
    drawCircle(color = colors.line, radius = 3.4f, center = FRONT_CRANK, style = Stroke(width = 1.2f))
}

private fun DrawScope.drawRider(
    colors: TandemColors,
    pose: TandemPose,
    seat: Offset,
    crank: Offset,
    grip: Offset,
    shirt: Color,
    far: Boolean,
) {
    val hip = seat + Offset(0.5f, -4f)
    val phase = pose.pedal + if (far) PI.toFloat() else 0f
    val foot = crank + Offset(cos(phase), sin(phase)) * CRANK_LENGTH
    val knee = knee(hip, foot)
    val rider = colors.rider(shirt)
    val leg = if (far) rider.farLeg else rider.leg
    drawLine(color = leg, start = hip, end = knee, strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(color = leg, start = knee, end = foot, strokeWidth = 3.8f, cap = StrokeCap.Round)
    drawLine(
        color = leg,
        start = foot + Offset(-1f, 0f),
        end = foot + Offset(x = 4f, y = 0.5f),
        strokeWidth = 2.8f,
        cap = StrokeCap.Round,
    )
    val shoulder = hip + Offset(10f, -18f)
    val elbow = Offset((shoulder.x + grip.x) / 2f - 1f, (shoulder.y + grip.y) / 2f + 3f)
    val sleeve = if (far) rider.farSleeve else rider.shirt
    drawLine(color = sleeve, start = shoulder, end = elbow, strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(color = sleeve, start = elbow, end = grip, strokeWidth = 3f, cap = StrokeCap.Round)
    if (far) return
    drawLine(color = shirt, start = hip + Offset(x = 1f, y = -2f), end = shoulder, strokeWidth = 10f, cap = StrokeCap.Round)
    val head = shoulder + Offset(4f, -10f)
    drawCircle(color = TandemBicycle.face, radius = 6f, center = head)
    if (pose.festive) {
        drawSantaHat(head)
    } else {
        drawArc(
            color = colors.helmet,
            startAngle = 165f,
            sweepAngle = 205f,
            useCenter = true,
            topLeft = head - Offset(x = 7f, y = 7f),
            size = Size(width = 14f, height = 13f),
        )
    }
    drawCircle(color = TandemBicycle.lineOnLight, radius = 0.9f, center = head + Offset(x = 3f, y = 0.5f))
}

/** Where the knee bends, forward of the line from [hip] to [foot]. */
private fun knee(
    hip: Offset,
    foot: Offset,
): Offset {
    val span = foot - hip
    val distance = hypot(span.x, span.y)
    val length = distance.coerceIn(1f, 2 * LEG_BONE - 0.1f)
    val bend = sqrt(LEG_BONE * LEG_BONE - length * length / 4f)
    return hip + span / 2f + Offset(span.y, -span.x) / distance * bend
}

private fun DrawScope.drawScarf(pose: TandemPose) {
    val neck = REAR_SEAT + Offset(10f, -25f)
    val wave = pose.flutter * 3f
    scarfPath.rewind()
    scarfPath.moveTo(neck.x, neck.y)
    val (first, second, end) = SCARF.mapIndexed { index, at -> neck + at + Offset(0f, if (index % 2 == 0) wave else -wave) }
    scarfPath.cubicTo(first.x, first.y, second.x, second.y, end.x, end.y)
    drawPath(scarfPath, TandemBicycle.scarf, style = Stroke(width = 3.6f, cap = StrokeCap.Round))
    drawCircle(color = TandemBicycle.scarf, radius = 3f, center = neck)
}

private fun DrawScope.drawBasket(
    colors: TandemColors,
    pose: TandemPose,
) {
    if (pose.festive) {
        drawBasketPresents()
    } else if (pose.saving) {
        drawPiggyBank()
    } else {
        drawLine(
            color = TandemBicycle.bread,
            start = Offset(x = 35f, y = -44f),
            end = Offset(x = 39f, y = -55f),
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = TandemBicycle.scarf, radius = 3f, center = Offset(x = 32f, y = -45f))
        drawCircle(color = TandemBicycle.greens, radius = 3f, center = Offset(x = 42f, y = -44f))
    }
    drawPath(basketPath, TandemBicycle.basket)
    drawLine(
        color = colors.line,
        start = Offset(x = 29f, y = -40f),
        end = Offset(x = 45f, y = -40f),
        strokeWidth = 0.8f,
        alpha =
        0.5f,
    )
    drawLine(color = colors.line, start = Offset(x = 26f, y = -36f), end = Offset(x = 31f, y = -36f), strokeWidth = 1.6f)
}

/** Rewritten on every draw of a scarf, which all happens on the one drawing thread. */
private val scarfPath by lazy { Path() }
private val basketPath by lazy {
    Path().apply {
        moveTo(BASKET_CORNERS.first().x, BASKET_CORNERS.first().y)
        BASKET_CORNERS.forEach { lineTo(it.x, it.y) }
        close()
    }
}

private const val BIKE_UNITS = 100f
private const val FRAME_LIFT = 0.15f
private const val SHIRT_TINT = 0.3f
private const val SHIRT_WARMTH = 0.45f
private const val FAR_SLEEVE_SHADE = 0.25f
private const val FAR_LEG_SHADE = 0.2f
private const val WHEEL_X = 33f
private const val WHEEL_RADIUS = 17f
private const val PEDAL_RATIO = 0.55f
private const val FLUTTER_SPEED = 5f
private const val FLUTTER_PER_TURN = 2.1f
private const val VIEW_WIDTH = 106f
private const val VIEW_HEIGHT = 84f
private const val HALF_LUMINANCE = HALF
private const val SPOKES = 8
private const val CRANK_LENGTH = 7f
private const val LEG_BONE = 19f
private val BIKE_WIDTH = 104.dp
private val SCARF = listOf(Offset(-8f, -5f), Offset(-14f, 4f), Offset(-25f, -1f))
private val BASKET_CORNERS = listOf(Offset(28f, -44f), Offset(46f, -44f), Offset(43f, -34f), Offset(31f, -34f))
private val REAR_CRANK = Offset(-14f, -16f)
private val FRONT_CRANK = Offset(11f, -16f)
private val REAR_SEAT = Offset(-20f, -42f)
private val FRONT_SEAT = Offset(3f, -42f)
private val REAR_GRIP = Offset(0f, -40f)
private val FRONT_GRIP = Offset(27f, -47f)
