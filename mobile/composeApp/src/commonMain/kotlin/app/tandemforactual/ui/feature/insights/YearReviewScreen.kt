@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.hingeSplit
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.produceLoadState
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.readablePadding
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_detail
import app.tandemforactual.ui.generated.resources.insights_year_review_waiting_title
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
        val panePadding =
            split?.let {
                val width = (it.first + it.second).dp
                if (LocalLayoutDirection.current == LayoutDirection.Ltr) Modifier.padding(start = width) else Modifier.padding(end = width)
            } ?: Modifier
        val paneModifier = Modifier.fillMaxSize().then(panePadding)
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
    LaunchedEffect(availableYears, currentYearAvailable) {
        if (currentYearAvailable && !sawCurrentYearUnlock) {
            selectedYear = currentYear
            sawCurrentYearUnlock = true
        }
        if (selectedYear !in availableYears) selectedYear = availableYears.firstOrNull() ?: currentYear
    }
    val counting = rememberAppCounting(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val (load, retry) = produceLoadState(counting, selectedYear, today, names) { it.yearReviewFigures(selectedYear, today, names) }
    val routeScrollState = LocalRouteScrollState.current ?: rememberScrollState()
    rememberYearReviewScroll(selectedYear, state.selectedBudgetId, routeScrollState)
    YearReviewLoadedLayout(routeScrollState, modifier) {
        PageColumn(verticalSpacing = TandemSpacing.large) {
            YearReviewHeader(
                availableYears,
                selectedYear,
                showingAllYears == 1,
                currentYear,
                currentYearAvailable,
                daysUntilUnlock,
                { selectedYear = it },
                { showingAllYears = if (showingAllYears == 1) 0 else 1 },
            )
            LoadingContent(
                load.value,
                loading = { SkeletonRows(count = 4) },
                error = { ErrorState(stringResource(Res.string.loading_content_failed), retry) },
            ) { report ->
                YearReviewFiguresContent(state, navigation, mobileSession, liveAccounts, liveBudgetMonth, report)
            }
        }
    }
}

@Composable
private fun rememberYearReviewScroll(
    selectedYear: Int,
    budgetId: String,
    routeScrollState: ScrollState,
) {
    var scrolledYear by rememberSaveable(budgetId) { mutableIntStateOf(selectedYear) }
    LaunchedEffect(selectedYear) {
        if (scrolledYear != selectedYear) {
            routeScrollState.scrollTo(0)
            scrolledYear = selectedYear
        }
    }
}

@Composable
private fun YearReviewLoadedLayout(
    routeScrollState: ScrollState,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalRouteScrollState provides routeScrollState) {
        BoxWithConstraints(modifier) {
            val readableStart = readablePadding(maxWidth, TandemSpacing.screen, TandemLayout.readableContentWidth)
            val journeyRailStart = (readableStart - TandemSpacing.screen).coerceAtLeast(0.dp)
            val journeyRailOffset = if (LocalLayoutDirection.current == LayoutDirection.Ltr) journeyRailStart else -journeyRailStart
            content()
            YearReviewJourneyRail(routeScrollState, Modifier.align(Alignment.CenterStart).offset(x = journeyRailOffset))
        }
    }
}
