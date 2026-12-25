package app.tandemforactual.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.WindowSizeInfo
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import app.tandemforactual.ui.feature.activity.ActivityTransactionSortCache
import app.tandemforactual.ui.feature.reports.ReportsDataCache
import kotlin.test.assertTrue

/** Shows every route in turn with long sample names and huge amounts, and fails listing everything that doesn't fit. */
internal fun ComposeContentTestRule.sweepRoutes(
    fontScale: Float? = null,
    strictText: Boolean = false,
    checkWindow: (WindowSizeInfo) -> Unit = {},
) {
    val shown = mutableStateOf(AppRoute.HOME)
    val state = sampleState()
    val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    lateinit var window: WindowSizeInfo
    setContent {
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
            window = currentWindowSizeInfo()
            val route = shown.value
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true, interfaceMode = InterfaceMode.ADVANCED) {
                PresetChrome(window, route, showBack = route !in TAB_ROUTES, state = state) {
                    key(route) { screenRegistry.getValue(route)(sampleScreenContext(route, state, session)) }
                }
            }
        }
    }
    checkWindow(window)
    val at = "${window.widthDp}x${window.heightDp}dp" + (fontScale?.let { " at font scale $it" } ?: "")
    val problems =
        SWEPT_ROUTES.flatMap { route ->
            runOnIdle { shown.value = route }
            try {
                waitForIdle()
            } catch (failure: Throwable) {
                throw AssertionError("$route failed to render at $at", failure)
            }
            windowFitProblems(route.name, strictText)
        }
    assertTrue(problems.isEmpty(), "At $at:\n" + problems.joinToString("\n"))
}

private val TAB_ROUTES = setOf(AppRoute.HOME, AppRoute.ACCOUNTS, AppRoute.ACTIVITY, AppRoute.BUDGET, AppRoute.REPORTS)
private val SWEPT_ROUTES = AppRoute.entries.filter { it != AppRoute.STARTUP && it in screenRegistry }

internal const val LONG_ACCOUNT = "Everyday joint chequing account at the credit union"
internal const val LONG_GROUP = "Household essentials and recurring bills"
internal const val LONG_CATEGORY = "Groceries and household supplies for the family"
internal const val LONG_PAYEE = "The Neighbourhood Grocery and Pharmacy Co-operative"
internal const val CARD_ACCOUNT = "Rewards credit card with travel insurance"
internal const val SCHEDULE_NAME = "Monthly rent for the apartment downtown"
internal const val GOAL_NAME = "Holiday trip to Lisbon with Maria"
internal const val BILL_NAME = "Rent shared with Maria and Alex"
internal const val SAMPLE_NOTE = "Rent for Marisol"
internal const val SAVINGS_ACCOUNT = "Long-term savings for the house deposit"
internal const val BIG = 9_876_543_210_99L

internal fun sampleState(): AppState =
    AppState().apply {
        selectedBudget = "Family budget shared with everyone in the household"
        selectedBudgetId = "budget"
        selectedAccountId = "checking"
        selectedCategoryGroupId = "essentials"
        selectedCategoryId = "groceries"
        selectedTransactionRecordId = "t1"
        selectedTransactionAccountId = "checking"
        selectedTransactionAccountName = LONG_ACCOUNT
        selectedTransactionPayeeName = LONG_PAYEE
        selectedTransactionCategoryName = LONG_CATEGORY
        selectedTransactionAmountMinor = -BIG
        selectedTransactionNotes = "$SAMPLE_NOTE, including the party supplies for Saturday"
        transactionNotes = SAMPLE_NOTE
        transactionPayee = LONG_PAYEE
        transactionCategory = LONG_CATEGORY
        transactionAccount = LONG_ACCOUNT
        ruleEditorRuleId = ""
    }

private val sampleAccounts =
    listOf(
        LiveAccountSummary("checking", LONG_ACCOUNT, BIG, AccountKind.BANK, offBudget = false, accountGroupName = "Banking and everyday"),
        LiveAccountSummary("card", CARD_ACCOUNT, -BIG, AccountKind.CREDIT_CARD, offBudget = false),
        LiveAccountSummary("savings", SAVINGS_ACCOUNT, BIG, AccountKind.SAVINGS, offBudget = true),
    )

private val sampleMonth =
    LiveBudgetMonthSummary(
        toBudgetMinor = -BIG,
        incomeAvailableMinor = BIG,
        totalBudgetedMinor = BIG,
        totalSpentMinor = -BIG,
        groups =
            listOf(
                LiveCategoryGroupSummary(
                    "essentials",
                    LONG_GROUP,
                    listOf(
                        LiveCategorySummary("groceries", LONG_CATEGORY, BIG, -BIG, -BIG),
                        LiveCategorySummary("rent", "Rent", BIG, -BIG, BIG, carryover = true),
                    ),
                ),
                LiveCategoryGroupSummary("income", "Income", listOf(LiveCategorySummary("salary", "Salary", 0, BIG, BIG)), isIncome = true),
            ),
        totalIncomeMinor = BIG,
    )

private val sampleTransactions =
    listOf(
        TransactionItem(
            payee = LONG_PAYEE,
            category = LONG_CATEGORY,
            dateLabel = "Wednesday 26 November",
            amountMinorUnits = -BIG,
            icon = "",
            account = LONG_ACCOUNT,
            accountId = "checking",
            recordId = "t1",
            notes = SAMPLE_NOTE,
            dateIso = "2026-11-26",
            categoryId = "groceries",
        ),
        TransactionItem(LONG_ACCOUNT, "", "Tuesday 25 November", BIG, "", accountId = "card", recordId = "t2", isTransfer = true),
    )

private val sampleSchedules =
    listOf(
        LiveScheduleSummary(
            "rent",
            SCHEDULE_NAME,
            "2026-12-01",
            "\"2026-12-01\"",
            "checking",
            LONG_ACCOUNT,
            null,
            -BIG,
            null,
            "is",
            canSkip = true,
        ),
        LiveScheduleSummary(
            "coop",
            LONG_PAYEE,
            "2026-12-01",
            "\"2026-12-01\"",
            "checking",
            LONG_ACCOUNT,
            null,
            -BIG,
            null,
            "is",
            canSkip = true,
        ),
    )

@Composable
internal fun sampleScreenContext(
    route: AppRoute,
    state: AppState,
    session: TandemMobileSession,
    navigation: AppNavigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {}),
    currentBudgetMonth: LiveBudgetMonthSummary? = sampleMonth,
): ScreenContext =
    ScreenContext(
        route = route,
        foreground = { true },
        state = state,
        deviceName = "Pixel Tablet",
        navigation = navigation,
        mobileSession = session,
        reportsDataCache = ReportsDataCache(),
        onSignIn = {},
        onStartOpenIdSignIn = {},
        onRefreshBudgets = {},
        onPrepareBudgetUnlock = {},
        onOpenSelectedBudget = {},
        onAppLockOn = {},
        onRetrySync = {},
        backgroundSyncSupported = true,
        merchantIconMatcher = null,
        merchantIconMatcherLoadError = null,
        merchantIconCatalog = null,
        merchantIconCatalogLoadError = null,
        liveTransactions = sampleTransactions,
        liveActivityTransactions = sampleTransactions,
        liveUncategorized = emptyList(),
        onActivitySelectionTotalChanged = {},
        activitySortCache = ActivityTransactionSortCache(),
        liveAccounts = sampleAccounts,
        liveSchedules = sampleSchedules,
        liveBudgetMonth = sampleMonth,
        currentBudgetMonth = currentBudgetMonth,
        onSyncNow = {},
        onBudgetGroupReorderModeChange = {},
        onSaveTransaction = { _, _ -> },
        onDeleteTransaction = {},
        onCreateTransaction = { _, _ -> },
        onResolveConflict = { _, _, _ -> },
        onDiscardWrite = {},
        onRetryUncertainWrite = {},
        onCheckUncertainWriteStatus = {},
        onForgetDevice = {},
        onForgetDeviceLocally = {},
        onRequestNotificationPermission = null,
        onOpenNotificationSettings = null,
        notificationPermissionEnabled = null,
        onToggleNotificationPermission = null,
        scope = rememberCoroutineScope(),
        uriHandler = LocalUriHandler.current,
    )

private const val SETTLE_ROUNDS = 2
private const val SETTLE_STEP_MILLIS = 150L
private const val SETTLE_LIMIT_NANOS = 15_000_000_000L

/** [read] again and again until it gives the same texts [SETTLE_ROUNDS] times in a row, so figures worked out off the main thread have landed; fails after a limit. */
internal fun ComposeContentTestRule.settledTexts(read: () -> List<String>): List<String> {
    val deadline = System.nanoTime() + SETTLE_LIMIT_NANOS
    var previous = read()
    var same = 0
    while (same < SETTLE_ROUNDS) {
        check(System.nanoTime() < deadline) { "The screen never stopped changing" }
        Thread.sleep(SETTLE_STEP_MILLIS)
        waitForIdle()
        val current = read()
        if (current == previous) same++ else same = 0
        previous = current
    }
    return previous
}
