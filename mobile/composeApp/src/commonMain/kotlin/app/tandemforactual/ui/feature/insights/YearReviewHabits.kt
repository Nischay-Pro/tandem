package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.importing.isoDayNumber

/** Habits told from the dates of the year's purchases alone. */
internal data class YearReviewHabits(
    val longestQuietDays: Int = 0,
    val mostPurchasesInADay: Int = 0,
)

internal fun yearReviewHabits(purchases: List<YearReviewPaidPurchase>): YearReviewHabits {
    val days = purchases.mapNotNull { isoDayNumber(it.date) }
    return YearReviewHabits(yearReviewLongestQuietRun(days), yearReviewMostInOneDay(days))
}

/** The most days in a row without a purchase, between the first and the last one, so an unrecorded start never counts. */
internal fun yearReviewLongestQuietRun(purchaseDays: List<Int>): Int =
    purchaseDays
        .distinct()
        .sorted()
        .zipWithNext { from, to -> to - from - 1 }
        .maxOrNull() ?: 0

internal fun yearReviewMostInOneDay(purchaseDays: List<Int>): Int =
    purchaseDays
        .groupingBy { it }
        .eachCount()
        .values
        .maxOrNull() ?: 0

/** The percentage of purchases made on a Saturday or Sunday, from counts Monday first; null with too few to tell. */
internal fun yearReviewWeekendPercent(weekdayCounts: List<Int>): Int? {
    val total = weekdayCounts.sum()
    if (weekdayCounts.size != DAYS || total < MIN_PURCHASES_TO_TELL) return null
    return (weekdayCounts.drop(WEEKDAYS).sum() * YEAR_REVIEW_PERCENT + total / 2) / total
}

private const val DAYS = 7
private const val WEEKDAYS = 5
internal const val YEAR_REVIEW_PERCENT = 100
private const val MIN_PURCHASES_TO_TELL = 50
