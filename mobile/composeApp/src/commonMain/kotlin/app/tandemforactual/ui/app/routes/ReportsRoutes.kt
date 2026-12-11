package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.feature.reports.CustomReportScreen
import app.tandemforactual.ui.feature.reports.CustomReportsScreen
import app.tandemforactual.ui.feature.reports.DashboardsScreen
import app.tandemforactual.ui.feature.reports.MoneyFlowScreen
import app.tandemforactual.ui.feature.reports.ReportDetailScreen
import app.tandemforactual.ui.feature.reports.ReportsScreen
import app.tandemforactual.ui.feature.reports.openReportCategoryActivity
import app.tandemforactual.ui.feature.reports.openReportFlowActivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_custom_reports
import app.tandemforactual.ui.generated.resources.menu_custom_reports_hint
import app.tandemforactual.ui.generated.resources.menu_reports
import com.composables.icons.lucide.ChartBar
import com.composables.icons.lucide.ChartColumn
import com.composables.icons.lucide.Lucide

/** Screens for the reports routes. */
internal val reportsScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.REPORTS to
            @Composable { ctx ->
                with(ctx) {
                    ReportsScreen(
                        state,
                        mobileSession,
                        liveAccounts,
                        reportsDataCache,
                        onOpenReport = { kind ->
                            state.selectedReportKindName = kind.name
                            navigation.open(AppRoute.REPORT_DETAIL)
                        },
                        onOpenCategoryActivity = { categoryId, categoryName, window ->
                            openReportCategoryActivity(state, navigation, categoryId, categoryName, window)
                        },
                        onAddTransaction = { navigation.newTransaction(null) },
                        onChooseBudget = { navigation.open(AppRoute.SWITCH_BUDGET) },
                        onOpenInsight = { navigation.open(it) },
                    )
                }
            },
        AppRoute.REPORT_DETAIL to
            @Composable { ctx ->
                with(ctx) {
                    val kind =
                        ReportKind.entries.firstOrNull { it.name == state.selectedReportKindName }
                            ?: ReportKind.SPENDING_BY_CATEGORY
                    ReportDetailScreen(
                        kind,
                        state,
                        mobileSession,
                        liveAccounts,
                        reportsDataCache,
                        onOpenCategoryActivity = { categoryId, categoryName, window ->
                            openReportCategoryActivity(state, navigation, categoryId, categoryName, window)
                        },
                        onEmptyAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
                    )
                }
            },
        AppRoute.CUSTOM_REPORTS to
            @Composable { ctx ->
                with(ctx) {
                    CustomReportsScreen(state, mobileSession, navigation)
                }
            },
        AppRoute.DASHBOARDS to
            @Composable { ctx ->
                with(ctx) {
                    DashboardsScreen(
                        state,
                        mobileSession,
                        onOpenReport = { kind ->
                            state.selectedReportKindName = kind.name
                            navigation.open(AppRoute.REPORT_DETAIL)
                        },
                        onOpenActivity = { filters, window -> openReportFlowActivity(state, navigation, filters, window) },
                    )
                }
            },
        AppRoute.MONEY_FLOW to
            @Composable { ctx ->
                with(ctx) {
                    MoneyFlowScreen(
                        state,
                        mobileSession,
                        onOpenActivity = { filters, window -> openReportFlowActivity(state, navigation, filters, window) },
                        onChooseBudget = { navigation.open(AppRoute.SWITCH_BUDGET) },
                    )
                }
            },
        AppRoute.CUSTOM_REPORT to
            @Composable { ctx ->
                with(ctx) {
                    CustomReportScreen(state, mobileSession, navigation)
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val reportsMenu: List<MenuEntry> =
    listOf(
        MenuEntry(
            110,
        ) { ctx ->
            with(ctx) {
                if (!advanced) AppMenuItem(Lucide.ChartColumn, uiText(Res.string.menu_reports)) { open(AppRoute.REPORTS) } else null
            }
        },
        MenuEntry(120) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.ChartBar, uiText(Res.string.menu_custom_reports), uiText(Res.string.menu_custom_reports_hint)) {
                    open(AppRoute.CUSTOM_REPORTS)
                }
            }
        },
    )
