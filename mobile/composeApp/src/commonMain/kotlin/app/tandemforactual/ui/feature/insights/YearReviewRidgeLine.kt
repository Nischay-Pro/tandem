package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import app.tandemforactual.ui.core.HALF
import app.tandemforactual.ui.core.HALF_TURN_DEGREES
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A smooth line with a value for each month across [width] from [left]. It passes through every one and never rises
 * above or dips below the two it joins. Beyond the first and the last it stays level, or comes softly down to [ground].
 */
internal data class YearReviewRidgeLine(
    val left: Float,
    val width: Float,
    val values: List<Float>,
    val ground: Float? = null,
) {
    fun at(x: Float): Float {
        val month = width / values.size
        val place = (x - left) / month - HALF
        val along = place.coerceIn(0f, values.lastIndex.toFloat())
        val index = floor(along).toInt()
        val next = (index + 1).coerceAtMost(values.lastIndex)
        val t = along - index
        val rest = 1f - t
        val curve =
            values[index] * rest * rest * (1f + 2f * t) + values[next] * t * t * (1f + 2f * rest) +
                slope(index) * t * rest * rest - slope(next) * t * t * rest
        val floorLevel = ground ?: return curve
        // The foot is the broader the higher the end stands, and never narrower than a month.
        val foot = max(month, abs(floorLevel - curve) * FOOT_PER_RISE)
        val beyond = abs(place - along) * month
        return curve + (floorLevel - curve) * eased((beyond / foot).coerceAtMost(1f))
    }

    /** The curve's slope at a month: level at a peak, a valley and both ends. */
    private fun slope(index: Int): Float {
        if (index <= 0 || index >= values.lastIndex) return 0f
        val before = values[index] - values[index - 1]
        val after = values[index + 1] - values[index]
        return if (before * after <= 0f) 0f else 2f * before * after / (before + after)
    }
}

private fun eased(t: Float): Float = t * t * (CUBIC - 2f * t)

/** How far, 0 to 1, the land has come down at [x], up to [reach] beyond either side of a page [width] wide. */
internal fun yearReviewEdgeFall(
    x: Float,
    width: Float,
    reach: Float,
): Float {
    val beyond = max(-x, x - width)
    return if (beyond <= 0f) {
        0f
    } else if (beyond >= reach) {
        1f
    } else {
        eased(beyond / reach)
    }
}

/**
 * How much, 0 to 1, of the range's height shows at [x] beside words [clear] wide: none under them, all of it half a month
 * [cell] further on, and everywhere when there are none.
 */
internal fun yearReviewCalm(
    x: Float,
    clear: Float,
    cell: Float,
): Float = if (clear <= 0f) 1f else eased(((x - clear) / cell + HALF).coerceIn(0f, 1f))

/** How far the month page's land runs on past its sides: it grows out of nothing as the page comes into view. */
internal fun yearReviewEdgeReach(
    shown: Float,
    width: Float,
    longest: Float,
): Float = (shown * width * REACH_GROWTH).coerceIn(0f, longest)

/** How long a ride from month [from] to month [to] takes: the same time for every month, and one soft ramp. */
internal fun yearReviewRideMillis(
    from: Float,
    to: Float,
): Int = if (from == to) 0 else (abs(to - from) * MONTH_MILLIS + RAMP_MILLIS).roundToInt()

/** The share of a ride [millis] long spent setting off, and again stopping. */
internal fun yearReviewRideRamp(millis: Int): Float = if (millis <= 0) 0f else (RAMP_MILLIS / millis).coerceAtMost(HALF)

/** How much of the way is done [time] into a ride that spends [ramp] of its time setting off and as much stopping. */
internal fun yearReviewRideShare(
    time: Float,
    ramp: Float,
): Float {
    if (ramp <= 0f) return time
    val speed = 1f / (1f - ramp)
    val rest = 1f - time
    return when {
        time < ramp -> speed * time * time / (2f * ramp)
        rest < ramp -> 1f - speed * rest * rest / (2f * ramp)
        else -> speed * (time - ramp / 2f)
    }
}

/** Both wheels on [line], [half] the wheelbase either side of [x], never leaning more than a bicycle plausibly does. */
internal fun yearReviewStance(
    line: YearReviewRidgeLine,
    x: Float,
    half: Float,
): YearReviewStance {
    var near = 0f
    var far = half
    repeat(STANCE_STEPS) {
        val reach = (near + far) / 2f
        if (hypot(2 * reach, line.at(x + reach) - line.at(x - reach)) > 2 * half) far = reach else near = reach
    }
    val rear = line.at(x - near)
    val front = line.at(x + near)
    val degrees = atan2(front - rear, 2 * near) * HALF_TURN_DEGREES / PI.toFloat()
    return YearReviewStance(Offset(x, (rear + front) / 2f), degrees.coerceIn(-STEEPEST_LEAN, STEEPEST_LEAN))
}

private const val CUBIC = 3f
private const val FOOT_PER_RISE = 1.5f
private const val REACH_GROWTH = 3f
private const val MONTH_MILLIS = 900f
private const val RAMP_MILLIS = 300f
private const val STANCE_STEPS = 12
private const val STEEPEST_LEAN = 45f
