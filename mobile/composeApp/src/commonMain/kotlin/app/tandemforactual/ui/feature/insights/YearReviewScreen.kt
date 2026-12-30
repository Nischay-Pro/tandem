@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.isCreditCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_detail
import app.tandemforactual.ui.generated.resources.loading_content_failed
import app.tandemforactual.ui.generated.resources.route_year_review
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
) {
    YearReviewSwitchable(state, navigation, mobileSession) {
        YearReviewContent(state, navigation, mobileSession, liveAccounts, liveBudgetMonth)
    }
}

@Composable
private fun YearReviewContent(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
) {
    val today = rememberTodayIsoDate()
    val currentYear = today.take(4).toInt()
    val currentYearAvailable = today >= "$currentYear-12-01"
    val daysUntilUnlock = daysUntilDecemberFirst(today)
    val availableYears =
        remember(mobileSession.budgetMonthIds, currentYear, currentYearAvailable) {
            availableReviewYears(mobileSession.budgetMonthIds, currentYear, currentYearAvailable)
        }
    if (availableYears.isEmpty()) {
        YearReviewWaiting(state, navigation.back, currentYear, daysUntilUnlock)
        return
    }
    var selectedYear by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(availableYears.first()) }
    var page by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(0) }
    var showingAllYears by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    YearReviewSelectionEffect(state.selectedBudgetId, availableYears, currentYear, currentYearAvailable, selectedYear) {
        page = 0
        selectedYear = it
    }
    val counting = rememberAppCounting(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val year = selectedYear
    val debtTerms = mobileSession.planning.debtTerms
    val cardIds = remember(liveAccounts, debtTerms) { liveAccounts.filter { it.isCreditCard(debtTerms) }.map { it.id }.toSet() }
    var sharing by rememberSaveable(state.selectedBudgetId) { mutableStateOf(false) }
    val explaining = remember { mutableStateOf(false) }
    val load = rememberYearReviewLoad(state.selectedBudgetId, mobileSession, counting, names, cardIds, today, year)
    val actions =
        YearReviewStoryActions(initialPage = page, onPage = { page = it }, onClose = navigation.back, onShare = { sharing = true }) {
            YearReviewArchive(
                availableYears,
                selectedYear,
                showingAllYears,
                currentYear,
                currentYearAvailable,
                daysUntilUnlock,
                {
                    page = 0
                    selectedYear = it
                },
                { showingAllYears = !showingAllYears },
            )
        }
    val loaded = load.report
    if (loaded is LoadState.Error) {
        YearReviewNotice(state, year.toString(), navigation.back) {
            ErrorState(stringResource(Res.string.loading_content_failed), load.retry, Modifier.fillMaxWidth())
        }
    } else {
        val report = (loaded as? LoadState.Ready)?.value?.takeIf { it.year == year }
        CompositionLocalProvider(
            LocalYearReviewCovered provides ((sharing && report != null) || explaining.value),
            LocalYearReviewExplaining provides explaining,
        ) {
            YearReviewStory(state, navigation, mobileSession, liveAccounts, liveBudgetMonth, year, report, actions)
        }
        report?.takeIf { sharing }?.let { YearReviewShareSheet(state, it) { sharing = false } }
    }
}

/** Moves to the new year once it opens, and off a year that is no longer there. */
@Composable
private fun YearReviewSelectionEffect(
    budgetId: String,
    availableYears: List<Int>,
    currentYear: Int,
    currentYearAvailable: Boolean,
    selectedYear: Int,
    select: (Int) -> Unit,
) {
    var sawCurrentYearUnlock by rememberSaveable(budgetId, currentYear) { mutableStateOf(currentYearAvailable) }
    LaunchedEffect(availableYears, currentYearAvailable) {
        if (currentYearAvailable && !sawCurrentYearUnlock) {
            select(currentYear)
            sawCurrentYearUnlock = true
        } else if (selectedYear !in availableYears) {
            select(availableYears.first())
        }
    }
}

/** A single page on the winter dawn, for when there is no story to tell. */
@Composable
private fun YearReviewNotice(
    state: AppState,
    label: String,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val title = stringResource(Res.string.route_year_review)
    val page = YearReviewStagePage(YearReviewPageKind.COVER, YearReviewTone.BOLD, yearReviewSeason(0, 1), title)
    YearReviewStage(state, listOf(page), emptyList(), label, 0, {}, onClose) {
        YearReviewPageLayout(title = title, hero = { content() })
    }
}

@Composable
private fun YearReviewWaiting(
    state: AppState,
    onClose: () -> Unit,
    currentYear: Int,
    daysUntilUnlock: Int,
) {
    YearReviewNotice(state, currentYear.toString(), onClose) {
        Text(
            pluralStringResource(Res.plurals.insights_year_review_waiting_detail, daysUntilUnlock, daysUntilUnlock, currentYear),
            color = yearReviewScene.content,
            fontSize = TandemTypography.pageTitle,
            lineHeight = TandemTypography.textLineHeight,
        )
    }
}
