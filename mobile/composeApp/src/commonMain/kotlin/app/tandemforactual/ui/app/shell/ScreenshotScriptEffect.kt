@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.ui.app.ScreenshotScript
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.theme.TandemMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Signs in, opens the scripted budget and walks to the screen a store screenshot run asks for. */
@Composable
internal fun ScreenshotScriptEffect(
    ctx: ShellContext,
    screenshotScript: ScreenshotScript,
) {
    val state = ctx.state
    val mobileSession = ctx.mobileSession
    LaunchedEffect(screenshotScript, state.settingsStorageReady) {
        if (!state.settingsStorageReady) return@LaunchedEffect
        state.hasCompletedSyncOnboarding = true
        state.hasDismissedBudgetHint = true
        if (!mobileSession.isAuthenticated) {
            state.serverUrl = screenshotScript.serverUrl
            if (!mobileSession.signInWithPassword(screenshotScript.serverUrl, screenshotScript.password, ctx.env.deviceName)) {
                return@LaunchedEffect
            }
        } else if (mobileSession.budgets.isEmpty()) {
            mobileSession.loadBudgets()
        }
        val budget = mobileSession.budgets.firstOrNull { it.name == screenshotScript.budgetName } ?: return@LaunchedEffect
        state.selectedBudget = budget.name
        state.selectedBudgetId = budget.budgetId
        state.selectedBudgetEncrypted = budget.isEncrypted
        mobileSession.synchronize(budget.budgetId, null)
        delay(TandemMotion.ROUTE_MILLIS * 2L)
        snapshotFlow { ctx.shell.routeTransitionInputBlocked }.first { !it }
        if (ctx.backStack.lastOrNull()?.route != AppRoute.BUDGET) ctx.navigation.reset(AppRoute.BUDGET)
        delay(SCREENSHOT_SETTLE_MILLIS)
        showScriptedScreen(ctx, screenshotScript)
    }
}

private suspend fun showScriptedScreen(
    ctx: ShellContext,
    screenshotScript: ScreenshotScript,
) {
    val state = ctx.state
    val navigation = ctx.navigation
    val select = screenshotScript.select
    when (screenshotScript.screen) {
        "budget" -> {
            state.budgetScrollToSummaryRequested = true
        }

        "activity" -> {
            navigation.selectTab(AppRoute.ACTIVITY)
            delay(SCREENSHOT_SETTLE_MILLIS)
            ctx.shell.liveActivityTransactions.firstOrNull { it.payee == select }?.let {
                openTransaction(state, navigation, it, isLive = true, navigate = false)
            }
        }

        "accounts" -> {
            ctx.shell.liveAccounts
                .firstOrNull { it.name == select }
                ?.let { state.selectedAccountId = it.id }
            navigation.selectTab(AppRoute.ACCOUNTS)
        }

        "reports" -> {
            navigation.selectTab(AppRoute.REPORTS)
        }

        "category" -> {
            ctx.mobileSession.categoryRecords.firstOrNull { it.recordName() == select }?.let {
                state.selectedCategoryId = it.recordId
                navigation.open(AppRoute.CATEGORY_DETAIL)
            }
        }

        "add" -> {
            navigation.newTransaction(null)
        }

        "home" -> {
            navigation.selectTab(AppRoute.HOME)
        }

        "home-layout" -> {
            navigation.open(AppRoute.HOME_LAYOUT)
        }

        "rules" -> {
            navigation.open(AppRoute.BUDGET_RULES)
        }

        "schedules" -> {
            navigation.open(AppRoute.SCHEDULES)
        }

        "payees" -> {
            navigation.open(AppRoute.MANAGE_PAYEES)
        }

        "spending-trends" -> {
            navigation.open(AppRoute.SPENDING_TRENDS)
        }

        "spending-forecast" -> {
            navigation.open(AppRoute.SPENDING_FORECAST)
        }

        "monthly-review" -> {
            navigation.open(AppRoute.MONTHLY_REVIEW)
        }

        "custom-reports" -> {
            navigation.open(AppRoute.CUSTOM_REPORTS)
        }

        "dashboards" -> {
            navigation.open(AppRoute.DASHBOARDS)
        }

        "subscriptions" -> {
            navigation.open(AppRoute.SUBSCRIPTIONS)
        }

        "bill-calendar" -> {
            navigation.open(AppRoute.BILL_CALENDAR)
        }

        "cash-flow" -> {
            navigation.open(AppRoute.CASH_FLOW)
        }

        "budget-checkup" -> {
            navigation.open(AppRoute.DATA_HEALTH)
        }

        "what-if" -> {
            navigation.open(AppRoute.WHAT_IF)
        }

        "extra-money" -> {
            navigation.open(AppRoute.EXTRA_MONEY)
        }

        "goal-timeline" -> {
            navigation.open(AppRoute.GOAL_TIMELINE)
        }

        "debt-payoff" -> {
            navigation.open(AppRoute.DEBT_PAYOFF)
        }

        "retirement" -> {
            navigation.open(AppRoute.RETIREMENT)
        }

        "reimbursements" -> {
            navigation.open(AppRoute.REIMBURSEMENTS)
        }

        "shared-bills" -> {
            navigation.open(AppRoute.SHARED_BILLS)
        }

        "residence" -> {
            navigation.open(AppRoute.RESIDENCE)
        }

        "change-history" -> {
            navigation.open(AppRoute.CHANGE_HISTORY)
        }

        "household" -> {
            navigation.open(AppRoute.HOUSEHOLD)
        }

        "currencies" -> {
            navigation.open(AppRoute.EXCHANGE_RATES)
        }

        "automation" -> {
            navigation.open(AppRoute.AUTOMATION)
        }

        "bank-connections" -> {
            navigation.open(AppRoute.BANK_CONNECTIONS)
        }

        "security" -> {
            navigation.open(AppRoute.SECURITY_PRIVACY)
        }

        "export" -> {
            navigation.open(AppRoute.EXPORT)
        }

        "appearance" -> {
            navigation.open(AppRoute.APPEARANCE)
        }
    }
}

private const val SCREENSHOT_SETTLE_MILLIS = 1_500L
