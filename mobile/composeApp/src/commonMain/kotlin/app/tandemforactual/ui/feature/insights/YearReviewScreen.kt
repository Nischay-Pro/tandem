@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.hingeSplit
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.readablePadding
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_empty_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_next_year
import app.tandemforactual.ui.generated.resources.insights_year_review_note
import app.tandemforactual.ui.generated.resources.insights_year_review_show_all_years
import app.tandemforactual.ui.generated.resources.insights_year_review_show_recent_years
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
import app.tandemforactual.ui.generated.resources.insights_year_review_title
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_title
import app.tandemforactual.ui.generated.resources.insights_year_review_unlocking_soon
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_title
import app.tandemforactual.ui.generated.resources.insights_year_review_year
import app.tandemforactual.ui.generated.resources.insights_year_review_year_subtitle
import app.tandemforactual.ui.generated.resources.loading_content_failed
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
    val today = rememberTodayIsoDate()
    val currentYear = today.take(4).toInt()
    val currentYearAvailable = today >= "$currentYear-12-01"
    val daysUntilUnlock = daysUntilDecemberFirst(today)
    val availableYears =
        remember(mobileSession.budgetMonthIds, currentYear, currentYearAvailable) {
            availableReviewYears(mobileSession.budgetMonthIds, currentYear, currentYearAvailable)
        }
    val hinge = LocalWindowHinge.current
    val density = LocalDensity.current.density
    var containerLeftPx by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { containerLeftPx = it.positionInWindow().x },
    ) {
        val split = hingeSplit(hinge, containerLeftPx, maxWidth.value * density, density)
        val paneModifier =
            Modifier
                .fillMaxSize()
                .then(split?.let { Modifier.padding(start = (it.first + it.second).dp) } ?: Modifier)
        if (availableYears.isEmpty()) {
            YearReviewWaiting(currentYear, daysUntilUnlock, paneModifier)
        } else {
            YearReviewLoadedScreen(
                state,
                navigation,
                mobileSession,
                liveAccounts,
                liveBudgetMonth,
                today,
                currentYear,
                currentYearAvailable,
                daysUntilUnlock,
                availableYears,
                paneModifier,
            )
        }
    }
}

@Composable
private fun YearReviewWaiting(
    currentYear: Int,
    daysUntilUnlock: Int,
    modifier: Modifier,
) {
    PageColumn(verticalSpacing = TandemSpacing.large, modifier = modifier) {
        YearReviewHeading()
        EmptyStateCard(
            stringResource(Res.string.insights_year_review_waiting_title, currentYear),
            pluralStringResource(
                Res.plurals.insights_year_review_waiting_detail,
                daysUntilUnlock,
                daysUntilUnlock,
                currentYear,
            ),
        )
    }
}

@Composable
private fun YearReviewLoadedScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    today: String,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    availableYears: List<Int>,
    modifier: Modifier,
) {
    var selectedYear by rememberSaveable(state.selectedBudgetId) {
        mutableIntStateOf(availableYears.firstOrNull() ?: currentYear)
    }
    var showingAllYears by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(0) }
    var sawCurrentYearUnlock by rememberSaveable(state.selectedBudgetId, currentYear) {
        mutableStateOf(currentYearAvailable)
    }
    androidx.compose.runtime.LaunchedEffect(availableYears, currentYearAvailable) {
        if (currentYearAvailable && !sawCurrentYearUnlock) {
            selectedYear = currentYear
            sawCurrentYearUnlock = true
        }
        if (selectedYear !in availableYears) selectedYear = availableYears.firstOrNull() ?: currentYear
    }
    val counting = rememberAppCounting(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val (load, retry) =
        produceLoadState(counting, selectedYear, today, names) {
            it.yearReviewFigures(selectedYear, today, names)
        }
    val routeScrollState = LocalRouteScrollState.current ?: rememberScrollState()
    var scrolledYear by rememberSaveable(state.selectedBudgetId) { mutableIntStateOf(selectedYear) }
    androidx.compose.runtime.LaunchedEffect(selectedYear) {
        if (scrolledYear != selectedYear) {
            routeScrollState.scrollTo(0)
            scrolledYear = selectedYear
        }
    }
    CompositionLocalProvider(LocalRouteScrollState provides routeScrollState) {
        BoxWithConstraints(modifier) {
            val readableStart = readablePadding(maxWidth, TandemSpacing.screen, TandemLayout.readableContentWidth)
            val journeyRailStart = (readableStart - TandemSpacing.screen).coerceAtLeast(0.dp)
            val journeyRailOffset =
                if (LocalLayoutDirection.current == LayoutDirection.Ltr) journeyRailStart else -journeyRailStart
            PageColumn(verticalSpacing = TandemSpacing.large) {
                YearReviewHeader(
                    availableYears,
                    selectedYear,
                    showingAllYears == 1,
                    currentYear,
                    currentYearAvailable,
                    daysUntilUnlock,
                    { selectedYear = it },
                ) {
                    showingAllYears = if (showingAllYears == 1) 0 else 1
                }
                LoadingContent(
                    load.value,
                    loading = { SkeletonRows(count = 4) },
                    error = { ErrorState(stringResource(Res.string.loading_content_failed), retry) },
                ) { report ->
                    YearReviewFiguresContent(
                        state,
                        navigation,
                        mobileSession,
                        liveAccounts,
                        liveBudgetMonth,
                        report,
                    )
                }
            }
            YearReviewJourneyRail(routeScrollState, Modifier.align(Alignment.CenterStart).offset(x = journeyRailOffset))
        }
    }
}

@Composable
private fun YearReviewHeader(
    availableYears: List<Int>,
    selectedYear: Int,
    showingAllYears: Boolean,
    currentYear: Int,
    currentYearAvailable: Boolean,
    daysUntilUnlock: Int,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    YearReviewHeading()
    if (!currentYearAvailable) {
        InlineMessage(
            pluralStringResource(
                Res.plurals.insights_year_review_unlocking_soon,
                daysUntilUnlock,
                currentYear,
                daysUntilUnlock,
            ),
            InlineMessageKind.INFO,
        )
    }
    YearReviewYearPicker(availableYears, selectedYear, showingAllYears, onSelected, onToggle)
}

@Composable
private fun YearReviewFiguresContent(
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

@Composable
private fun YearReviewHeading() {
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(
            stringResource(Res.string.insights_year_review_title),
            modifier = Modifier.semantics { heading() },
            color = tandemPalette.text,
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            stringResource(Res.string.insights_year_review_year_subtitle),
            color = tandemPalette.muted,
            fontSize = TandemTypography.body,
        )
    }
}

@Composable
private fun YearReviewYearPicker(
    years: List<Int>,
    selectedYear: Int,
    showAll: Boolean,
    onSelected: (Int) -> Unit,
    onToggle: () -> Unit,
) {
    val recent = years.take(RECENT_YEAR_PICKER_COUNT)
    val visibleYears =
        when {
            showAll -> years
            selectedYear in recent -> recent
            else -> (recent.take(RECENT_YEAR_PICKER_COUNT - 1) + selectedYear).distinct().sortedDescending()
        }
    WrappingFilterPills(visibleYears.map { it to it.toString() }, selectedYear, onSelected)
    if (years.size > RECENT_YEAR_PICKER_COUNT) {
        val label =
            if (showAll) {
                stringResource(Res.string.insights_year_review_show_recent_years)
            } else {
                stringResource(Res.string.insights_year_review_show_all_years, years.size)
            }
        TandemActionButton(
            label,
            TandemActionButtonTone.NEUTRAL,
            onClick = onToggle,
        )
    }
}

private const val RECENT_YEAR_PICKER_COUNT = 5
