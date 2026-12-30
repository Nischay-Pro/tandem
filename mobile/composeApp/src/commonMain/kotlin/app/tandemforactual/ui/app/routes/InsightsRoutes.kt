package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.budget.openCategoryActivity
import app.tandemforactual.ui.feature.insights.BillCalendarScreen
import app.tandemforactual.ui.feature.insights.CashFlowScreen
import app.tandemforactual.ui.feature.insights.MonthlyReviewScreen
import app.tandemforactual.ui.feature.insights.SpendingForecastScreen
import app.tandemforactual.ui.feature.insights.SpendingTrendsScreen
import app.tandemforactual.ui.feature.insights.SubscriptionsScreen
import app.tandemforactual.ui.feature.insights.YearReviewScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_bill_calendar
import app.tandemforactual.ui.generated.resources.menu_bill_calendar_hint
import app.tandemforactual.ui.generated.resources.menu_cash_flow
import app.tandemforactual.ui.generated.resources.menu_cash_flow_hint
import app.tandemforactual.ui.generated.resources.menu_monthly_review
import app.tandemforactual.ui.generated.resources.menu_monthly_review_hint
import app.tandemforactual.ui.generated.resources.menu_spending_forecast
import app.tandemforactual.ui.generated.resources.menu_spending_forecast_hint
import app.tandemforactual.ui.generated.resources.menu_spending_trends
import app.tandemforactual.ui.generated.resources.menu_spending_trends_hint
import app.tandemforactual.ui.generated.resources.menu_subscriptions
import app.tandemforactual.ui.generated.resources.menu_subscriptions_hint
import app.tandemforactual.ui.generated.resources.menu_year_review
import app.tandemforactual.ui.generated.resources.menu_year_review_hint
import com.composables.icons.lucide.CalendarCheck
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.ChartSpline
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.TrendingUp

/** Screens for the insights routes. */
internal val insightsScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.CASH_FLOW to
            @Composable { ctx ->
                with(ctx) {
                    CashFlowScreen(state, mobileSession, navigation, liveAccounts, liveSchedules)
                }
            },
        AppRoute.MONTHLY_REVIEW to
            @Composable { ctx ->
                with(ctx) {
                    MonthlyReviewScreen(state, mobileSession, liveBudgetMonth) { categoryId, categoryName ->
                        openCategoryActivity(state, navigation, categoryId, categoryName)
                    }
                }
            },
        AppRoute.SPENDING_TRENDS to
            @Composable { ctx ->
                with(ctx) {
                    SpendingTrendsScreen(state, mobileSession) { categoryId, categoryName ->
                        openCategoryActivity(state, navigation, categoryId, categoryName)
                    }
                }
            },
        AppRoute.BILL_CALENDAR to
            @Composable { ctx ->
                with(ctx) {
                    BillCalendarScreen(state, liveAccounts, liveSchedules, mobileSession.budgetCurrencyConverter(state))
                }
            },
        AppRoute.SUBSCRIPTIONS to @Composable { ctx -> with(ctx) { SubscriptionsScreen(state, mobileSession, liveSchedules) } },
        AppRoute.SPENDING_FORECAST to
            @Composable { ctx ->
                with(ctx) {
                    SpendingForecastScreen(state, mobileSession, liveBudgetMonth)
                }
            },
        AppRoute.YEAR_REVIEW to
            @Composable { ctx -> with(ctx) { YearReviewScreen(state, navigation, mobileSession, liveAccounts, liveBudgetMonth) } },
    )

/** This feature's entries in the full-screen menu. */
internal val insightsMenu: List<MenuEntry> =
    listOf(
        MenuEntry(125) { ctx ->
            with(ctx) {
                if (yearReview) {
                    AppMenuItem(Lucide.Gift, uiText(Res.string.menu_year_review), uiText(Res.string.menu_year_review_hint)) {
                        open(AppRoute.YEAR_REVIEW)
                    }
                } else {
                    null
                }
            }
        },
        MenuEntry(130) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.CalendarCheck, uiText(Res.string.menu_monthly_review), uiText(Res.string.menu_monthly_review_hint)) {
                    open(AppRoute.MONTHLY_REVIEW)
                }
            }
        },
        MenuEntry(140) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.TrendingUp, uiText(Res.string.menu_spending_trends), uiText(Res.string.menu_spending_trends_hint)) {
                    open(AppRoute.SPENDING_TRENDS)
                }
            }
        },
        MenuEntry(150) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Gauge, uiText(Res.string.menu_spending_forecast), uiText(Res.string.menu_spending_forecast_hint)) {
                    open(AppRoute.SPENDING_FORECAST)
                }
            }
        },
        MenuEntry(172) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.CalendarDays, uiText(Res.string.menu_bill_calendar), uiText(Res.string.menu_bill_calendar_hint)) {
                    open(AppRoute.BILL_CALENDAR)
                }
            }
        },
        MenuEntry(155) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Repeat, uiText(Res.string.menu_subscriptions), uiText(Res.string.menu_subscriptions_hint)) {
                    open(AppRoute.SUBSCRIPTIONS)
                }
            }
        },
        MenuEntry(
            170,
        ) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.ChartSpline,
                    uiText(Res.string.menu_cash_flow),
                    uiText(Res.string.menu_cash_flow_hint),
                ) { open(AppRoute.CASH_FLOW) }
            }
        },
    )
