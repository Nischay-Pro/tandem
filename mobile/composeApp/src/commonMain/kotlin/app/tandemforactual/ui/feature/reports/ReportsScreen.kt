@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ReportInsight
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.ReportPeriodMode
import app.tandemforactual.ui.core.state.ReportRangePreset
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.resolvedLeading
import app.tandemforactual.ui.design.sheets.focusReturnPoint
import app.tandemforactual.ui.design.templates.DashboardCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageDashboardLazyColumn
import app.tandemforactual.ui.design.templates.dashboardItems
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_choose_a_budget
import app.tandemforactual.ui.generated.resources.menu_year_review_hint
import app.tandemforactual.ui.generated.resources.report_load_failed
import app.tandemforactual.ui.generated.resources.reports_add_transaction
import app.tandemforactual.ui.generated.resources.reports_choose_budget
import app.tandemforactual.ui.generated.resources.reports_choose_budget_reports_detail
import app.tandemforactual.ui.generated.resources.reports_choose_period
import app.tandemforactual.ui.generated.resources.reports_choose_period_reports_detail
import app.tandemforactual.ui.generated.resources.reports_custom_detail
import app.tandemforactual.ui.generated.resources.reports_dashboards_detail
import app.tandemforactual.ui.generated.resources.reports_money_flow_detail
import app.tandemforactual.ui.generated.resources.reports_no_period_data
import app.tandemforactual.ui.generated.resources.reports_no_period_data_detail
import app.tandemforactual.ui.generated.resources.reports_open_report
import app.tandemforactual.ui.generated.resources.reports_saved_count
import app.tandemforactual.ui.generated.resources.reports_spending_forecast_detail
import app.tandemforactual.ui.generated.resources.reports_spending_trends_detail
import app.tandemforactual.ui.generated.resources.route_custom_reports
import app.tandemforactual.ui.generated.resources.route_dashboards
import app.tandemforactual.ui.generated.resources.route_money_flow
import app.tandemforactual.ui.generated.resources.route_spending_forecast
import app.tandemforactual.ui.generated.resources.route_spending_trends
import app.tandemforactual.ui.generated.resources.route_year_review
import com.composables.icons.lucide.ChartBar
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.ChartColumnIncreasing
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.ChartPie
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TrendingUp
import com.composables.icons.lucide.Waypoints
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ReportsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    reportsDataCache: ReportsDataCache,
    onOpenReport: (ReportKind) -> Unit,
    onOpenCategoryActivity: (String, String, ReportWindow) -> Unit,
    onAddTransaction: () -> Unit,
    onChooseBudget: () -> Unit,
    onOpenInsight: (AppRoute) -> Unit = {},
) {
    LaunchedEffect(state.selectedBudgetId) {
        if (state.reportsBudgetId != state.selectedBudgetId) {
            state.reportsBudgetId = state.selectedBudgetId
            state.reportsMonthId = state.monthStart.monthOf(platformTodayIsoDate())
        }
    }
    val periodMode = ReportPeriodMode.entries.firstOrNull { it.name == state.reportsPeriodMode } ?: ReportPeriodMode.MONTH
    val rangePreset = ReportRangePreset.entries.firstOrNull { it.name == state.reportsRangePreset } ?: ReportRangePreset.LAST_6_MONTHS
    val today = platformTodayIsoDate()
    val currentPeriod = state.monthStart.monthOf(today)
    val window = createReportWindow(state.reportsMonthId, periodMode, rangePreset, today, mobileSession.budgetMonthIds, currentPeriod)
    if (state.selectedBudgetId.isBlank()) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.accounts_choose_a_budget),
                stringResource(Res.string.reports_choose_budget_reports_detail),
                actionLabel = stringResource(Res.string.reports_choose_budget),
                onAction = onChooseBudget,
            )
        }
        return
    }
    if (window == null) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.reports_choose_period),
                stringResource(Res.string.reports_choose_period_reports_detail),
            )
        }
        return
    }
    val netWorthWindow = rememberNetWorthWindow(state, mobileSession.budgetMonthIds, today) ?: window
    val load = rememberReportData(state, mobileSession, window, netWorthWindow, reportsDataCache)
    val cards =
        listOf(
            DashboardCard("reports-period", fullWidth = true) {
                ReportsPeriodItem(state, mobileSession.budgetMonthIds, periodMode, rangePreset)
            },
            DashboardCard("reports-more") { ReportsMoreCard(state.selectedBudgetId, mobileSession, onOpenInsight) },
        ) +
            ReportKind.entries.map { kind ->
                DashboardCard("report-card-${kind.name}") {
                    ReportCard(
                        kind,
                        load,
                        ReportDrillDownTarget(if (kind == ReportKind.NET_WORTH) netWorthWindow else window, onOpenCategoryActivity),
                        currentPeriod,
                        onSeeAll = { onOpenReport(kind) },
                        onEmptyAction = onAddTransaction,
                    )
                }
            } +
            DashboardCard("report-insight-${ReportInsight.AGE_OF_MONEY.name}") {
                AgeOfMoneyCard(state.selectedBudgetId, mobileSession)
            }
    PageDashboardLazyColumn(verticalSpacing = TandemSpacing.medium) { columns ->
        dashboardItems("reports-dashboard", columns, TandemSpacing.medium, cards)
    }
}

@Composable
private fun ReportCard(
    kind: ReportKind,
    load: ReportDataLoad,
    drillDown: ReportDrillDownTarget,
    currentPeriod: String,
    onSeeAll: () -> Unit,
    onEmptyAction: () -> Unit,
) {
    SurfaceCard {
        Column(
            Modifier.padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            ReportCardHeader(kind, onSeeAll)
            LoadingContent(
                reportKindState(kind, load.state),
                loading = { ReportChartSkeleton(150.dp) },
                empty = {
                    EmptyState(
                        stringResource(Res.string.reports_no_period_data),
                        stringResource(Res.string.reports_no_period_data_detail),
                        actionLabel = stringResource(Res.string.reports_add_transaction),
                        onAction = onEmptyAction,
                    )
                },
                error = { ErrorState(stringResource(Res.string.report_load_failed), load.retry) },
            ) { data ->
                ReportCardContent(kind, data, drillDown, currentPeriod, onSeeAll)
            }
        }
    }
}

@Composable
private fun ReportCardContent(
    kind: ReportKind,
    data: ReportDataBundle,
    drillDown: ReportDrillDownTarget,
    currentPeriod: String,
    onSeeAll: () -> Unit,
) {
    var selectedNetWorthIndex by remember(data.netWorth) { mutableStateOf<Int?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        ReportSummary(kind, data, compact = true, selectedNetWorthIndex = selectedNetWorthIndex)
        ReportLegend(kind, data)
        ReportChart(
            kind,
            data,
            150.dp,
            compact = true,
            drillDown = drillDown,
            currentPeriod = currentPeriod,
            onNetWorthSelectionChange = { selectedNetWorthIndex = it },
        )
        if (kind == ReportKind.SPENDING_BY_CATEGORY) ReportTopCategoryRows(data, drillDown, onSeeAll)
    }
}

/** The period selector at the top of the reports screen, writing its choices back to app state. */
@Composable
internal fun ReportsPeriodItem(
    state: AppState,
    availableMonthIds: List<String>,
    periodMode: ReportPeriodMode,
    rangePreset: ReportRangePreset,
) {
    ReportPeriodSelector(
        monthId = state.reportsMonthId,
        mode = periodMode,
        rangePreset = rangePreset,
        availableMonthIds = availableMonthIds,
        currentPeriod = state.monthStart.monthOf(platformTodayIsoDate()),
        onMonthChange = { state.reportsMonthId = it },
        onPeriodChange = { mode, preset ->
            state.reportsPeriodMode = mode.name
            state.reportsRangePreset = preset.name
        },
    )
}

/** Links to the custom reports, dashboards, spending trends and spending forecast screens. */
@Composable
private fun ReportsMoreCard(
    budgetId: String,
    mobileSession: TandemMobileSession,
    onOpenInsight: (AppRoute) -> Unit,
) {
    val saved = mobileSession.planning.customReports.size
    SurfaceCard {
        ListRow(
            stringResource(Res.string.route_custom_reports),
            if (saved == 0) {
                stringResource(Res.string.reports_custom_detail)
            } else {
                pluralStringResource(Res.plurals.reports_saved_count, saved, saved)
            },
            leading = RowLeading.Icon(Lucide.ChartBar),
            onClick = { onOpenInsight(AppRoute.CUSTOM_REPORTS) },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.route_dashboards),
            stringResource(Res.string.reports_dashboards_detail),
            leading = RowLeading.Icon(Lucide.LayoutDashboard),
            onClick = { onOpenInsight(AppRoute.DASHBOARDS) },
        )
        DividerLine()
        if (!mobileSession.planning.yearReviewOff(budgetId)) YearReviewRow(onOpenInsight)
        ListRow(
            stringResource(Res.string.route_money_flow),
            stringResource(Res.string.reports_money_flow_detail),
            leading = RowLeading.Icon(Lucide.Waypoints),
            onClick = { onOpenInsight(AppRoute.MONEY_FLOW) },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.route_spending_trends),
            stringResource(Res.string.reports_spending_trends_detail),
            leading = RowLeading.Icon(Lucide.TrendingUp),
            onClick = { onOpenInsight(AppRoute.SPENDING_TRENDS) },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.route_spending_forecast),
            stringResource(Res.string.reports_spending_forecast_detail),
            leading = RowLeading.Icon(Lucide.Gauge),
            onClick = { onOpenInsight(AppRoute.SPENDING_FORECAST) },
        )
    }
}

@Composable
private fun YearReviewRow(onOpenInsight: (AppRoute) -> Unit) {
    ListRow(
        stringResource(Res.string.route_year_review),
        stringResource(Res.string.menu_year_review_hint),
        leading = RowLeading.Icon(Lucide.Gift),
        modifier = Modifier.focusReturnPoint(),
        onClick = { onOpenInsight(AppRoute.YEAR_REVIEW) },
    )
    DividerLine()
}

/** The tappable icon, title and chevron at the top of a report card. */
@Composable
private fun ReportCardHeader(
    kind: ReportKind,
    onSeeAll: () -> Unit,
) {
    val title = stringResource(kind.title)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.reports_open_report, title), onClick = onSeeAll)
            .padding(vertical = TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(reportIcon(kind), contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.accent)
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.muted)
    }
}

/** The largest spending categories under the category chart, each opening its activity. */
@Composable
private fun ReportTopCategoryRows(
    data: ReportDataBundle,
    drillDown: ReportDrillDownTarget,
    onSeeAll: () -> Unit,
) {
    val otherCategoryId = OTHER_CATEGORY_CHART_ID
    val slices = remember(data.categories) { categoryChartPoints(data.categories).map(CategorySpendingPoint::categoryId) }
    val palette = tandemPalette
    val logos = LocalRowLogos.current
    categoryCardRows(data.categories).forEach { point ->
        val slice = categoryRowColor(point.categoryId, slices, palette)
        val leading = resolvedLeading(RowLeading.Category(point.categoryId, point.category), logos)
        ListRow(
            maskedName(point.category),
            trailing = data.money(point.spendingMinor),
            leading = (leading as? RowLeading.Icon)?.copy(tint = slice) ?: leading,
            onClick = {
                if (point.categoryId == otherCategoryId) {
                    onSeeAll()
                } else {
                    drillDown.openActivity(point.categoryId, point.category, drillDown.window)
                }
            },
        )
    }
}

private fun reportIcon(kind: ReportKind): ImageVector =
    when (kind) {
        ReportKind.SPENDING_BY_CATEGORY -> Lucide.ChartPie
        ReportKind.SPENDING_OVER_TIME -> Lucide.ChartColumnIncreasing
        ReportKind.INCOME_AND_SPENDING -> Lucide.ChartNoAxesCombined
        ReportKind.BUDGETED_AND_SPENT -> Lucide.ChartColumn
        ReportKind.NET_WORTH -> Lucide.Landmark
    }

internal fun reportNetWorthRange(state: AppState): ReportRangePreset =
    ReportRangePreset.entries.firstOrNull { it.name == state.reportsNetWorthRange } ?: ReportRangePreset.ALL_TIME

@Composable
internal fun rememberNetWorthWindow(
    state: AppState,
    monthIds: List<String>,
    today: String,
): ReportWindow? {
    val range = reportNetWorthRange(state)
    val currentPeriod = state.monthStart.monthOf(today)
    return remember(range, monthIds, today, currentPeriod) { netWorthReportWindow(range, today, monthIds, currentPeriod) }
}
