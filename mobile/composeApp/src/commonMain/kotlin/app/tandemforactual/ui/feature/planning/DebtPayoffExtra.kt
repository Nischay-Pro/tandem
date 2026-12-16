package app.tandemforactual.ui.feature.planning

import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT

private val EXTRA_STEP_UNITS = listOf(0L, 1L, 2L, 5L, 10L, 20L)

/** The chosen extra payment while it is still offered, otherwise none. */
internal fun debtPayoffExtra(
    chosen: Long?,
    steps: List<Long>,
): Long = chosen?.takeIf { it in steps } ?: steps.first()

/** Extra-payment choices scaled to the debts' minimums, so they make sense in any currency. */
internal fun debtPayoffExtraSteps(minimumTotalMinor: Long): List<Long> {
    val target = maxOf(HUNDREDTHS_PER_UNIT, minimumTotalMinor / 10)
    val unit =
        generateSequence(1L) { it * 10 }
            .takeWhile { it <= target }
            .flatMap { sequenceOf(it, it * 2, it * 5) }
            .filter { it in HUNDREDTHS_PER_UNIT..target }
            .max()
    return EXTRA_STEP_UNITS.map { it * unit }
}
