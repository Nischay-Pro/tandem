@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.core.ui.CountingNotes
import app.tandemforactual.ui.core.ui.MissingRatesMessage
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.templates.PageDashboardLazyColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_a_budget
import app.tandemforactual.ui.generated.resources.report_load_failed
import app.tandemforactual.ui.generated.resources.reports_add_transaction
import app.tandemforactual.ui.generated.resources.reports_choose_budget
import app.tandemforactual.ui.generated.resources.reports_choose_budget_detail
import app.tandemforactual.ui.generated.resources.reports_choose_period
import app.tandemforactual.ui.generated.resources.reports_choose_period_detail
import app.tandemforactual.ui.generated.resources.reports_no_data
import app.tandemforactual.ui.generated.resources.reports_no_data_detail
import org.jetbrains.compose.resources.stringResource

private const val CHART_WEIGHT = 3f
private const val TABLE_WEIGHT = 2f

@Composable
internal fun ReportDetailScreen(
    kind: ReportKind,
    state: AppState,
    mobileSession: TandemMobileSession,
    reportsDataCache: ReportsDataCache,
    onOpenCategoryActivity: (String, String, ReportWindow) -> Unit,
    onEmptyAction: () -> Unit,
) {
    val periodMode =
        ReportPeriodMode.entries.firstOrNull { it.name == state.reportsPeriodMode }
            ?: ReportPeriodMode.MONTH
    val rangePreset = ReportRangePreset.entries.firstOrNull { it.name == state.reportsRangePreset } ?: ReportRangePreset.LAST_6_MONTHS
    val today = platformTodayIsoDate()
    val thisPeriod = state.monthStart.monthOf(today)
    val window = createReportWindow(state.reportsMonthId, periodMode, rangePreset, today, mobileSession.budgetMonthIds, thisPeriod)
    if (state.selectedBudgetId.isBlank()) {
        NoBudgetChosen(onEmptyAction)
        return
    }
    if (window == null) {
        Column(Modifier.fillMaxSize().padding(TandemSpacing.screen), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            EmptyStateCard(stringResource(Res.string.reports_choose_period), stringResource(Res.string.reports_choose_period_detail))
        }
        return
    }
    val netWorthWindow = rememberNetWorthWindow(state, mobileSession.budgetMonthIds, today) ?: window
    val selectedWindow = if (kind == ReportKind.NET_WORTH) netWorthWindow else window
    val load = rememberReportData(state, mobileSession, window, netWorthWindow, reportsDataCache)
    val drillDown = ReportDrillDownTarget(selectedWindow, onOpenCategoryActivity)
    PageDashboardLazyColumn(verticalSpacing = TandemSpacing.medium) { columns ->
        item(key = "report-detail-period") {
            if (kind == ReportKind.NET_WORTH) {
                NetWorthRangePills(reportNetWorthRange(state), { state.reportsNetWorthRange = it.name })
            } else {
                ReportsPeriodItem(state, mobileSession.budgetMonthIds, periodMode, rangePreset)
            }
        }
        item(key = "report-detail-body") {
            LoadingContent(
                reportKindState(kind, load.state),
                loading = { SurfaceCard { Box(Modifier.padding(TandemSpacing.large)) { ReportChartSkeleton(220.dp) } } },
                empty = { ReportDetailEmpty(onEmptyAction) },
                error = {
                    SurfaceCard {
                        ErrorState(stringResource(Res.string.report_load_failed), load.retry, Modifier.padding(TandemSpacing.large))
                    }
                },
            ) { data ->
                val chart = @Composable { ReportDetailChart(kind, data, drillDown, thisPeriod) { ReportCountingNotes(state, kind, data) } }
                val table = @Composable { ReportDataTable(kind, data, drillDown) }
                if (columns > 1) {
                    ReportDetailColumns(chart, table)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                        chart()
                        table()
                    }
                }
            }
        }
    }
}

@Composable
private fun NoBudgetChosen(onChoose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(TandemSpacing.screen)) {
        EmptyStateCard(
            stringResource(Res.string.accounts_choose_a_budget),
            stringResource(Res.string.reports_choose_budget_detail),
            actionLabel = stringResource(Res.string.reports_choose_budget),
            onAction = onChoose,
        )
    }
}

/** The chart beside its table on wide windows, the chart getting the larger share. */
@Composable
private fun ReportDetailColumns(
    chart: @Composable () -> Unit,
    table: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(CHART_WEIGHT).semantics { isTraversalGroup = true }) { chart() }
        Box(Modifier.weight(TABLE_WEIGHT).semantics { isTraversalGroup = true }) { table() }
    }
}

@Composable
private fun ReportDetailEmpty(onEmptyAction: () -> Unit) {
    SurfaceCard {
        EmptyState(
            stringResource(Res.string.reports_no_data),
            stringResource(Res.string.reports_no_data_detail),
            Modifier.padding(TandemSpacing.large),
            stringResource(Res.string.reports_add_transaction),
            onEmptyAction,
        )
    }
}

@Composable
private fun ReportDetailChart(
    kind: ReportKind,
    data: ReportDataBundle,
    drillDown: ReportDrillDownTarget,
    currentPeriod: String,
    notes: @Composable () -> Unit,
) {
    var selectedNetWorthIndex by remember(data.netWorth) { mutableStateOf<Int?>(null) }
    SurfaceCard {
        Column(
            Modifier.padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            ReportSummary(kind, data, compact = false, selectedNetWorthIndex = selectedNetWorthIndex)
            ReportLegend(kind, data)
            ReportChart(
                kind,
                data,
                220.dp,
                compact = false,
                drillDown = drillDown,
                currentPeriod = currentPeriod,
                onNetWorthSelectionChange = { selectedNetWorthIndex = it },
            )
            notes()
        }
    }
}

/** What a report leaves out of its totals: uncategorized payments and amounts without a rate, or for net worth the latter. */
@Composable
internal fun ReportCountingNotes(
    state: AppState,
    kind: ReportKind,
    data: ReportDataBundle,
) {
    if (kind == ReportKind.NET_WORTH) {
        MissingRatesMessage(
            data.netWorth
                .flatMap { it.missingRates }
                .distinct()
                .sorted(),
        )
        return
    }
    val counted = data.counted ?: return
    CountingNotes(state, counted.uncategorizedOutflow, counted.unconverted)
}
