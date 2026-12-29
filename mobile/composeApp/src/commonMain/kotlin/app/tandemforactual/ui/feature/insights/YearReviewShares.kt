package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.PROJECT_URL
import kotlin.math.roundToInt

/** How long a bar or ring is beside [largest]; nothing for zero, negative or missing amounts. */
internal fun yearReviewFraction(
    amountMinor: Long,
    largestMinor: Long,
): Float =
    if (amountMinor <= 0L || largestMinor <= 0L) {
        0f
    } else {
        (amountMinor.toDouble() / largestMinor.toDouble()).coerceAtMost(1.0).toFloat()
    }

/** Total spending that shares are of, never less than the listed parts, which can exceed it after net refunds elsewhere. */
internal fun yearReviewShareBase(
    totalSpendingMinor: Long,
    partsMinor: List<Long>,
): Long = maxOf(totalSpendingMinor, partsMinor.sumOf { it.coerceAtLeast(0L) })

/** Whole percent of total spending; null when there is nothing to take a share of. */
internal fun yearReviewPercent(
    amountMinor: Long,
    totalSpendingMinor: Long,
): Int? =
    if (amountMinor <= 0L || totalSpendingMinor <= 0L) {
        null
    } else {
        (amountMinor.toDouble() * PERCENT / totalSpendingMinor.toDouble()).roundToInt()
    }

/** What [partsMinor] leave of [totalMinor] unexplained, or null when the total is unknown. */
internal fun yearReviewRemainder(
    totalMinor: Long?,
    partsMinor: List<Long>,
): Long? = totalMinor?.let { it - partsMinor.sum() }

/**
 * Money in and spending on one bar as long as the larger of the two. Up to [meetAt] is what both cover; from there to
 * [endAt] is what was left, or with [over] what was spent beyond money in.
 */
internal data class YearReviewSplit(
    val meetAt: Float,
    val endAt: Float,
    val over: Boolean,
)

internal fun yearReviewSplit(
    incomeMinor: Long,
    spendingMinor: Long,
): YearReviewSplit {
    val length = maxOf(incomeMinor, spendingMinor)
    val spentAt = yearReviewFraction(spendingMinor, length)
    val moneyInAt = yearReviewFraction(incomeMinor, length)
    return YearReviewSplit(
        meetAt = minOf(spentAt, moneyInAt),
        endAt = maxOf(spentAt, moneyInAt),
        over = spendingMinor > 0L && spendingMinor > incomeMinor,
    )
}

/** Which way a figure went over the year, so it can be said in words. */
internal enum class YearReviewTrend { UP, DOWN, SAME }

internal fun yearReviewTrend(changeMinor: Long): YearReviewTrend =
    when {
        changeMinor > 0L -> YearReviewTrend.UP
        changeMinor < 0L -> YearReviewTrend.DOWN
        else -> YearReviewTrend.SAME
    }

/** Which way the amount owed went: a debt account's balance is negative, so a rising balance is less debt. */
internal fun yearReviewDebtTrend(balanceChangeMinor: Long): YearReviewTrend = yearReviewTrend(-balanceChangeMinor)

/** Where one step of a running total starts and ends, as shares of the whole picture's width. */
internal data class YearReviewStep(
    val start: Float,
    val end: Float,
)

/** Each part stacked on the ones before it, on one scale that holds zero and every running total. */
internal fun yearReviewWaterfall(partsMinor: List<Long>): List<YearReviewStep> {
    val totals = partsMinor.runningFold(0L) { total, part -> total + part }
    val low = totals.min()
    val width = (totals.max() - low).toDouble()

    fun place(amountMinor: Long): Float = if (width <= 0.0) 0f else ((amountMinor - low) / width).toFloat()

    return totals.zipWithNext { from, to -> YearReviewStep(place(from), place(to)) }
}

/** Whether the cards' change is wholly a change in what is owed, so it can be called debt; a balance in credit can't. */
internal fun yearReviewCardReadsAsDebt(change: YearReviewCardChange): Boolean = change.balanceChangeMinor == -change.owedChangeMinor

private const val PERCENT = 100.0

/** What "Share Tandem" hands to the share sheet: [sentence] and the project's address, nothing from the year. */
internal fun yearReviewShareText(sentence: String): String = "$sentence $PROJECT_URL"
