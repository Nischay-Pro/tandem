package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.sin

/*
 * How the heavy sleigh moves: one slow, soft wave on its own clock, never the deer's stride.
 */

/** How far the sleigh is above or below its path [seconds] into a flight, in dp. */
internal fun yearReviewSleighSway(seconds: Float): Float = SWAY * sin(seconds * FULL_TURN / WAVE_SECONDS)

/** How far the sleigh is tipped [seconds] into a flight, in degrees. */
internal fun yearReviewSleighTip(seconds: Float): Float = TIP * sin(seconds * FULL_TURN / WAVE_SECONDS - TIP_LAG)

/**
 * The height at [x] of a flight across [width], and its slope there in degrees, as an [Offset]. It is one parabola,
 * lowest sag at [apex], no deeper than [depth] and shallow enough to end inside [lowest] at both edges plus [margin].
 */
internal fun yearReviewFlight(
    x: Float,
    width: Float,
    apex: Offset,
    lowest: Float,
    depth: Float,
    margin: Float,
): Offset {
    val farthest = maxOf(abs(-margin - apex.x), abs(width + margin - apex.x)) / width
    val sag = minOf(depth, (lowest - apex.y).coerceAtLeast(0f) / (farthest * farthest))
    val away = (x - apex.x) / width
    return Offset(apex.y + sag * away * away, atan(2f * sag * away / width) * HALF_TURN / PI.toFloat())
}

private const val SWAY = 1f
private const val TIP = 1f
private const val WAVE_SECONDS = 3f
private const val TIP_LAG = 1f
private const val FULL_TURN = 2f * PI.toFloat()
private const val HALF_TURN = 180f
