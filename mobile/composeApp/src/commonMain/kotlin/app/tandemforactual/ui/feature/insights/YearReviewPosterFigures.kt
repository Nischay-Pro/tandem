package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.format.roundForDisplay

/** What a shared picture can say: figures of the year only, never a name. */
internal enum class YearReviewPosterFigure {
    MONEY_IN,
    SPENT,
    LEFT,
    OVER,
    PURCHASES,
    CATEGORIES,
    BUSIEST_WEEKDAY,
}

internal data class YearReviewPosterLine(
    val figure: YearReviewPosterFigure,
    val value: Long,
)

/** Amounts need to be asked for, and can't be while they are hidden or some couldn't be converted. */
internal fun yearReviewPosterOffersAmounts(
    report: YearReviewFigures,
    amountsHidden: Boolean,
): Boolean =
    !amountsHidden && report.unconvertedTransactionCurrencies.isEmpty() &&
        (report.incomeMinor != 0L || report.spendingMinor != 0L)

internal fun yearReviewPosterLines(
    report: YearReviewFigures,
    includeAmounts: Boolean,
): List<YearReviewPosterLine> {
    // Whole units; what's left comes from the rounded two, so the three always add up as shown.
    val moneyIn = roundForDisplay(report.incomeMinor, 0)
    val spent = roundForDisplay(report.spendingMinor, 0)
    val kept = moneyIn - spent
    val money =
        listOf(
            YearReviewPosterLine(YearReviewPosterFigure.MONEY_IN, moneyIn),
            YearReviewPosterLine(YearReviewPosterFigure.SPENT, spent),
            YearReviewPosterLine(
                if (kept < 0L) YearReviewPosterFigure.OVER else YearReviewPosterFigure.LEFT,
                if (kept < 0L) -kept else kept,
            ),
        ).takeIf { includeAmounts }.orEmpty()
    val counts =
        listOfNotNull(
            YearReviewPosterLine(YearReviewPosterFigure.PURCHASES, report.purchaseCount.toLong()),
            YearReviewPosterLine(YearReviewPosterFigure.CATEGORIES, report.allCategorySpending.size.toLong()),
            report.mostTransactionsWeekday?.let { YearReviewPosterLine(YearReviewPosterFigure.BUSIEST_WEEKDAY, it.toLong()) },
        ).filter { it.value > 0L }
    return money + counts
}
