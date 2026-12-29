package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import app.tandemforactual.ui.core.HALF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The legs of a galloping reindeer, as a function of its stride: 0 to 1 is one stride and 1 is 0 again. Four poses a
 * quarter stride apart are joined smoothly: stretched, gathering, gathered and reaching. Angles are degrees forward of
 * straight down, lengths dp, with the deer facing right.
 */

/** Where in its own stride something [lag] strides behind is after [strides]; standing still, every leg is stretched. */
internal fun yearReviewStride(
    strides: Float,
    lag: Float,
    moving: Boolean,
): Float = if (moving) (strides - lag).mod(1f) else STRETCHED

internal fun yearReviewThigh(
    stride: Float,
    front: Boolean,
): Float = joined(if (front) FRONT_THIGH else HIND_THIGH, stride)

/** How far the lower leg is bent from the upper one: front knees take the hoof back, hocks take it forward. */
internal fun yearReviewBend(
    stride: Float,
    front: Boolean,
): Float = joined(if (front) FRONT_BEND else HIND_BEND, stride)

/** The knee or hock from its hip. */
internal fun yearReviewKnee(
    stride: Float,
    front: Boolean,
): Offset = limb(yearReviewThigh(stride, front), UPPER_LEG)

/** The hoof from its hip. */
internal fun yearReviewHoof(
    stride: Float,
    front: Boolean,
): Offset {
    val bend = yearReviewBend(stride, front)
    val shin = yearReviewThigh(stride, front) + if (front) -bend else bend
    return yearReviewKnee(stride, front) + limb(shin, LOWER_LEG)
}

/** How far the body is above or below its line of flight. */
internal fun yearReviewBob(stride: Float): Float = -BOB * sin(stride * FULL_TURN)

/** How far the body is tipped, in degrees. */
internal fun yearReviewPitch(stride: Float): Float = -PITCH * sin(stride * FULL_TURN + PITCH_LEAD)

/** How far the head is nodded from the neck, in degrees. */
internal fun yearReviewNod(stride: Float): Float = NOD * cos(stride * FULL_TURN)

/** The evenly spaced [keys] of one loop joined by a smooth curve, at [stride]. */
private fun joined(
    keys: FloatArray,
    stride: Float,
): Float {
    val at = stride.mod(1f) * keys.size
    val index = at.toInt()
    val t = at - index
    val before = keys[(index + keys.size - 1) % keys.size]
    val from = keys[index % keys.size]
    val to = keys[(index + 1) % keys.size]
    val after = keys[(index + 2) % keys.size]
    val square = 2f * before - SQUARE_FROM * from + SQUARE_TO * to - after
    val cube = CUBE * (from - to) + after - before
    return from + HALF * t * (to - before + t * (square + t * cube))
}

private fun limb(
    degrees: Float,
    length: Float,
): Offset {
    val angle = degrees * PI.toFloat() / HALF_TURN
    return Offset(sin(angle) * length, cos(angle) * length)
}

internal const val UPPER_LEG = 8f
internal const val LOWER_LEG = 8f
private val FRONT_THIGH = floatArrayOf(68f, 18f, 36f, 72f)
private val FRONT_BEND = floatArrayOf(8f, 54f, 57f, 32f)
private val HIND_THIGH = floatArrayOf(-68f, -36f, 6f, -44f)
private val HIND_BEND = floatArrayOf(12f, 53f, 32f, 12f)
private const val STRETCHED = 0f
private const val FULL_TURN = 2f * PI.toFloat()
private const val HALF_TURN = 180f
private const val SQUARE_FROM = 5f
private const val SQUARE_TO = 4f
private const val CUBE = 3f
private const val BOB = 0.8f
private const val PITCH = 2f
private const val PITCH_LEAD = 0.8f
private const val NOD = 3f
