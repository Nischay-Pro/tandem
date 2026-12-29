package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.design.theme.TandemIllustrationColors
import app.tandemforactual.ui.design.theme.TandemScenery
import kotlin.math.floor

/**
 * How far, 0 to 1, the light being left behind has sunk when [fraction] of the page change is done. The one arriving
 * stands at 1 - [fraction] of the same way, so the first has set before the second shows.
 */
internal fun yearReviewSunk(fraction: Float): Float {
    val half = (fraction * 2f).coerceIn(0f, 1f)
    return half * half * (SMOOTH_TOP - 2f * half)
}

/** A sky colour [fraction] of the way from [day] to [night] by way of [rose] and then [violet], never through grey. */
internal fun yearReviewThroughDusk(
    day: Color,
    rose: Color,
    violet: Color,
    night: Color,
    fraction: Float,
): Color {
    val leg = fraction.coerceIn(0f, 1f) * DUSK_LEGS
    return when {
        leg <= 1f -> lerp(day, rose, leg)
        leg <= 2f -> lerp(rose, violet, leg - 1f)
        else -> lerp(violet, night, leg - 2f)
    }
}

/**
 * [blended] with an evening sky when the page change at [position] takes a light day into a night. Dark days and the
 * flat skies of high contrast are left alone.
 */
internal fun yearReviewDuskSky(
    ride: YearReviewRide,
    position: Float,
    blended: TandemScenery,
): TandemScenery {
    val from = floor(position).toInt()
    val fraction = position - from
    val day = ride.sceneries[from]
    val night = ride.sceneries[(from + 1).coerceAtMost(ride.sceneries.lastIndex)]
    val evening = day.moon <= HALF && night.moon > HALF
    val plain = !evening || day.dark || day.skyTop == day.skyHorizon
    if (fraction <= 0f || plain) return blended

    // The day's own sky warmed to rose, then that rose deepened most of the way into the night.
    fun sky(
        light: Color,
        warm: Color,
        warmth: Float,
        dark: Color,
    ): Color {
        val rose = lerp(light, warm, warmth)
        return yearReviewThroughDusk(light, rose, lerp(rose, dark, VIOLET_DEPTH), dark, fraction)
    }
    return blended.copy(
        skyTop = sky(day.skyTop, TandemIllustrationColors.redShade, TOP_WARMTH, night.skyTop),
        skyMiddle = sky(day.skyMiddle, TandemIllustrationColors.red, MIDDLE_WARMTH, night.skyMiddle),
        skyHorizon = sky(day.skyHorizon, TandemIllustrationColors.bun, HORIZON_WARMTH, night.skyHorizon),
    )
}

/** The moon, a finished crescent around the origin. */
internal fun Density.yearReviewCrescent(): Path {
    val radius = SUN_RADIUS.toPx()
    val disc = Path().apply { addOval(Rect(Offset.Zero, radius)) }
    val bite = Path().apply { addOval(Rect(Offset(-radius * MOON_BITE, -radius * MOON_BITE / 2), radius * MOON_SHADOW)) }
    return Path.combine(PathOperation.Difference, disc, bite)
}

/** Where the sun or moon hangs in the free sky under [top]. */
internal fun DrawScope.yearReviewMoon(
    scenery: TandemScenery,
    world: YearReviewWorld,
    top: Float,
): Rect {
    val radius = SUN_RADIUS.toPx()
    val x = size.width * scenery.sunX
    val skyline = farSkyline(world, x)
    val height = (scenery.sunY * SUN_DROP).coerceIn(SUN_HIGHEST, 1f)
    return Rect(Offset(x, top + radius + (skyline - top - radius) * height), radius)
}

/**
 * The sun or moon at [position] of the ride, in the free sky between [top], where the words end, and the far hills.
 * Where one gives way to the other, the first sets behind the hills and the second then rises; with reduced motion they
 * fade into each other. It fades out as that room closes, and is gone from a dense page.
 */
internal fun DrawScope.drawSunAndMoon(
    ride: YearReviewRide,
    world: YearReviewWorld,
    position: Float,
    top: Float,
    crescent: Path,
) {
    val from = floor(position).toInt()
    val fraction = position - from
    val before = ride.sceneries[from]
    val after = ride.sceneries[(from + 1).coerceAtMost(ride.sceneries.lastIndex)]
    val wasMoon = before.moon > HALF
    val isMoon = after.moon > HALF

    fun color(scenery: TandemScenery) = lerp(scenery.sun, ride.accent, SUN_ACCENT)
    if (wasMoon == isMoon) {
        val x = before.sunX + (after.sunX - before.sunX) * fraction
        val y = before.sunY + (after.sunY - before.sunY) * fraction
        val between = before.copy(sunX = x, sunY = y)
        drawLight(between, world, top, crescent.takeIf { isMoon }, lerp(color(before), color(after), fraction), 0f)
    } else if (ride.moving) {
        drawLight(before, world, top, crescent.takeIf { wasMoon }, color(before), yearReviewSunk(fraction))
        drawLight(after, world, top, crescent.takeIf { isMoon }, color(after), yearReviewSunk(1f - fraction))
    } else {
        drawLight(before, world, top, crescent.takeIf { wasMoon }, color(before).copy(alpha = 1f - fraction), 0f)
        drawLight(after, world, top, crescent.takeIf { isMoon }, color(after).copy(alpha = fraction), 0f)
    }
}

/** One light, [sunk] of the way from its place to below the far hills; the sun when [crescent] is null. */
private fun DrawScope.drawLight(
    scenery: TandemScenery,
    world: YearReviewWorld,
    top: Float,
    crescent: Path?,
    color: Color,
    sunk: Float,
) {
    if (sunk >= 1f) return
    val radius = SUN_RADIUS.toPx()
    val place = yearReviewMoon(scenery, world, top).center
    val skyline = farSkyline(world, place.x)
    val shown = ((skyline - top - radius) / radius).coerceIn(0f, 1f) * (1f - world.skyRecede) * (1f - sunk) * color.alpha
    if (shown <= 0f) return
    translate(place.x, place.y + (skyline + radius * 2 - place.y) * sunk) {
        val solid = color.copy(alpha = 1f)
        if (crescent == null) drawCircle(solid, radius, Offset.Zero, shown) else drawPath(crescent, solid, shown)
    }
}

private const val DUSK_LEGS = 3f
private const val VIOLET_DEPTH = 0.55f
private const val TOP_WARMTH = 0.4f
private const val MIDDLE_WARMTH = 0.55f
private const val HORIZON_WARMTH = 0.85f
private const val SMOOTH_TOP = 3f
private const val SUN_ACCENT = 0.12f
private const val SUN_DROP = 2f
private const val SUN_HIGHEST = 0.2f
private const val MOON_BITE = 0.55f
private const val MOON_SHADOW = 0.9f
private val SUN_RADIUS = 24.dp
