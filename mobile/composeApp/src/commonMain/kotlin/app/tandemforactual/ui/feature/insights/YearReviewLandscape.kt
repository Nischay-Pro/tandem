@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.blend
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The hills' heights for the scenery: eased and smoothed, so one extreme month still makes a gentle ride. The ride
 * page's chart is the one drawn to scale.
 */
internal fun yearReviewHills(spending: List<Long>): List<Float> {
    val top = spending.maxOfOrNull { it } ?: 0L
    if (top <= 0L) return spending.map { 0f }
    val eased = spending.map { sqrt(it.coerceAtLeast(0L).toFloat() / top) }
    return eased.mapIndexed { index, value ->
        val before = eased.getOrElse(index - 1) { value }
        val after = eased.getOrElse(index + 1) { value }
        value * HILL_OWN_SHARE + (before + after) * (1f - HILL_OWN_SHARE) / 2f
    }
}

/** What every layer draws from. */
private class LandscapeLayers(
    val ride: YearReviewRide,
    val frames: State<LandscapeFrame>,
    val seconds: State<Float>,
) {
    fun DrawScope.clear(): Float = ride.clearTop().coerceIn(0f, size.height)
}

/** The world at one position of the pages. */
private class LandscapeFrame(
    val position: Float,
    val scenery: TandemScenery,
    val world: YearReviewWorld,
)

private fun landscapeFrame(
    ride: YearReviewRide,
    size: Size,
    density: Float,
): LandscapeFrame {
    val last = ride.sceneries.lastIndex
    val position = ride.position().coerceIn(0f, last.toFloat())
    val from = floor(position).toInt()
    val scenery = ride.sceneries[from].blend(ride.sceneries[(from + 1).coerceAtMost(last)], position - from)
    return LandscapeFrame(position, scenery, YearReviewWorld(size, ride, position, density))
}

/**
 * The landscape in layers, so that what moves on its own (stars, clouds, birds, the scarf and the weather) is redrawn
 * every frame while the sky, the hills and the road are redrawn only when the pages move.
 */
@Composable
internal fun YearReviewLandscape(ride: YearReviewRide) {
    // A sheet over the story or the app leaving the screen takes the window's focus, and nothing needs to move then.
    // iOS may not report a window under a sheet as unfocused.
    val awake = LocalWindowInfo.current.isWindowFocused && !LocalYearReviewCovered.current
    val seconds = rememberLandscapeClock(ride.moving && awake)
    val screen = LocalDensity.current
    var area by remember { mutableStateOf(Size.Zero) }
    // Worked out again only when the pages or the window move, not for every frame of the clock.
    val frames = remember(ride, screen) { derivedStateOf { landscapeFrame(ride, area, screen.density) } }
    val layers = LandscapeLayers(ride, frames, seconds)
    Box(Modifier.fillMaxSize().onSizeChanged { area = it.toSize() }) {
        YearReviewSkyLayers(layers)
        YearReviewGroundLayers(layers)
    }
}

@Composable
private fun YearReviewSkyLayers(layers: LandscapeLayers) {
    val screen = LocalDensity.current
    val crescent = remember(screen) { screen.yearReviewCrescent() }
    val clouds = remember(screen) { screen.yearReviewClouds() }
    val bird = remember { Path() }
    YearReviewLayer {
        val frame = layers.frames.value
        drawSky(yearReviewDuskSky(layers.ride, frame.position, frame.scenery))
    }
    YearReviewLayer {
        val scenery = layers.frames.value.scenery
        if (scenery.stars > 0f) drawStars(scenery, layers.seconds.value, with(layers) { clear() })
    }
    YearReviewLayer {
        val frame = layers.frames.value
        drawSunAndMoon(layers.ride, frame.world, frame.position, with(layers) { clear() }, crescent)
    }
    YearReviewLayer {
        val frame = layers.frames.value
        val seconds = layers.seconds.value
        drawClouds(frame.scenery, layers.ride, frame.position, seconds, frame.world.scroll, clouds)
        drawBirds(frame.scenery, layers.ride, frame.position, seconds, frame.world.scroll, bird)
    }
}

/** The hills and the road, the tandem on it, the hills in front and the weather over everything. */
@Composable
private fun YearReviewGroundLayers(layers: LandscapeLayers) {
    val ground = remember { Path() }
    YearReviewLayer {
        val frame = layers.frames.value
        val world = frame.world
        // Ahead of the trees, so that a test forgets those an earlier frame reported.
        world.drawn("ground", Rect.Zero)
        translate(top = size.height * RECEDE_DROP * world.recede) {
            drawFarHills(frame.scenery, world, 1f - SOFTENED * world.bare, ground)
            drawMiddleHills(frame.scenery, world, 1f - world.recede, ground)
        }
        val solid = (1f - world.bare) * world.groundShown
        if (solid > 0f) drawRidge(frame.scenery, world, solid, ground)
        val words = layers.ride.beside(frame.position.toInt())
        world.drawn("words", Rect(0f, 0f, words.x, words.y))
    }
    YearReviewLayer {
        val frame = layers.frames.value
        drawYearReviewTandem(frame.scenery, frame.world, layers.ride.accent, layers.seconds.value)
    }
    YearReviewLayer {
        val frame = layers.frames.value
        val front = 1f - frame.world.recede
        if (front > 0f) drawFrontHills(frame.scenery, frame.world, front, ground)
    }
    YearReviewLayer {
        val scenery = layers.frames.value.scenery
        val falls = scenery.snow > 0f || scenery.petals > 0f || scenery.leaves > 0f
        if (falls) drawFalling(scenery, layers.seconds.value, with(layers) { clear() }, layers.ride)
    }
}

/** A full-screen drawing that is redrawn only when something it reads changes. */
@Composable
private fun YearReviewLayer(draw: DrawScope.() -> Unit) {
    Canvas(Modifier.fillMaxSize().graphicsLayer(), draw)
}

/** The clouds' shapes, each around the origin, made once and moved to where they drift. */
private fun Density.yearReviewClouds(): List<Path> =
    List(YEAR_REVIEW_CLOUDS) { index ->
        val unit = (CLOUD_SMALLEST + CLOUD_SPREAD * yearReviewScatter(index, CLOUD_SALT)).dp.toPx()
        Path().apply {
            CLOUD_PUFFS.forEach { addOval(Rect(it.first * unit, unit * it.second)) }
            addRect(Rect(0f, 0f, unit * CLOUD_BASE.width, unit * CLOUD_BASE.height))
        }
    }

@Composable
private fun rememberLandscapeClock(moving: Boolean): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val start = withFrameMillis { it } - (seconds.floatValue * MILLIS_PER_SECOND).toLong()
        while (true) withFrameMillis { seconds.floatValue = (it - start) / MILLIS_PER_SECOND.toFloat() }
    }
    return seconds
}

private const val HILL_OWN_SHARE = 0.7f
private const val RECEDE_DROP = 0.2f
private const val SOFTENED = 0.6f
private const val CLOUD_SMALLEST = 16
private const val CLOUD_SPREAD = 14
private const val CLOUD_SALT = 10

/** Each puff's middle and radius, and the flat base's size, in units of the cloud. */
private val CLOUD_PUFFS = listOf(Offset(0f, 0f) to 1f, Offset(1.1f, -0.55f) to 1.25f, Offset(2.3f, 0f) to 0.95f)
private val CLOUD_BASE = Size(2.3f, 0.95f)
