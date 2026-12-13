package app.tandemforactual.ui.core.ui

/**
 * Counts two-finger taps: both fingers down together, barely moving, lifted within [tapMillis]. Two of them no more
 * than [gapMillis] apart make a double tap.
 */
internal class TwoFingerTaps(
    private val tapMillis: Long,
    private val gapMillis: Long,
) {
    private var lastTapEnd: Long? = null

    /** Whether this gesture finishes a two-finger double tap. */
    fun onGesture(
        fingers: Int,
        moved: Boolean,
        startMillis: Long,
        endMillis: Long,
    ): Boolean {
        val tap = fingers == 2 && !moved && endMillis - startMillis <= tapMillis
        val previous = lastTapEnd
        val doubleTap = tap && previous != null && startMillis - previous <= gapMillis
        lastTapEnd = if (tap && !doubleTap) endMillis else null
        return doubleTap
    }
}
