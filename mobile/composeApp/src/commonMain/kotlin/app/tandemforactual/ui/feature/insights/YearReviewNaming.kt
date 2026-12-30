package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_poster_busiest
import app.tandemforactual.ui.generated.resources.insights_year_review_story_highlights
import org.jetbrains.compose.resources.StringResource

/** Whether the review may name places and single out a purchase: unless the figures show a hard year. */
internal fun yearReviewNamesSpending(report: YearReviewFigures): Boolean = !yearReviewHardYear(report)

/** The places the review names. */
internal fun yearReviewNamedPayees(report: YearReviewFigures): List<YearReviewPayee> =
    report.payees.takeIf { yearReviewNamesSpending(report) }.orEmpty()

/** The purchases the review may single out. */
internal fun yearReviewNamedPurchases(report: YearReviewFigures): List<YearReviewPurchase> =
    report.largestPurchases.takeIf { yearReviewNamesSpending(report) }.orEmpty()

/** A purchase to single out or, where none is named, the busiest weekday alone. */
internal fun yearReviewHasMoments(report: YearReviewFigures): Boolean =
    if (yearReviewNamesSpending(report)) report.biggestPurchase != null else yearReviewWeekdayHabit(report) != null

internal fun yearReviewShownPurchase(
    report: YearReviewFigures,
    hidden: Set<String>,
): YearReviewPurchase? = yearReviewNamedPurchases(report).firstOrNull { it.id !in hidden }

/** Named for the day where the page has one to show and no purchase. */
internal fun yearReviewMomentsTitle(
    report: YearReviewFigures,
    hidden: Set<String>,
): StringResource =
    if (yearReviewShownPurchase(report, hidden) == null && yearReviewWeekdayHabit(report) != null) {
        Res.string.insights_year_review_poster_busiest
    } else {
        Res.string.insights_year_review_story_highlights
    }

internal fun yearReviewWeekdayHabit(report: YearReviewFigures): Int? =
    report.mostTransactionsWeekday?.takeIf { report.mostTransactionsWeekdayCount >= MIN_WEEKDAY_PURCHASES }

private const val MIN_WEEKDAY_PURCHASES = 3
