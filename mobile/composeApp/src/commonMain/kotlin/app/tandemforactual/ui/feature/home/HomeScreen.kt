@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.ExperienceSettings
import app.tandemforactual.ui.core.state.HomeData
import app.tandemforactual.ui.core.state.HomeEntry
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.HomePlan
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.planHome
import app.tandemforactual.ui.core.state.uncategorized
import app.tandemforactual.ui.core.ui.AutoAssignSheet
import app.tandemforactual.ui.core.ui.LiveUpcomingBillsCard
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.core.ui.SavingsGoalsCard
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.core.ui.isCreditCard
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.templates.DashboardCard
import app.tandemforactual.ui.design.templates.PageDashboardLazyColumn
import app.tandemforactual.ui.design.templates.dashboardItems
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_more
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** What Home can show from the data on this device. */
internal fun homeData(
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem> = transactions.uncategorized(),
): HomeData {
    val open = accounts.filterNot { it.closed }
    return HomeData(
        uncategorizedCount = uncategorized.size,
        hasSchedules = schedules.isNotEmpty(),
        hasBudget = month != null,
        hasAccounts = open.isNotEmpty(),
        hasActivity = transactions.isNotEmpty(),
        hasDebtAccounts = open.any { (it.balanceMinor ?: 0) < 0 },
    )
}

@Composable
internal fun HomeScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    thisMonth: LiveBudgetMonthSummary?,
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem> = emptyList(),
    onSyncNow: () -> Unit = {},
) {
    val tracking = state.isTrackingBudget
    val safeToSpend = rememberSafeToSpend(state, month)
    val data =
        rememberHomeData(mobileSession, accounts, month, schedules, transactions, uncategorized).copy(
            hasSafeToSpend =
                safeToSpend != null,
        )
    val editors = rememberPlanningEditors(state, mobileSession, month)
    val experience = state.experience ?: ExperienceSettings()
    val toBudget = month?.toBudgetMinor?.takeUnless { tracking }
    val plan = pinHomeCards(planHome(experience, state.interfaceMode, data), omitBudgetSummary = toBudget != null)
    val showReview = data.uncategorizedCount > 0 && HomeModule.REVIEW_INBOX !in experience.hiddenModules
    var autoAssigning by remember { mutableStateOf(false) }
    val settings = mobileSession.budgetDisplaySettings
    val money: @Composable (Long) -> Unit = { amount ->
        PrivacyAmountText(formatCurrency(amount, settings), state.privacyModeEnabled, color = tandemPalette.muted)
    }
    val card: @Composable (HomeEntry) -> Unit = { entry ->
        if (entry is HomeEntry.Setup) {
            HomeSetupCard(entry.module, editors, navigation)
        } else {
            HomeEntryCard(
                entry.module,
                state,
                mobileSession,
                editors,
                navigation,
                accounts,
                month,
                thisMonth,
                schedules,
                transactions,
                uncategorized,
                settings,
                money,
                safeToSpend,
            )
        }
    }
    val toBudgetCard: @Composable () -> Unit = {
        HomeToBudgetEntry(toBudget ?: 0, state, settings, navigation) { autoAssigning = true }
    }
    val waiting = mobileSession.waitingToReview(uncategorized)
    val reviewCard: @Composable () -> Unit = { ReviewInboxCard(HomeModule.REVIEW_INBOX, state, navigation, uncategorized, waiting) }
    val hasToBudget = toBudget != null
    val loaded = rememberHomeLoaded(state, mobileSession, accounts, month)
    val cards =
        remember(plan, hasToBudget, showReview, loaded) {
            if (!loaded) return@remember emptyList<DashboardCard>()
            homeCards(toBudgetCard.takeIf { hasToBudget }, reviewCard.takeIf { showReview }, plan, card)
        }
    HomeDashboard(
        mobileSession,
        navigation,
        cards,
        onSyncNow.takeIf { state.selectedBudgetId.isNotBlank() && mobileSession.isAuthenticated },
    )
    AutoAssignSheet(autoAssigning, state, mobileSession, month) { autoAssigning = false }
}

/** How long Home holds its cards back for the local budget before showing what it has. */
private const val HOME_LOAD_LIMIT_MS = MILLIS_PER_SECOND

/** Whether Home is still waiting on the local budget, so a card that arrives late would push the others down. */
internal fun homeStillLoading(
    accountsLoading: Boolean,
    hasAccountRecords: Boolean,
    accounts: List<LiveAccountSummary>,
    monthLoading: Boolean,
    hasMonthRecord: Boolean,
    month: LiveBudgetMonthSummary?,
): Boolean = accountsLoading || monthLoading || (hasAccountRecords && accounts.isEmpty()) || (hasMonthRecord && month == null)

/** Home shows its cards together once the budget's accounts and month are read, and keeps them shown after that. */
@Composable
private fun rememberHomeLoaded(
    state: AppState,
    mobileSession: TandemMobileSession,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
): Boolean {
    val monthRecord =
        mobileSession.selectedBudgetMonthRecord?.takeIf {
            it.budgetId == state.selectedBudgetId && it.recordId == state.selectedMonthId
        }
    val loading =
        homeStillLoading(
            mobileSession.isLoadingAccountRecords,
            mobileSession.accountRecords.isNotEmpty(),
            accounts,
            mobileSession.isLoadingSelectedBudgetMonth,
            monthRecord != null,
            month,
        )
    var loaded by remember(state.selectedBudgetId) { mutableStateOf(false) }
    LaunchedEffect(state.selectedBudgetId, loading) {
        if (loading) delay(HOME_LOAD_LIMIT_MS)
        loaded = true
    }
    return loaded || !loading
}

/** Home's cards under the sync notice; sync progress only touches the notice and the refresh indicator. */
@Composable
private fun HomeDashboard(
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    cards: List<DashboardCard>,
    onRefresh: (() -> Unit)?,
) {
    val syncCard =
        remember(mobileSession, navigation) {
            DashboardCard("home-sync", fullWidth = true) { HomeSyncNotice(mobileSession, navigation) }
        }
    val showSyncNotice = mobileSession.syncError != null && !mobileSession.isSyncing
    val shown = remember(cards, showSyncNotice, syncCard) { if (showSyncNotice) listOf(syncCard) + cards else cards }
    PageDashboardLazyColumn(isRefreshing = mobileSession.isSyncing, onRefresh = onRefresh) { columns ->
        dashboardItems("home-dashboard", columns, TandemSpacing.large, shown)
    }
}

/**
 * Cards already pinned at the top of Home are left out of the arranged modules below, and the next modules move up into
 * their prominent places, so whether a pinned card shows never moves the others.
 */
internal fun pinHomeCards(
    plan: HomePlan,
    omitBudgetSummary: Boolean = false,
): HomePlan {
    val omitted = if (omitBudgetSummary) setOf(HomeModule.REVIEW_INBOX, HomeModule.BUDGET_SUMMARY) else setOf(HomeModule.REVIEW_INBOX)
    val prominent = plan.prominent.filterNot { it.module in omitted }
    val more = plan.more.filterNot { it.module in omitted }
    val lifted = plan.prominent.size - prominent.size
    return HomePlan(prominent + more.take(lifted), more.drop(lifted))
}

/** The review inbox sits at the top of Home under the budget total, so it is left out of the arranged modules. */
internal fun pinReviewInbox(plan: HomePlan): HomePlan = pinHomeCards(plan, omitBudgetSummary = false)

@Composable
private fun HomeSyncNotice(
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    SyncNoticeCard(
        Lucide.CircleAlert,
        tandemPalette.warning,
        stringResource(Res.string.sync_needs_attention),
        mobileSession.syncError
            ?.resolve()
            .orEmpty(),
        {
            navigation.open(AppRoute.SYNC_CENTER)
        },
    )
}

@Composable
private fun rememberHomeData(
    mobileSession: TandemMobileSession,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem>,
): HomeData {
    val data =
        remember(accounts, month, schedules, transactions, uncategorized) {
            homeData(accounts, month, schedules, transactions, uncategorized)
        }
    return data.copy(
        uncategorizedCount = maxOf(mobileSession.uncategorizedCount, data.uncategorizedCount),
        savingsGoalCount = mobileSession.planning.savingsGoals.size,
        sharedBillCount = mobileSession.planning.sharedBills.size,
        hasCreditCards = accounts.any { !it.closed && it.isCreditCard(mobileSession.planning.debtTerms) },
    )
}

/** Home's cards in reading order: the pinned cards, the arranged modules, then the rest under a heading. */
private fun homeCards(
    toBudgetCard: (@Composable () -> Unit)?,
    reviewCard: (@Composable () -> Unit)?,
    plan: HomePlan,
    card: @Composable (HomeEntry) -> Unit,
): List<DashboardCard> {
    val pinned =
        listOfNotNull(
            toBudgetCard?.let { DashboardCard("home-to-budget", fullWidth = true, content = it) },
            reviewCard?.let { DashboardCard("home-review", fullWidth = true, content = it) },
        )
    val prominent = plan.prominent.map { entry -> DashboardCard("home-${entry.module.name}") { card(entry) } }
    if (plan.more.isEmpty()) return pinned + prominent
    val title =
        DashboardCard("home-more-title", fullWidth = true) {
            Text(
                stringResource(Res.string.home_more),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
                fontWeight = FontWeight.SemiBold,
            )
        }
    return pinned + prominent + title + plan.more.map { entry -> DashboardCard("home-more-${entry.module.name}") { card(entry) } }
}

@Composable
private fun HomeEntryCard(
    module: HomeModule,
    state: AppState,
    mobileSession: TandemMobileSession,
    editors: PlanningEditors,
    navigation: AppNavigation,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    thisMonth: LiveBudgetMonthSummary?,
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem>,
    settings: BudgetDisplaySettings?,
    money: @Composable (Long) -> Unit,
    safeToSpend: SafeToSpend?,
) {
    val open = accounts.filterNot { it.closed }
    when (module) {
        HomeModule.UPCOMING_BILLS -> {
            LiveUpcomingBillsCard(state, mobileSession, navigation, schedules)
        }

        HomeModule.REVIEW_INBOX -> {
            ReviewInboxCard(module, state, navigation, uncategorized, mobileSession.waitingToReview(uncategorized))
        }

        HomeModule.CATEGORY_PROGRESS -> {
            CategoryProgressCard(module, state, navigation, month, settings, money)
        }

        HomeModule.MONTH_SUMMARY -> {
            MonthSummaryCard(module, navigation, month, money)
        }

        HomeModule.BUDGET_SUMMARY -> {
            BudgetSummaryCard(module, state, navigation, month, money)
        }

        HomeModule.DEBT_OVERVIEW, HomeModule.CARD_READINESS -> {
            HomeDebtEntry(module, state, mobileSession, editors, navigation, open, thisMonth, money)
        }

        HomeModule.NET_WORTH -> {
            HomeNetWorthEntry(state, mobileSession, navigation, open, settings)
        }

        HomeModule.ACCOUNTS -> {
            AccountsSummaryCard(module, state, navigation, open, rememberHomeBalances(state, mobileSession), money)
        }

        HomeModule.RECENT_ACTIVITY -> {
            RecentActivityCard(module, state, navigation, transactions)
        }

        HomeModule.SHARED_BILLS -> {
            SharedBillsHomeCard(module, state, mobileSession, navigation)
        }

        HomeModule.SAFE_TO_SPEND -> {
            safeToSpend?.let { HomeSafeToSpendCard(it, settings, state.privacyModeEnabled) { navigation.selectTab(AppRoute.BUDGET) } }
        }

        HomeModule.SAVINGS_GOALS -> {
            SavingsGoalsCard(
                mobileSession.planning.savingsGoals,
                thisMonth,
                accounts,
                settings,
                rememberTodayIsoDate(),
                state.privacyModeEnabled,
                editors::editGoal,
            )
        }
    }
}

/** How many transactions wait for review: the session counts them all, [read] is only the newest few. */
private fun TandemMobileSession.waitingToReview(read: List<TransactionItem>): Int = maxOf(uncategorizedCount, read.size)
