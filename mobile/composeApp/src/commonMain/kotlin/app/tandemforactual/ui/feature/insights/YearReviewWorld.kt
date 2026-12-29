package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.util.lerp
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.core.HALF_TURN_DEGREES
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.design.theme.TandemScenery
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * How far the tandem's wheels have turned at [position] of the pages, in radians. It depends on nothing else, so they
 * turn the way the pages are dragged whatever size the bicycle is and wherever it stands.
 */
internal fun yearReviewWheelAngle(position: Float): Float = position * RADIANS_PER_PAGE

/** Everything the landscape reads while it draws, so that moving it never recomposes anything. Lengths are in px. */
internal class YearReviewRide(
    val sceneries: List<TandemScenery>,
    /** Each month's hill, 0 to 1, January first. */
    val months: List<Float>,
    val position: () -> Float,
    /** Whether the pages have come to rest. */
    val settled: () -> Boolean,
    /** 0 while the hills stand at full height, 1 while only the road is left below a dense page. */
    val recede: () -> Float,
    /** The same for the sun and moon, which a page with open sky keeps although its hills give way. */
    val skyRecede: () -> Float,
    /** 1 on a page whose content takes the whole window, with no road or hills near. */
    val bare: () -> Float,
    /** Above this there may be text, so nothing drifts there. */
    val clearTop: () -> Float,
    /** Where the words end on the page at an index, at most the height of the screen. */
    val pageTop: (Int) -> Float,
    /** The system bar under the road. */
    val foot: Float,
    /** The pages that draw a road and a bicycle of their own. */
    val riderlessPages: Set<Int>,
    /** The share of the width the bicycle may not ride on because of a hinge, or null. */
    val hinge: ClosedFloatingPointRange<Float>?,
    val accent: Color,
    val moving: Boolean,
    /** Whether the cover's words stand beside the scene, so that the bicycle keeps to the other side. */
    val bikeAside: Boolean = false,
    /** Where the page's content ends, which the road stays below. */
    val contentBottom: () -> Float = { 0f },
    /** Where the last line of the page at an index ends, or 0 where its content takes the whole window. */
    val pageFloor: (Int) -> Float = { 0f },
    /** The right and bottom edges of the words that stand beside the scene on the page at an index. */
    val beside: (Int) -> Offset = { Offset.Zero },
    val drawn: (String, Rect) -> Unit = { _, _ -> },
) {
    /** Between two pages, what each has [onPage] turns into the other's as they do. */
    fun between(
        position: Float,
        onPage: (Int) -> Float,
    ): Float {
        val from = position.toInt().coerceIn(0, sceneries.lastIndex)
        val to = (from + 1).coerceAtMost(sceneries.lastIndex)
        return lerp(onPage(from), onPage(to), (position - from).coerceIn(0f, 1f))
    }

    /** 0 where [page]'s words cover something with these left and top edges, 1 once it is [ramp] clear of them. */
    fun clearOfWords(
        page: Int,
        left: Float,
        top: Float,
        ramp: Float,
    ): Float {
        val words = beside(page)
        // Clear beside the words or below them, fading in over [ramp] past either edge.
        return if (words.x <= 0f) 1f else (maxOf(left - words.x, top - words.y) / ramp).coerceIn(0f, 1f)
    }
}

/** A test's way to learn where the scene's parts are drawn, an empty box for one that is left out. */
internal val LocalYearReviewDrawn = compositionLocalOf<(String, Rect) -> Unit> { { _, _ -> } }

/** Where the bicycle stands: the middle between its wheels, and how far it leans. */
internal data class YearReviewStance(
    val middle: Offset,
    val degrees: Float,
)

/** How fast the road's own layer passes, as a share of the pages' speed. */
internal const val YEAR_REVIEW_NEAR_PARALLAX = 0.6f

/** Where things stand in the world the pages scroll across. */
internal class YearReviewWorld(
    private val size: Size,
    private val ride: YearReviewRide,
    private val position: Float,
    private val density: Float,
) {
    private val pages = ride.sceneries.size
    private val journey = if (pages > 1) position / (pages - 1) else COVER_ONLY_JOURNEY
    val scroll: Float = if (ride.moving) position * size.width else 0f
    private val nearLength = size.width * (1f + (pages - 1) * YEAR_REVIEW_NEAR_PARALLAX)
    val recede: Float = ride.recede()
    val skyRecede: Float = ride.skyRecede()
    val foot: Float get() = ride.foot
    val bare: Float = ride.bare()

    /** How much of the taller cover scene shows. */
    val tall: Float = (1f - position).coerceIn(0f, 1f) * (1f - recede)
    private val from = floor(position).toInt()
    private val toward = position - from
    private val here = presence(from)
    private val there = presence(from + 1)

    /** 0 on a page that rides by itself, 1 on one that does not. */
    val roadShown: Float = lerp(here, there, toward)
    private val wantedScale =
        lerp(1f + COVER_GROWTH * tall + FINISH_GROWTH * (position - (pages - 2)).coerceIn(0f, 1f), SMALL_BIKE, recede)
    private val contentBottom = ride.contentBottom()
    private val lowest = size.height - ride.foot - STRIP_GROUND * density

    /**
     * The height [y] of a hill whose highest point is [crest] and which rolls over [swell], lowered and flattened as far
     * as it takes to pass under the page's last line. It stays a curve.
     */
    fun lowered(
        y: Float,
        crest: Float,
        swell: Float,
    ): Float {
        val drop = (floor - crest).coerceAtLeast(0f)
        return y + drop - (y - crest) * HILL_FLATTENING * (drop / swell).coerceAtMost(1f)
    }

    /** Where the pages' last lines end, moving from one to the next as they turn. */
    val floor: Float = ride.between(position, ride.pageFloor)

    /** 0 where a page's content reaches into the ground, which is then left out. */
    val groundShown: Float = ride.between(position) { if (ride.pageTop(it) > lowest - GROUND_CLEARANCE * density) 0f else 1f }

    /** Smaller where the content leaves less room above the road. */
    val bikeScale: Float =
        if (contentBottom <= 0f) {
            wantedScale
        } else {
            minOf(wantedScale, maxOf(SMALL_BIKE, (lowest - contentBottom) / (BIKE_HEIGHT * density)))
        }

    /** 1 where the road has room for the riders under the last line, 0 where they would ride behind it. */
    val bikeRoom: Float =
        if (contentBottom <= 0f) {
            1f
        } else {
            // A short ramp, so that the riders are never left half faded on a page.
            val needed = BIKE_HEIGHT * SMALL_BIKE * density
            (((lowest - contentBottom) / needed - ROOM_FROM) / ROOM_RAMP).coerceIn(0f, 1f)
        }

    /** The top of the riders' heads, or null where no riders are drawn. */
    val ridersTop: Float?
        get() =
            if (bikeRoom <= 0f || roadShown <= 0f) null else ridge(bikeX) - BIKE_HEIGHT * bikeScale * density

    /**
     * How much of a tree or house shows: none where on a page its foot less [needed] would be above the last line, or
     * the words beside the scene would cover its [left] and [top] edges, and fading between pages that differ.
     * [parallax] is the share of the pages' speed it passes at.
     */
    fun standing(
        left: Float,
        top: Float,
        needed: Float,
        parallax: Float,
    ): Float {
        val ramp = FADE_RAMP * density
        val speed = if (ride.moving) size.width * parallax else 0f
        return ride.between(position) { page ->
            val under = ride.pageFloor(page)
            val below = if (under <= 0f) 1f else ((needed - under) / ramp).coerceIn(0f, 1f)
            below * ride.clearOfWords(page, left + (position - page) * speed, top, ramp)
        }
    }

    fun drawn(
        what: String,
        box: Rect,
    ) = ride.drawn(what, box)

    private val highest =
        if (contentBottom <= 0f) 0f else minOf(lowest, contentBottom + BIKE_HEIGHT * wantedScale * density)

    val bikeX: Float = ridingPast(bikeAt(aside(size.width * (BIKE_START + (BIKE_END - BIKE_START) * journey))))

    val wheelAngle: Float = yearReviewWheelAngle(position)

    private fun aside(x: Float): Float = if (ride.bikeAside) lerp(x, size.width * BIKE_ASIDE, tall) else x

    private fun presence(page: Int): Float = if (page in ride.riderlessPages) 0f else 1f

    private fun bikeAt(wanted: Float): Float {
        val hinge = ride.hinge ?: return wanted
        return if (wanted / size.width in hinge) size.width * (hinge.start - HINGE_CLEARANCE) else wanted
    }

    /** Rides off ahead as a page with its own bicycle arrives, and back in from behind as it leaves. */
    private fun ridingPast(at: Float): Float {
        val away = OFF_SCREEN * density
        return when {
            here == 1f && there == 1f -> at
            here == 1f -> lerp(at, size.width + away, toward)
            there == 1f -> lerp(-away, at, toward)
            else -> -away
        }
    }

    /** The road's height under [x] on screen. */
    fun ridge(x: Float): Float = lerp(maxOf(scenicRidge(x), highest), lowest, recede)

    private fun scenicRidge(x: Float): Float {
        val months = ride.months
        val along = ((x + scroll * YEAR_REVIEW_NEAR_PARALLAX) / nearLength).coerceIn(0f, 1f)
        var value = 0f
        if (months.isNotEmpty()) {
            val at = (along * months.size - HALF).coerceIn(0f, months.lastIndex.toFloat())
            val index = floor(at).toInt()
            val next = (index + 1).coerceAtMost(months.lastIndex)
            val eased = (1f - cos((at - index) * PI.toFloat())) / 2f
            value = months[index] + (months[next] - months[index]) * eased
        }
        val roll = sin((x + scroll * YEAR_REVIEW_NEAR_PARALLAX) / (ROLL_LENGTH * density)) * ROLL_HEIGHT
        val rise = minOf(size.height * NEAR_RISE, NEAR_RISE_MOST * density)
        return size.height * (NEAR_BASE - roll - COVER_LIFT * tall) - rise * value
    }

    fun monthX(month: Int): Float = nearLength * (month + HALF) / MONTHS_PER_YEAR - scroll * YEAR_REVIEW_NEAR_PARALLAX

    /** Both wheels on the road, [half] the wheelbase either side of the bicycle's middle. */
    fun stance(half: Float): YearReviewStance {
        var near = 0f
        var far = half
        repeat(STANCE_STEPS) {
            val reach = (near + far) / 2f
            if (hypot(2 * reach, ridge(bikeX + reach) - ridge(bikeX - reach)) > 2 * half) far = reach else near = reach
        }
        val rear = ridge(bikeX - near)
        val front = ridge(bikeX + near)
        return YearReviewStance(
            Offset(bikeX, (rear + front) / 2f),
            atan2(front - rear, 2 * near) * HALF_TURN_DEGREES / PI.toFloat(),
        )
    }
}

private const val COVER_ONLY_JOURNEY = 0.35f
private const val STANCE_STEPS = 10
private const val ROOM_FROM = 0.86f
private const val ROOM_RAMP = 0.04f
private const val BIKE_START = 0.3f
private const val BIKE_END = 0.68f
private const val BIKE_ASIDE = 0.72f
private const val HINGE_CLEARANCE = 0.14f
private const val NEAR_BASE = 0.9f
private const val NEAR_RISE = 0.04f
private const val NEAR_RISE_MOST = 36f
private const val STRIP_GROUND = 16f
private const val GROUND_CLEARANCE = 2f
private const val FADE_RAMP = 12f
private const val ROLL_LENGTH = 90f
private const val ROLL_HEIGHT = 0.006f
private const val COVER_LIFT = 0.1f
private const val COVER_GROWTH = 0.7f
private const val FINISH_GROWTH = 0.05f
private const val SMALL_BIKE = 0.6f
private const val HILL_FLATTENING = 0.4f
private const val OFF_SCREEN = 120f

/** The tandem's height in dp at its ordinary size. */
private const val BIKE_HEIGHT = 88f

/** About two and a half turns of a wheel. */
private const val RADIANS_PER_PAGE = 15f
