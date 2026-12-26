@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.core.format.formatLiveDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_empty_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_next_year
import app.tandemforactual.ui.generated.resources.insights_year_review_note
import app.tandemforactual.ui.generated.resources.insights_year_review_snapshot_today
import app.tandemforactual.ui.generated.resources.insights_year_review_story_categories
import app.tandemforactual.ui.generated.resources.insights_year_review_story_highlights
import app.tandemforactual.ui.generated.resources.insights_year_review_story_money
import app.tandemforactual.ui.generated.resources.insights_year_review_story_movement
import app.tandemforactual.ui.generated.resources.insights_year_review_story_retirement
import app.tandemforactual.ui.generated.resources.insights_year_review_story_rhythm
import app.tandemforactual.ui.generated.resources.insights_year_review_story_snapshot
import app.tandemforactual.ui.generated.resources.insights_year_review_story_start
import app.tandemforactual.ui.generated.resources.insights_year_review_through_date
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_title
import app.tandemforactual.ui.generated.resources.insights_year_review_year
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewFiguresContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    report: YearReviewFigures,
) {
    val pages = YearReviewPageCounter()
    val tandemSnapshot = rememberYearReviewTandemSnapshot(state, mobileSession, liveAccounts, liveBudgetMonth)
    if (!report.hasCountedActivity) {
        EmptyStateCard(
            stringResource(Res.string.insights_year_review_empty, report.year),
            stringResource(Res.string.insights_year_review_empty_detail),
        )
    } else {
        YearReviewMainStory(state, report, tandemSnapshot, pages)
    }
    MissingRatesMessage(report.missingRateCurrencies.sorted())
    YearReviewTandemStory(state, tandemSnapshot, pages)
    YearReviewRetirementStory(tandemSnapshot, navigation, pages)
    if (report.hasCountedActivity) YearReviewClosingStory(report, pages)
}

private class YearReviewPageCounter {
    private var value = 1

    fun next(): Int = value++
}

@Composable
private fun YearReviewMainStory(
    state: AppState,
    report: YearReviewFigures,
    snapshot: YearReviewTandemSnapshot,
    pages: YearReviewPageCounter,
) {
    YearReviewOpeningStory(state, report, pages)
    YearReviewMovementStory(state, report, pages)
    YearReviewCategoriesAndHighlightsStory(state, report, pages)
    YearReviewTriviaStory(report, snapshot, pages)
}

@Composable
private fun YearReviewOpeningStory(
    state: AppState,
    report: YearReviewFigures,
    pages: YearReviewPageCounter,
) {
    YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_start)) {
        Text(
            report.year.toString(),
            color = tandemPalette.accent,
            fontSize = TandemTypography.amountField,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Medium,
        )
        if (report.throughDate < "${report.year}-12-31") {
            Text(
                stringResource(Res.string.insights_year_review_through_date, formatLiveDate(report.throughDate)),
                color = tandemPalette.muted,
                fontSize = TandemTypography.body,
            )
        }
    }
    YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_money)) {
        YearReviewHero(state, report)
        YearReviewTotals(state, report)
    }
    YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_rhythm)) {
        YearReviewMonthly(state, report)
    }
}

@Composable
private fun YearReviewMovementStory(
    state: AppState,
    report: YearReviewFigures,
    pages: YearReviewPageCounter,
) {
    if (report.netWorthChangeMinor == null && report.accountClassChanges.none { it.accountClass != AccountClass.EVERYDAY }) return
    YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_movement)) {
        YearReviewNetWorth(state, report)
        YearReviewAccountClasses(state, report)
    }
}

@Composable
private fun YearReviewCategoriesAndHighlightsStory(
    state: AppState,
    report: YearReviewFigures,
    pages: YearReviewPageCounter,
) {
    if (report.categories.isNotEmpty() || report.payees.isNotEmpty()) {
        YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_categories)) {
            YearReviewBreakdown(state, report)
        }
    }
    if (report.biggestPurchase != null || report.busiestDay != null) {
        YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_story_highlights)) {
            YearReviewHighlights(state, report)
            InlineMessage(stringResource(Res.string.insights_year_review_note), InlineMessageKind.INFO)
        }
    }
}

@Composable
private fun YearReviewTriviaStory(
    report: YearReviewFigures,
    snapshot: YearReviewTandemSnapshot,
    pages: YearReviewPageCounter,
) {
    YearReviewStoryPage(pages.next(), stringResource(Res.string.insights_year_review_trivia_title)) {
        YearReviewTrivia(report, snapshot)
    }
}

@Composable
private fun YearReviewTandemStory(
    state: AppState,
    snapshot: YearReviewTandemSnapshot,
    pages: YearReviewPageCounter,
) {
    if (!snapshot.hasContent) return
    YearReviewStoryPage(
        number = pages.next(),
        title = stringResource(Res.string.insights_year_review_story_snapshot),
        description = stringResource(Res.string.insights_year_review_snapshot_today),
    ) {
        YearReviewTandemSnapshot(state, snapshot)
    }
}

@Composable
private fun YearReviewRetirementStory(
    snapshot: YearReviewTandemSnapshot,
    navigation: AppNavigation,
    pages: YearReviewPageCounter,
) {
    if (snapshot.retirementPlans == 0) return
    YearReviewStoryPage(
        number = pages.next(),
        title = stringResource(Res.string.insights_year_review_story_retirement),
        description = stringResource(Res.string.insights_year_review_snapshot_today),
    ) {
        YearReviewRetirementSummary(snapshot, navigation)
    }
}

@Composable
private fun YearReviewClosingStory(
    report: YearReviewFigures,
    pages: YearReviewPageCounter,
) {
    YearReviewStoryPage(
        number = pages.next(),
        title = stringResource(Res.string.insights_year_review_next_year, report.year + 1),
        description = stringResource(Res.string.insights_year_review_year, report.year),
    ) {
        Text(
            report.year.toString(),
            color = tandemPalette.accent,
            fontSize = TandemTypography.amountField,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Medium,
        )
    }
}
