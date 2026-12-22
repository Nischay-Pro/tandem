package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.planning.DebtPayoffScreen
import app.tandemforactual.ui.feature.planning.ExtraMoneyScreen
import app.tandemforactual.ui.feature.planning.GoalTimelineScreen
import app.tandemforactual.ui.feature.planning.PaycheckPlannerScreen
import app.tandemforactual.ui.feature.planning.WhatIfScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_debt_payoff
import app.tandemforactual.ui.generated.resources.menu_debt_payoff_hint
import app.tandemforactual.ui.generated.resources.menu_extra_money
import app.tandemforactual.ui.generated.resources.menu_extra_money_hint
import app.tandemforactual.ui.generated.resources.menu_goal_timeline
import app.tandemforactual.ui.generated.resources.menu_goal_timeline_hint
import app.tandemforactual.ui.generated.resources.menu_paycheck_planner
import app.tandemforactual.ui.generated.resources.menu_paycheck_planner_hint
import app.tandemforactual.ui.generated.resources.menu_what_if
import app.tandemforactual.ui.generated.resources.menu_what_if_hint
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.FlaskConical
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.TrendingDown

/** Screens for the planning routes. */
internal val planningScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.WHAT_IF to
            @Composable { ctx ->
                with(ctx) {
                    WhatIfScreen(state, mobileSession, liveAccounts, liveBudgetMonth, currentBudgetMonth, navigation.open)
                }
            },
        AppRoute.EXTRA_MONEY to
            @Composable { ctx ->
                with(ctx) {
                    ExtraMoneyScreen(state, mobileSession, navigation, liveAccounts, liveBudgetMonth, currentBudgetMonth)
                }
            },
        AppRoute.DEBT_PAYOFF to
            @Composable { ctx ->
                with(ctx) {
                    DebtPayoffScreen(state, mobileSession, liveAccounts, liveBudgetMonth)
                }
            },
        AppRoute.PAYCHECK_PLANNER to
            @Composable { ctx ->
                with(ctx) {
                    PaycheckPlannerScreen(state, mobileSession, liveSchedules, liveBudgetMonth)
                }
            },
        AppRoute.GOAL_TIMELINE to
            @Composable { ctx ->
                with(ctx) {
                    GoalTimelineScreen(state, mobileSession, liveAccounts, currentBudgetMonth)
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val planningMenu: List<MenuEntry> =
    listOf(
        MenuEntry(160) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.FlaskConical,
                    uiText(Res.string.menu_what_if),
                    uiText(Res.string.menu_what_if_hint),
                ) { open(AppRoute.WHAT_IF) }
            }
        },
        MenuEntry(165) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.Scale,
                    uiText(Res.string.menu_extra_money),
                    uiText(Res.string.menu_extra_money_hint),
                ) { open(AppRoute.EXTRA_MONEY) }
            }
        },
        MenuEntry(168) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.HandCoins, uiText(Res.string.menu_paycheck_planner), uiText(Res.string.menu_paycheck_planner_hint)) {
                    open(AppRoute.PAYCHECK_PLANNER)
                }
            }
        },
        MenuEntry(210) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.Flag,
                    uiText(Res.string.menu_goal_timeline),
                    uiText(Res.string.menu_goal_timeline_hint),
                ) { open(AppRoute.GOAL_TIMELINE) }
            }
        },
        MenuEntry(220) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.TrendingDown, uiText(Res.string.menu_debt_payoff), uiText(Res.string.menu_debt_payoff_hint)) {
                    open(AppRoute.DEBT_PAYOFF)
                }
            }
        },
    )
