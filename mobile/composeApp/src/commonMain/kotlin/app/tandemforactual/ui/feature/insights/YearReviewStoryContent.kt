@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.format.platformDeviceRegion
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_balances_title
import app.tandemforactual.ui.generated.resources.insights_year_review_by_category
import app.tandemforactual.ui.generated.resources.insights_year_review_by_payee
import app.tandemforactual.ui.generated.resources.insights_year_review_money_title
import app.tandemforactual.ui.generated.resources.insights_year_review_next_year
import app.tandemforactual.ui.generated.resources.insights_year_review_ride_title
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_title
import app.tandemforactual.ui.generated.resources.route_year_review
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** The pages of the story, in their order. */
internal enum class YearReviewPageKind { COVER, MONEY, RIDE, CATEGORIES, PAYEES, MOMENTS, FACTS, BALANCES, FINISH }

/** Which parts of a year have something to show. */
internal data class YearReviewContent(
    val activity: Boolean = false,
    val money: Boolean = false,
    val ride: Boolean = false,
    val categories: Boolean = false,
    val payees: Boolean = false,
    val moments: Boolean = false,
    val facts: Boolean = false,
    val balances: Boolean = false,
)

/** One month alone is nothing to compare, so the month by month page needs two with spending. */
internal fun yearReviewMonthsToCompare(spending: List<Long>): Boolean = spending.count { it > 0L } > 1

/** The pages a year gets. A year without activity keeps only its cover, its balances and the way on. */
internal fun yearReviewPageKinds(content: YearReviewContent): List<YearReviewPageKind> {
    val active =
        listOf(
            YearReviewPageKind.MONEY to content.money,
            YearReviewPageKind.RIDE to content.ride,
            YearReviewPageKind.CATEGORIES to content.categories,
            YearReviewPageKind.PAYEES to content.payees,
            YearReviewPageKind.MOMENTS to content.moments,
            YearReviewPageKind.FACTS to content.facts,
        ).filter { content.activity && it.second }.map { it.first }
    val always = setOf(YearReviewPageKind.COVER, YearReviewPageKind.FINISH)
    val balances = setOfNotNull(YearReviewPageKind.BALANCES.takeIf { content.balances })
    return (always + balances + active).sorted()
}

/**
 * Spring, summer, autumn and winter, spread over however many pages there are: always spring on the first and a starry
 * night on the last. In [southern] regions winter has no snow and the last night is a summer one.
 */
internal fun yearReviewSeason(
    index: Int,
    count: Int,
    southern: Boolean = false,
): TandemSeason {
    if (count <= 1) return TandemSeason.SPRING_MORNING
    val place = (index * RIDE_SEASONS.lastIndex / (count - 1f)).roundToInt()
    val last = index == count - 1
    val season = if (last) TandemSeason.WINTER_NIGHT else RIDE_SEASONS[place]
    return when {
        !southern -> season
        last -> TandemSeason.SUMMER_NIGHT
        season == TandemSeason.WINTER_DAWN -> TandemSeason.MILD_WINTER
        else -> season
    }
}

internal fun yearReviewTone(
    kind: YearReviewPageKind,
    overspent: Boolean,
): YearReviewTone =
    when (kind) {
        YearReviewPageKind.COVER, YearReviewPageKind.FACTS, YearReviewPageKind.FINISH -> YearReviewTone.BOLD
        YearReviewPageKind.MONEY -> if (overspent) YearReviewTone.WARM else YearReviewTone.POSITIVE
        YearReviewPageKind.RIDE, YearReviewPageKind.MOMENTS -> YearReviewTone.ACCENT
        YearReviewPageKind.PAYEES -> YearReviewTone.WARM
        YearReviewPageKind.CATEGORIES, YearReviewPageKind.BALANCES -> YearReviewTone.CALM
    }

@Composable
private fun yearReviewStagePages(
    kinds: List<YearReviewPageKind>,
    year: Int,
    report: YearReviewFigures?,
): List<YearReviewStagePage> {
    val overspent = report != null && report.netAfterSpendingMinor < 0L
    val southern = remember { yearReviewIsSouthern(platformDeviceRegion()) }
    val moments = report?.let { stringResource(yearReviewMomentsTitle(it, yearReviewHiddenHere(it))) }
    return kinds.mapIndexed { index, kind ->
        val title =
            when (kind) {
                YearReviewPageKind.COVER -> stringResource(Res.string.route_year_review)
                YearReviewPageKind.MONEY -> stringResource(Res.string.insights_year_review_money_title)
                YearReviewPageKind.RIDE -> stringResource(Res.string.insights_year_review_ride_title)
                YearReviewPageKind.CATEGORIES -> stringResource(Res.string.insights_year_review_by_category)
                YearReviewPageKind.PAYEES -> stringResource(Res.string.insights_year_review_by_payee)
                YearReviewPageKind.MOMENTS -> checkNotNull(moments)
                YearReviewPageKind.FACTS -> stringResource(Res.string.insights_year_review_trivia_title)
                YearReviewPageKind.BALANCES -> stringResource(Res.string.insights_year_review_balances_title)
                YearReviewPageKind.FINISH -> stringResource(Res.string.insights_year_review_next_year, year + 1)
            }
        YearReviewStagePage(kind, yearReviewTone(kind, overspent), yearReviewSeason(index, kinds.size, southern), title)
    }
}

/** Where the reader is, and how to leave or change year. */
internal class YearReviewStoryActions(
    val initialPage: Int,
    val onPage: (Int) -> Unit,
    val onClose: () -> Unit,
    val onShare: () -> Unit,
    val archive: @Composable () -> Unit,
)

/**
 * The story of [year]. While [report] is still being read it is the cover alone, laid out as the cover
 * will stay, so nothing jumps when the rest arrives.
 */
@Composable
internal fun YearReviewStory(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    year: Int,
    report: YearReviewFigures?,
    actions: YearReviewStoryActions,
) {
    val snapshot = rememberYearReviewTandemSnapshot(state, mobileSession, liveAccounts, liveBudgetMonth)
    val ready = report
    val performance = report?.budget?.takeIf { it.hasUsefulBudget }
    val plans = snapshot.hasContent || snapshot.retirementPlans > 0
    val kinds =
        if (ready == null) {
            listOf(YearReviewPageKind.COVER)
        } else {
            yearReviewPageKinds(yearReviewContent(state, ready, plans))
        }
    val pages = yearReviewStagePages(kinds, year, ready)
    YearReviewOfferHidden(ready) {
        key(ready != null) {
            YearReviewStage(
                state = state,
                pages = pages,
                hills = yearReviewHills(ready?.months?.map { it.spendingMinor } ?: List(MONTHS_PER_YEAR) { 0L }),
                yearLabel = year.toString(),
                initialPage = if (ready == null) 0 else actions.initialPage,
                onPage = { if (ready != null) actions.onPage(it) },
                onClose = actions.onClose,
            ) { kind ->
                if (ready == null) {
                    YearReviewCoverPage(year, null, actions.archive)
                } else {
                    YearReviewStoryPage(kind, state, ready, YearReviewStoryParts(snapshot, performance, navigation, actions))
                }
            }
        }
    }
}

/** What some pages need besides the year's figures. */
private class YearReviewStoryParts(
    val snapshot: YearReviewTandemSnapshot,
    val performance: YearReviewBudgetPerformance?,
    val navigation: AppNavigation,
    val actions: YearReviewStoryActions,
)

@Composable
private fun YearReviewStoryPage(
    kind: YearReviewPageKind,
    state: AppState,
    report: YearReviewFigures,
    parts: YearReviewStoryParts,
) {
    when (kind) {
        YearReviewPageKind.COVER -> YearReviewCoverPage(report.year, report, parts.actions.archive)
        YearReviewPageKind.MONEY -> YearReviewMoneyPage(state, report, parts.performance)
        YearReviewPageKind.RIDE -> YearReviewRidePage(state, report)
        YearReviewPageKind.CATEGORIES -> YearReviewCategoriesPage(state, report)
        YearReviewPageKind.PAYEES -> YearReviewPayeesPage(state, report)
        YearReviewPageKind.MOMENTS -> YearReviewMomentsPage(state, report)
        YearReviewPageKind.FACTS -> YearReviewFactsPage(state, report)
        YearReviewPageKind.BALANCES -> YearReviewBalancesPage(state, report, parts.snapshot, parts.navigation)
        YearReviewPageKind.FINISH -> YearReviewFinishPage(state, report, parts.actions)
    }
}

@Composable
private fun yearReviewContent(
    state: AppState,
    report: YearReviewFigures,
    plans: Boolean,
): YearReviewContent =
    YearReviewContent(
        activity = report.hasCountedActivity,
        money = report.incomeMinor != 0L || report.spendingMinor != 0L,
        ride = yearReviewMonthsToCompare(report.months.map { it.spendingMinor }),
        categories = report.categories.isNotEmpty(),
        payees = yearReviewNamedPayees(report).isNotEmpty(),
        moments = yearReviewHasMoments(report),
        facts = yearReviewHasFacts(state, report),
        balances =
            plans || report.netWorthChangeMinor != null || (report.cardChange?.balanceChangeMinor ?: 0L) != 0L ||
                report.accountClassChanges.any { it.accountClass != AccountClass.EVERYDAY },
    )

private val RIDE_SEASONS =
    List(2) { TandemSeason.SPRING_MORNING } +
        List(3) { TandemSeason.SUMMER_NOON } +
        List(2) { TandemSeason.AUTUMN_DUSK } +
        List(2) { TandemSeason.WINTER_DAWN }
