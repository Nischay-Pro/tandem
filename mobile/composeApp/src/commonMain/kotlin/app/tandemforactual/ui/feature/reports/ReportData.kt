@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppCounting
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberWaitingEdits
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.checkup_unnamed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

private const val MAX_CACHED_REPORTS = 24

internal data class ReportDataBundle(
    val categories: List<CategorySpendingPoint>,
    val monthly: List<MonthlyMoneyPoint>,
    val incomeAndSpending: List<MonthlyMoneyPoint>,
    val budgetedSpent: List<BudgetedSpentPoint>,
    val netWorth: List<NetWorthPoint>,
    val displaySettings: BudgetDisplaySettings?,
    val hideAmounts: Boolean = false,
    val counted: CountedFlows? = null,
    val currentPeriod: String = monthIdOf(platformTodayIsoDate()),
)

/** The reports' data as it loads, with a way to query again after a failure. */
internal class ReportDataLoad(
    val state: LoadState<ReportDataBundle>,
    val retry: () -> Unit,
)

internal class ReportsDataCache {
    private val reports = mutableMapOf<String, ReportDataBundle>()

    fun get(key: String): ReportDataBundle? = reports[key]

    fun put(
        key: String,
        value: ReportDataBundle,
    ) {
        reports[key] = value
        if (reports.size > MAX_CACHED_REPORTS) reports.remove(reports.keys.first())
    }
}

internal data class ReportChartSelection(
    val index: Int,
    val income: Boolean = false,
)

@Composable
internal fun rememberReportData(
    state: AppState,
    mobileSession: TandemMobileSession,
    window: ReportWindow,
    netWorthWindow: ReportWindow,
    reportsDataCache: ReportsDataCache,
): ReportDataLoad {
    var attempt by remember { mutableIntStateOf(0) }
    val budgetId = state.selectedBudgetId
    val reportViewModels = rememberReportViewModels(mobileSession)
    val categoryNames =
        remember(mobileSession.categoryRecords) {
            mobileSession.categoryRecords.mapNotNull { record -> record.recordName()?.let { record.recordId to it } }.toMap()
        }
    val models = reportViewModels?.takeIf { budgetId.isNotBlank() }
    val today = rememberTodayIsoDate()
    val counting = rememberAppCounting(state, mobileSession)
    val unnamed = stringResource(Res.string.checkup_unnamed)
    val planningKey = rememberPlanningCountingKey(mobileSession, budgetId)
    val waiting = rememberWaitingEdits(budgetId, mobileSession)
    val countingKey =
        remember(budgetId, window, netWorthWindow, categoryNames, attempt, counting, planningKey) {
            reportsCacheKey(budgetId, window, netWorthWindow, categoryNames, attempt, counting?.reportCountingKey() ?: planningKey)
        }
    val cacheKey = remember(countingKey, waiting) { "$countingKey|${waiting.hashCode()}" }
    val cachedData = reportsDataCache.get(cacheKey)
    val countedFlow =
        remember(countingKey, counting, window, categoryNames, today, unnamed) {
            counting?.let { countedReportFlow(it, window, today, categoryNames, unnamed).keyedBy(countingKey) } ?: emptyFlow()
        }
    val budgetedFlow =
        remember(cacheKey, models, counting, waiting, window, categoryNames, today) {
            counting
                ?.let { counted ->
                    reportFlow(models) { it.budgetedAndSpent.observe(budgetId, window, categoryNames, counted, waiting, today) }
                }?.keyedBy(cacheKey) ?: emptyFlow()
        }
    val netWorthFlow =
        remember(countingKey, counting, netWorthWindow, today) {
            counting?.let { netWorthReportFlow(it, netWorthWindow.monthIds, today).keyedBy(countingKey) } ?: emptyFlow()
        }
    val cachedCounted = cachedData?.let { Keyed(countingKey, Result.success(CountedReports(it.categories, it.monthly, it.counted))) }
    val counted by countedFlow.collectAsState(cachedCounted)
    val budgetedSpent by budgetedFlow.collectAsState(cachedData?.budgetedSpent?.let { Keyed(cacheKey, Result.success(it)) })
    val netWorth by netWorthFlow.collectAsState(cachedData?.netWorth?.let { Keyed(countingKey, Result.success(it)) })
    val loadState = keyedLoadState(counted, budgetedSpent, netWorth, state)
    val computedUnder = setOf(counted?.key, netWorth?.key).map { if (it == countingKey) cacheKey else it }.toSet() + budgetedSpent?.key
    CacheWhenReady(loadState, computedUnder, reportsDataCache)
    return ReportDataLoad(loadState) { attempt += 1 }
}

private fun keyedLoadState(
    counted: Keyed<CountedReports>?,
    budgetedSpent: Keyed<List<BudgetedSpentPoint>>?,
    netWorth: Keyed<List<NetWorthPoint>>?,
    state: AppState,
): LoadState<ReportDataBundle> =
    reportLoadState(
        ReportResults(
            counted?.result?.map { it.categories },
            counted?.result?.map { it.monthly },
            counted?.result?.map { it.monthly },
            budgetedSpent?.result,
            netWorth?.result,
            counted?.result?.getOrNull()?.flows,
            state.monthStart.monthOf(platformTodayIsoDate()),
        ),
        state.budgetDisplaySettings,
        state.privacyModeEnabled,
    )

/** Caches ready figures only under the one key every report was worked out from, so none sits under a newer key. */
@Composable
private fun CacheWhenReady(
    loadState: LoadState<ReportDataBundle>,
    computedUnder: Set<String?>,
    reportsDataCache: ReportsDataCache,
) {
    SideEffect {
        val loaded = (loadState as? LoadState.Ready)?.value
        val key = computedUnder.singleOrNull()
        if (loaded != null && key != null && reportsDataCache.get(key) != loaded) reportsDataCache.put(key, loaded)
    }
}

internal class ReportResults(
    val categories: Result<List<CategorySpendingPoint>>?,
    val monthly: Result<List<MonthlyMoneyPoint>>?,
    val incomeAndSpending: Result<List<MonthlyMoneyPoint>>?,
    val budgetedSpent: Result<List<BudgetedSpentPoint>>?,
    val netWorth: Result<List<NetWorthPoint>>?,
    val counted: CountedFlows? = null,
    val currentPeriod: String = monthIdOf(platformTodayIsoDate()),
)

/** Loading until every report has its first value, failed if any report's query failed. */
internal fun reportLoadState(
    results: ReportResults,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
): LoadState<ReportDataBundle> {
    val all = listOf(results.categories, results.monthly, results.incomeAndSpending, results.budgetedSpent, results.netWorth)
    val error = all.firstNotNullOfOrNull { it?.exceptionOrNull() }
    if (error != null) return LoadState.Error(error)
    return readyReports(results, displaySettings, hideAmounts)?.let { LoadState.Ready(it) } ?: LoadState.Loading
}

private fun readyReports(
    results: ReportResults,
    displaySettings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
): ReportDataBundle? {
    val categories = results.categories?.getOrNull() ?: return null
    val monthly = results.monthly?.getOrNull() ?: return null
    val incomeAndSpending = results.incomeAndSpending?.getOrNull() ?: return null
    val budgetedSpent = results.budgetedSpent?.getOrNull() ?: return null
    val netWorth = results.netWorth?.getOrNull() ?: return null
    return ReportDataBundle(
        categories,
        monthly,
        incomeAndSpending,
        budgetedSpent,
        netWorth,
        displaySettings,
        hideAmounts,
        results.counted,
        results.currentPeriod,
    )
}

/** What the spending and income reports show, all counted by the counting module, and the window's own totals. */
internal data class CountedReports(
    val categories: List<CategorySpendingPoint>,
    val monthly: List<MonthlyMoneyPoint>,
    val flows: CountedFlows?,
)

internal fun countedReports(
    counting: AppCounting,
    window: ReportWindow,
    today: String,
    categoryNames: Map<String, String>,
    unnamed: String,
): CountedReports {
    val flows = counting.flows(reportCountingWindow(window, counting.monthStart, today))
    return CountedReports(countedCategoryPoints(flows, categoryNames, unnamed), countedMonthlyPoints(counting, window, today), flows)
}

private fun countedReportFlow(
    counting: AppCounting,
    window: ReportWindow,
    today: String,
    categoryNames: Map<String, String>,
    unnamed: String,
): Flow<Result<CountedReports>> =
    flow { emit(Result.success(countedReports(counting, window, today, categoryNames, unnamed))) }
        .catch { error -> emit(Result.failure(error)) }
        .flowOn(Dispatchers.Default)

private fun netWorthReportFlow(
    counting: AppCounting,
    monthIds: List<String>,
    today: String,
): Flow<Result<List<NetWorthPoint>>> =
    flow { emit(Result.success(counting.netWorthPoints(monthIds, today))) }
        .catch { error -> emit(Result.failure(error)) }
        .flowOn(Dispatchers.Default)

/** A report's query as results, failing instead of throwing, or nothing while no budget is open. */
private fun <T> reportFlow(
    models: ReportsViewModels?,
    observe: (ReportsViewModels) -> Flow<List<T>>,
): Flow<Result<List<T>>> =
    models?.let { observe(it).map { value -> Result.success(value) }.catch { error -> emit(Result.failure(error)) } } ?: emptyFlow()

/** The report view models over the open budget's local database, rebuilt when the budget changes. */
@Composable
private fun rememberReportViewModels(mobileSession: TandemMobileSession): ReportsViewModels? {
    val repository = mobileSession.repository
    return remember(repository) { repository?.let(::ReportsViewModels) }
}
