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
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.ReportFlow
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
import app.tandemforactual.ui.core.session.signInWithPassword
import app.tandemforactual.ui.core.state.AppRoute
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

private suspend fun seedDemoPlanningForScreenshots(
    ctx: ShellContext,
    budgetId: String,
) {
    val planning = ctx.mobileSession.planning
    val accounts = ctx.shell.liveAccounts
    val categories = ctx.mobileSession.categoryRecords
    val savingsAccount = accounts.firstOrNull { it.name.contains("savings", ignoreCase = true) }
    val brokerageAccount = accounts.firstOrNull { it.name.contains("brokerage", ignoreCase = true) }
    val cardAccount = accounts.firstOrNull { it.name.contains("card", ignoreCase = true) && (it.balanceMinor ?: 0L) < 0L }
    val loanAccount = accounts.firstOrNull { it.name.contains("loan", ignoreCase = true) && (it.balanceMinor ?: 0L) < 0L }
    val travelCategory = categories.firstOrNull { it.recordName()?.contains("travel", ignoreCase = true) == true }

    if (planning.savingsGoals.isEmpty()) {
        planning.saveSavingsGoal(
            budgetId,
            SavingsGoal(
                id = "demo-goal-emergency",
                name = "Emergency fund",
                targetMinor = 1_500_000L,
                currency = "USD",
                targetDate = "2027-06-01",
                accountId = savingsAccount?.id,
                shared = true,
            ),
        )
        planning.saveSavingsGoal(
            budgetId,
            SavingsGoal(
                id = "demo-goal-japan",
                name = "Autumn trip to Japan",
                targetMinor = 450_000L,
                currency = "USD",
                targetDate = "2027-10-15",
                categoryId = travelCategory?.recordId,
                shared = true,
            ),
        )
        planning.saveSavingsGoal(
            budgetId,
            SavingsGoal(
                id = "demo-goal-home",
                name = "Home down payment",
                targetMinor = 6_000_000L,
                currency = "USD",
                targetDate = "2029-05-01",
                accountId = brokerageAccount?.id,
                shared = false,
            ),
        )
    }

    if (planning.debtTerms.isEmpty()) {
        cardAccount?.let {
            planning.saveDebtTerms(
                budgetId,
                DebtTerms(
                    id = "demo-debt-card",
                    accountId = it.id,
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
                    id = "demo-debt-loan",
                    accountId = it.id,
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

    if (planning.retirementProfiles.isEmpty()) {
        planning.saveRetirementSetup(
            budgetId,
            regions = listOf("US"),
            profiles =
                listOf(
                    RetirementProfile(
                        planId = K401.id,
                        accountId = brokerageAccount?.id,
                        birthYear = 1991,
                        salaryMinor = 12_000_000L,
                        contributionBasisPoints = 1_000,
                        match = EmployerMatch.simple(rateBasisPoints = 5_000, upToBasisPoints = 600),
                    ),
                    RetirementProfile(
                        planId = "us-ira",
                        accountId = brokerageAccount?.id,
                        birthYear = 1991,
                    ),
                    RetirementProfile(
                        planId = "us-hsa",
                        accountId = savingsAccount?.id,
                        birthYear = 1991,
                        family = true,
                    ),
                ),
        )
    }

    if (planning.sharedBills.isEmpty()) {
        planning.saveSharedBill(
            budgetId,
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
        )
        planning.saveSharedBill(
            budgetId,
            SharedBill(
                id = "demo-shared-internet",
                name = "Home fiber internet",
                tag = SharedBill.tagFor("Home fiber internet"),
                dueDay = 12,
                startMonth = "2026-01",
                members =
                    listOf(
                        SharedBillMember(name = "Alex", tag = "alex", shareMinor = 3_500L),
                    ),
            ),
        )
    }

    if (planning.reimbursements.isEmpty()) {
        planning.saveReimbursement(
            budgetId,
            Reimbursement(
                transactionId = "demo-reimb-lunch",
                amountMinor = 14_500L,
                from = "Employer",
                description = "Client team lunch",
                date = "2026-11-18",
                claimBy = "2026-12-10",
            ),
        )
        planning.saveReimbursement(
            budgetId,
            Reimbursement(
                transactionId = "demo-reimb-dental",
                amountMinor = 22_000L,
                from = "Health FSA",
                description = "Dental checkup",
                date = "2026-11-12",
                claimBy = "2026-12-15",
            ),
        )
        planning.saveReimbursement(
            budgetId,
            Reimbursement(
                transactionId = "demo-reimb-tickets",
                amountMinor = 9_600L,
                from = "Jordan",
                description = "Concert tickets",
                date = "2026-11-04",
                receivedOn = "2026-11-08",
            ),
        )
    }

    if (planning.jurisdictionPeriods.isEmpty()) {
        planning.saveJurisdictionPeriods(
            budgetId,
            listOf(
                JurisdictionPeriod(
                    id = "demo-period-ca",
                    kind = PeriodKind.RESIDENCE,
                    region = Region.CA,
                    from = "2019-09",
                    through = "2023-05",
                ),
                JurisdictionPeriod(
                    id = "demo-period-us",
                    kind = PeriodKind.RESIDENCE,
                    region = Region.US,
                    from = "2023-06",
                    through = null,
                ),
            ),
        )
    }

    if (planning.deviceNames.isEmpty()) {
        val currentNode =
            ctx.mobileSession.insights
                .loadChangeHistory(budgetId, null)
                ?.deviceNode
        currentNode?.let { planning.nameDevice(budgetId, it, "Pixel 7") }
        planning.nameDevice(budgetId, "demo-partner-iphone", "Alex’s iPhone")
    }

    if (planning.customReports.isEmpty()) {
        planning.saveCustomReport(
            budgetId,
            CustomReport(
                id = "demo-report-food",
                name = "Groceries & dining (3 months)",
                range = ReportRange.LAST_3_MONTHS,
                grouping = ReportGrouping.CATEGORY,
                flow = ReportFlow.SPENDING,
            ),
        )
        planning.saveCustomReport(
            budgetId,
            CustomReport(
                id = "demo-report-cash",
                name = "Net cash flow (YTD)",
                range = ReportRange.YEAR_TO_DATE,
                grouping = ReportGrouping.ACCOUNT,
                flow = ReportFlow.NET,
            ),
        )
        planning.saveCustomReport(
            budgetId,
            CustomReport(
                id = "demo-report-payees",
                name = "Top payees (12 months)",
                range = ReportRange.LAST_12_MONTHS,
                grouping = ReportGrouping.PAYEE,
                flow = ReportFlow.SPENDING,
            ),
        )
    }
}

private const val SCREENSHOT_SETTLE_MILLIS = 1_500L
