package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.ui.design.theme.tandemReduceMotion

/** A drag comes to rest on a view: by snapping to it, or at once with reduced motion. */
@Composable
internal fun rememberYearReviewFling(
    scroll: ScrollState,
    page: Int,
): FlingBehavior {
    val snap =
        remember(page, scroll) {
            object : SnapLayoutInfoProvider {
                override fun calculateApproachOffset(
                    velocity: Float,
                    decayOffset: Float,
                ) = 0f

                override fun calculateSnapOffset(velocity: Float) = yearReviewSnapOffset(scroll.value, page, velocity)
            }
        }
    val jump =
        remember(snap) {
            object : FlingBehavior {
                override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                    scrollBy(snap.calculateSnapOffset(initialVelocity))
                    return 0f
                }
            }
        }
    val smooth = rememberSnapFlingBehavior(snap)
    return if (tandemReduceMotion) jump else smooth
}

/** From [value] to the start of a view: onwards or back the way it was flung, else the nearer one. */
internal fun yearReviewSnapOffset(
    value: Int,
    page: Int,
    velocity: Float,
): Float {
    if (page <= 0) return 0f
    val before = value / page * page
    val onwards = velocity > 0f || (velocity == 0f && value - before > page / 2)
    return (if (onwards && value != before) before + page - value else before - value).toFloat()
}
