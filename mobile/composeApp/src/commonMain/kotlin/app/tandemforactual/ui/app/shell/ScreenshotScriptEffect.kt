@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.ReportBalance
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.K401
import app.tandemforactual.ui.app.ScreenshotScript
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.loadBudgets
import app.tandemforactual.ui.core.session.planning.saveReceiptPhotoSettings
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.theme.AccentChoice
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
        screenshotScript.accent?.let { requested ->
            AccentChoice.entries
                .firstOrNull { it.name.equals(requested, ignoreCase = true) }
                ?.let { state.accent = it }
        }
        state.hasCompletedSyncOnboarding = true
        state.permissionsReviewed = true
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
        seedDemoPlanningForScreenshots(ctx, budget.budgetId)
        delay(SCREENSHOT_SETTLE_MILLIS)
        showScriptedScreen(ctx, screenshotScript)
    }
}

private suspend fun showScriptedScreen(
    ctx: ShellContext,
    screenshotScript: ScreenshotScript,
) {
    if (screenshotScript.screen in SCRIPTED_TABS) showScriptedTab(ctx, screenshotScript) else openScriptedPage(ctx, screenshotScript)
}

private val SCRIPTED_TABS = setOf("budget", "activity", "accounts", "reports", "home")

private suspend fun showScriptedTab(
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

        "home" -> {
            navigation.selectTab(AppRoute.HOME)
        }
    }
}

private suspend fun openScriptedPage(
    ctx: ShellContext,
    screenshotScript: ScreenshotScript,
) {
    val state = ctx.state
    val navigation = ctx.navigation
    val select = screenshotScript.select
    when (screenshotScript.screen) {
        "receipt-photos" -> {
            ctx.mobileSession.saveReceiptPhotoSettings(state.selectedBudgetId, ReceiptPhotoSettings(keep = true))
            navigation.open(AppRoute.RECEIPT_PHOTOS)
        }

        "add" -> {
            navigation.newTransaction(null)
        }

        "category" -> {
            ctx.mobileSession.categoryRecords.firstOrNull { it.recordName() == select }?.let {
                state.selectedCategoryId = it.recordId
                navigation.open(AppRoute.CATEGORY_DETAIL)
            }
        }

        "account-detail" -> {
            ctx.shell.liveAccounts.firstOrNull { it.name == select }?.let {
                state.selectedAccountId = it.id
                navigation.open(AppRoute.ACCOUNT_DETAIL)
            }
        }

        "planning-recovery-key" -> {
            ctx.mobileSession.planning.syncStatus = PlanningSyncStatus.SYNCED
            navigation.open(AppRoute.PLANNING_RECOVERY_KEY)
        }

        "migration-wizard" -> {
            state.migrationSheetRequested = true
            navigation.open(AppRoute.SETTINGS)
        }

        "fresh-start" -> {
            state.freshStartSheetRequested = true
            navigation.open(AppRoute.SETTINGS)
        }

        else -> {
            scriptedRoute(screenshotScript.screen)?.let { navigation.open(it) }
        }
    }
}

private fun scriptedRoute(screen: String): AppRoute? =
    SCRIPTED_OPEN_ROUTES[screen] ?: AppRoute.entries.firstOrNull { it.name == screen.uppercase().replace('-', '_') }

private val SCRIPTED_OPEN_ROUTES: Map<String, AppRoute> =
    mapOf(
        "home-layout" to AppRoute.HOME_LAYOUT,
        "rules" to AppRoute.BUDGET_RULES,
        "schedules" to AppRoute.SCHEDULES,
        "payees" to AppRoute.MANAGE_PAYEES,
        "spending-trends" to AppRoute.SPENDING_TRENDS,
        "spending-forecast" to AppRoute.SPENDING_FORECAST,
        "monthly-review" to AppRoute.MONTHLY_REVIEW,
        "custom-reports" to AppRoute.CUSTOM_REPORTS,
        "dashboards" to AppRoute.DASHBOARDS,
        "money-flow" to AppRoute.MONEY_FLOW,
        "subscriptions" to AppRoute.SUBSCRIPTIONS,
        "bill-calendar" to AppRoute.BILL_CALENDAR,
        "cash-flow" to AppRoute.CASH_FLOW,
        "budget-checkup" to AppRoute.DATA_HEALTH,
        "what-if" to AppRoute.WHAT_IF,
        "extra-money" to AppRoute.EXTRA_MONEY,
        "paycheck-planner" to AppRoute.PAYCHECK_PLANNER,
        "goal-timeline" to AppRoute.GOAL_TIMELINE,
        "debt-payoff" to AppRoute.DEBT_PAYOFF,
        "retirement" to AppRoute.RETIREMENT,
        "reimbursements" to AppRoute.REIMBURSEMENTS,
        "shared-bills" to AppRoute.SHARED_BILLS,
        "residence" to AppRoute.RESIDENCE,
        "change-history" to AppRoute.CHANGE_HISTORY,
        "household" to AppRoute.HOUSEHOLD,
        "currencies" to AppRoute.EXCHANGE_RATES,
        "automation" to AppRoute.AUTOMATION,
        "bank-connections" to AppRoute.BANK_CONNECTIONS,
        "security" to AppRoute.SECURITY_PRIVACY,
        "export" to AppRoute.EXPORT,
        "appearance" to AppRoute.APPEARANCE,
    )

private suspend fun seedDemoPlanningForScreenshots(
    ctx: ShellContext,
    budgetId: String,
) {
    seedDemoGoals(ctx, budgetId)
    seedDemoDebts(ctx, budgetId)
    seedDemoRetirementAndBills(ctx, budgetId)
    seedDemoReimbursementsAndResidence(ctx, budgetId)
    seedDemoDevicesAndReports(ctx, budgetId)
    seedDemoHoldingsAndOrders(ctx, budgetId)
}

private suspend fun seedDemoGoals(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    val accounts = ctx.shell.liveAccounts
    val savingsAccount = accounts.firstOrNull { it.name.contains("savings", ignoreCase = true) }
    val brokerageAccount = accounts.firstOrNull { it.name.contains("brokerage", ignoreCase = true) }
    val travelCategory = ctx.mobileSession.categoryRecords.firstOrNull { it.recordName()?.contains("travel", ignoreCase = true) == true }
    if (planning.savingsGoals.isEmpty()) {
        val goals =
            listOf(
                SavingsGoal(
                    "demo-goal-emergency",
                    "Emergency fund",
                    1_500_000L,
                    "USD",
                    "2027-06-01",
                    accountId = savingsAccount?.id,
                    shared = true,
                ),
                SavingsGoal(
                    "demo-goal-japan",
                    "Autumn trip to Japan",
                    450_000L,
                    "USD",
                    "2027-10-15",
                    categoryId = travelCategory?.recordId,
                    shared = true,
                ),
                SavingsGoal(
                    "demo-goal-home",
                    "Home down payment",
                    6_000_000L,
                    "USD",
                    "2029-05-01",
                    accountId = brokerageAccount?.id,
                    shared = false,
                ),
            )
        goals.forEach { planning.saveSavingsGoal(budgetId, it) }
    }
}

private suspend fun seedDemoDebts(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    val accounts = ctx.shell.liveAccounts
    val cardAccount = accounts.firstOrNull { it.name.contains("card", ignoreCase = true) && (it.balanceMinor ?: 0L) < 0L }
    val loanAccount = accounts.firstOrNull { it.name.contains("loan", ignoreCase = true) && (it.balanceMinor ?: 0L) < 0L }
    if (planning.debtTerms.isEmpty()) {
        cardAccount?.let {
            planning.saveDebtTerms(
                budgetId,
                DebtTerms(
                    "demo-debt-card",
                    it.id,
                    aprBasisPoints = 2_199,
                    minimumPaymentMinor = 4_500L,
                    dueDay = 18,
                    kind = DebtKind.CARD,
                    paysInFull = false,
                    shared = true,
                    creditLimitMinor = 800_000L,
                ),
            )
        }
        loanAccount?.let {
            planning.saveDebtTerms(
                budgetId,
                DebtTerms(
                    "demo-debt-loan",
                    it.id,
                    aprBasisPoints = 590,
                    minimumPaymentMinor = 34_000L,
                    dueDay = 5,
                    kind = DebtKind.LOAN,
                    paysInFull = false,
                    shared = true,
                ),
            )
        }
    }
}

private suspend fun seedDemoRetirementAndBills(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    val accounts = ctx.shell.liveAccounts
    val savingsAccount = accounts.firstOrNull { it.name.contains("savings", ignoreCase = true) }
    val brokerageAccount = accounts.firstOrNull { it.name.contains("brokerage", ignoreCase = true) }

    if (planning.retirementProfiles.isEmpty()) {
        planning.saveRetirementSetup(
            budgetId,
            regions = listOf("US"),
            profiles =
                listOf(
                    RetirementProfile(
                        planId = K401.id,
                        accountIds = listOfNotNull(brokerageAccount?.id),
                        birthYear = 1991,
                        salaryMinor = 12_000_000L,
                        contributionBasisPoints = 1_000,
                        match = EmployerMatch.simple(rateBasisPoints = 5_000, upToBasisPoints = 600),
                    ),
                    RetirementProfile(planId = "us-ira", accountIds = listOfNotNull(brokerageAccount?.id), birthYear = 1991),
                    RetirementProfile(planId = "us-hsa", accountIds = listOfNotNull(savingsAccount?.id), birthYear = 1991, family = true),
                ),
            status = null,
        )
    }

    if (planning.sharedBills.isEmpty()) {
        val bills =
            listOf(
                SharedBill(
                    id = "demo-shared-phone",
                    name = "Family phone plan",
                    tag = SharedBill.tagFor("Family phone plan"),
                    dueDay = 24,
                    startMonth = "2026-01",
                    members =
                        listOf(
                            SharedBillMember(name = "Alex", tag = "alex", shareMinor = 4_500L),
                            SharedBillMember(name = "Jordan", tag = "jordan", shareMinor = 4_500L),
                        ),
                ),
                SharedBill(
                    id = "demo-shared-internet",
                    name = "Home fiber internet",
                    tag = SharedBill.tagFor("Home fiber internet"),
                    dueDay = 12,
                    startMonth = "2026-01",
                    members = listOf(SharedBillMember(name = "Alex", tag = "alex", shareMinor = 3_500L)),
                ),
            )
        bills.forEach { planning.saveSharedBill(budgetId, it) }
    }
}

private suspend fun seedDemoReimbursementsAndResidence(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    if (planning.reimbursements.isEmpty()) {
        val items =
            listOf(
                Reimbursement("demo-reimb-lunch", 14_500L, "Employer", "Client team lunch", "2026-11-18", claimBy = "2026-12-10"),
                Reimbursement("demo-reimb-dental", 22_000L, "Health FSA", "Dental checkup", "2026-11-12", claimBy = "2026-12-15"),
                Reimbursement("demo-reimb-tickets", 9_600L, "Jordan", "Concert tickets", "2026-11-04", receivedOn = "2026-11-08"),
            )
        items.forEach { planning.saveReimbursement(budgetId, it) }
    }

    if (planning.jurisdictionPeriods.isEmpty()) {
        planning.saveJurisdictionPeriods(
            budgetId,
            listOf(
                JurisdictionPeriod("demo-period-ca", PeriodKind.RESIDENCE, Region.CA, from = "2019-09", through = "2023-05"),
                JurisdictionPeriod("demo-period-us", PeriodKind.RESIDENCE, Region.US, from = "2023-06", through = null),
            ),
        )
    }
}

private suspend fun seedDemoDevicesAndReports(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    if (planning.deviceNames.isEmpty()) {
        val currentNode =
            ctx.mobileSession.insights
                .loadChangeHistory(budgetId, null)
                ?.deviceNode
        currentNode?.let { planning.nameDevice(budgetId, it, "Pixel 7") }
        planning.nameDevice(budgetId, "demo-partner-iphone", "Alex’s iPhone")
    }

    if (planning.customReports.isEmpty()) {
        val reports =
            listOf(
                CustomReport(
                    "demo-report-food",
                    "Groceries & dining (3 months)",
                    ReportRange.LAST_3_MONTHS,
                    ReportGrouping.CATEGORY,
                    ReportBalance.PAYMENT,
                ),
                CustomReport(
                    "demo-report-cash",
                    "Net cash flow (YTD)",
                    ReportRange.YEAR_TO_DATE,
                    ReportGrouping.ACCOUNT,
                    ReportBalance.NET,
                ),
                CustomReport(
                    "demo-report-payees",
                    "Top payees (12 months)",
                    ReportRange.LAST_12_MONTHS,
                    ReportGrouping.PAYEE,
                    ReportBalance.PAYMENT,
                ),
            )
        reports.forEach { planning.saveCustomReport(budgetId, it) }
    }
}

private const val SCREENSHOT_SETTLE_MILLIS = 1_500L
