@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.navigation.openTransaction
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
import app.tandemforactual.ui.core.state.categoryIconFor
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.planHome
import app.tandemforactual.ui.core.state.trackingMonthFigures
import app.tandemforactual.ui.core.state.uncategorized
import app.tandemforactual.ui.core.ui.AutoAssignSheet
import app.tandemforactual.ui.core.ui.LiveUpcomingBillsCard
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.core.ui.SavingsGoalsCard
import app.tandemforactual.ui.core.ui.SyncNoticeCard
import app.tandemforactual.ui.core.ui.activityTransactionLeading
import app.tandemforactual.ui.core.ui.isCreditCard
import app.tandemforactual.ui.core.ui.rememberPlanningEditors
import app.tandemforactual.ui.design.buttons.SecondaryButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.DashboardCard
import app.tandemforactual.ui.design.templates.PageDashboardLazyColumn
import app.tandemforactual.ui.design.templates.dashboardItems
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_to_budget
import app.tandemforactual.ui.generated.resources.home_more
import app.tandemforactual.ui.generated.resources.home_overspent
import app.tandemforactual.ui.generated.resources.home_saved
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.home_to_review
import app.tandemforactual.ui.generated.resources.section_see_all
import app.tandemforactual.ui.generated.resources.sync_needs_attention
import app.tandemforactual.ui.generated.resources.sync_open_label
import app.tandemforactual.ui.generated.resources.sync_review
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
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
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem> = emptyList(),
    onSyncNow: () -> Unit = {},
) {
    val today = rememberTodayIsoDate()
    val tracking = state.isTrackingBudget
    val safeToSpend = remember(month, state.selectedMonthId, today, tracking) { safeToSpend(month, state.selectedMonthId, today, tracking) }
    val known = rememberHomeData(mobileSession, accounts, month, schedules, transactions, uncategorized)
    val data = known.copy(hasSafeToSpend = safeToSpend != null)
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
        HomeEntryCard(
            entry,
            state,
            mobileSession,
            editors,
            navigation,
            accounts,
            month,
            schedules,
            transactions,
            uncategorized,
            settings,
            money,
            safeToSpend,
        )
    }
    val toBudgetCard: @Composable () -> Unit = {
        HomeToBudgetCard(
            toBudget ?: 0,
            settings,
            state.privacyModeEnabled,
            onOpenBudget = { navigation.selectTab(AppRoute.BUDGET) },
            onAutoAssign = { autoAssigning = true }.takeUnless { state.readOnlyMode },
        )
    }
    val reviewCard: @Composable () -> Unit = { ReviewInboxCard(HomeModule.REVIEW_INBOX, state, navigation, uncategorized, money) }
    val hasToBudget = toBudget != null
    val loaded = rememberHomeLoaded(state, mobileSession, accounts, month)
    val cards =
        remember(plan, hasToBudget, showReview, loaded) {
            if (!loaded) return@remember emptyList<DashboardCard>()
            val pinned =
                listOfNotNull(
                    DashboardCard("home-to-budget", fullWidth = true, content = toBudgetCard).takeIf { hasToBudget },
                    DashboardCard("home-review", fullWidth = true, content = reviewCard).takeIf { showReview },
                )
            homeCards(pinned, plan, card)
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

/** Cards already pinned at the top of Home are left out of the arranged modules below. */
internal fun pinHomeCards(
    plan: HomePlan,
    omitBudgetSummary: Boolean = false,
): HomePlan {
    val omitted = if (omitBudgetSummary) setOf(HomeModule.REVIEW_INBOX, HomeModule.BUDGET_SUMMARY) else setOf(HomeModule.REVIEW_INBOX)
    return HomePlan(
        plan.prominent.filterNot { it.module in omitted },
        plan.more.filterNot { it.module in omitted },
    )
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
        savingsGoalCount = mobileSession.planning.savingsGoals.size,
        sharedBillCount = mobileSession.planning.sharedBills.size,
        hasCreditCards = accounts.any { !it.closed && it.isCreditCard(mobileSession.planning.debtTerms) },
    )
}

/** Home's cards in reading order: the pinned cards, the arranged modules, then the rest under a heading. */
private fun homeCards(
    pinned: List<DashboardCard>,
    plan: HomePlan,
    card: @Composable (HomeEntry) -> Unit,
): List<DashboardCard> {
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
    entry: HomeEntry,
    state: AppState,
    mobileSession: TandemMobileSession,
    editors: PlanningEditors,
    navigation: AppNavigation,
    accounts: List<LiveAccountSummary>,
    month: LiveBudgetMonthSummary?,
    schedules: List<LiveScheduleSummary>,
    transactions: List<TransactionItem>,
    uncategorized: List<TransactionItem>,
    settings: BudgetDisplaySettings?,
    money: @Composable (Long) -> Unit,
    safeToSpend: SafeToSpend?,
) {
    val module = entry.module
    if (entry is HomeEntry.Setup) {
        HomeSetupCard(module, editors, navigation)
        return
    }
    val open = accounts.filterNot { it.closed }
    when (module) {
        HomeModule.UPCOMING_BILLS -> {
            LiveUpcomingBillsCard(state, mobileSession, navigation, schedules)
        }

        HomeModule.REVIEW_INBOX -> {
            ReviewInboxCard(module, state, navigation, uncategorized, money)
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
            HomeDebtEntry(module, state, mobileSession, editors, navigation, open, month, money)
        }

        HomeModule.NET_WORTH -> {
            HomeNetWorthEntry(state, mobileSession, navigation, open, settings)
        }

        HomeModule.ACCOUNTS -> {
            AccountsSummaryCard(module, state, navigation, open, mobileSession.budgetCurrencyConverter(state), money)
        }

        HomeModule.RECENT_ACTIVITY -> {
            RecentActivityCard(module, state, navigation, transactions, money)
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
                month,
                accounts,
                settings,
                rememberTodayIsoDate(),
                state.privacyModeEnabled,
                editors::editGoal,
            )
        }
    }
}

/** What's left to budget, or for tracking budgets the month's result, with a link to the budget. */
@Composable
private fun BudgetSummaryCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    month: LiveBudgetMonthSummary?,
    money: @Composable (Long) -> Unit,
) {
    SectionCard(
        stringResource(module.title()),
        stringResource(module.detail()),
        stringResource(Res.string.sync_open_label),
        onClick = { navigation.selectTab(AppRoute.BUDGET) },
    ) {
        val (label, amount) = homeBudgetFigure(state.isTrackingBudget, month)
        ListRow(
            stringResource(label),
            trailingContent = { money(amount) },
            leading = RowLeading.None,
            options = ListRowOptions(showChevron = false),
        )
    }
}

/** A Home module that still needs setting up, with a button to set it up. */
@Composable
private fun HomeSetupCard(
    module: HomeModule,
    editors: PlanningEditors,
    navigation: AppNavigation,
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(TandemSpacing.medium), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Text(
                stringResource(module.title()),
                color = tandemPalette.text,
                fontSize = TandemTypography.body,
                fontWeight = FontWeight.SemiBold,
            )
            Text(stringResource(module.detail()), color = tandemPalette.muted, fontSize = TandemTypography.caption)
            SecondaryButton(stringResource(Res.string.home_set_up), Modifier.fillMaxWidth()) {
                if (module == HomeModule.SAVINGS_GOALS) editors.editGoal(null) else navigation.selectTab(module.setupRoute())
            }
        }
    }
}

/** The first few uncategorized transactions waiting for review. */
@Composable
private fun ReviewInboxCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    items: List<TransactionItem>,
    money: @Composable (Long) -> Unit,
) {
    SectionCard(
        stringResource(module.title()),
        pluralStringResource(Res.plurals.home_to_review, items.size, items.size),
        stringResource(Res.string.sync_review),
        onClick = { navigation.open(AppRoute.REVIEW_TRANSACTIONS) },
    ) {
        items.take(3).forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.payee,
                listOf(item.dateLabel, item.account).filter(String::isNotBlank).joinToString(" · "),
                leading = activityTransactionLeading(item),
                trailingContent = { money(item.amountMinorUnits) },
                onClick = {
                    openTransaction(state, navigation, item, isLive = true)
                },
            )
        }
    }
}

/** The latest few transactions, showing a split's lines rather than its parent, as Activity does. */
@Composable
private fun RecentActivityCard(
    module: HomeModule,
    state: AppState,
    navigation: AppNavigation,
    transactions: List<TransactionItem>,
    money: @Composable (Long) -> Unit,
) {
    SectionCard(
        stringResource(module.title()),
        null,
        stringResource(Res.string.section_see_all),
        onClick = { navigation.selectTab(AppRoute.ACTIVITY) },
    ) {
        transactions.asSequence().filterNot(TransactionItem::isSplitParent).take(4).forEachIndexed { index, item ->
            if (index > 0) DividerLine()
            ListRow(
                item.payee,
                item.dateLabel,
                trailingContent = {
                    money(item.amountMinorUnits)
                },
                onClick = { openTransaction(state, navigation, item, isLive = true) },
                leading =
                    RowLeading.Payee(
                        item.payee,
                        state.categoryIconFor(item),
                    ),
            )
        }
    }
}

/** Where a module's skippable setup lives when it isn't a sheet on Home. */
internal fun HomeModule.setupRoute(): AppRoute = if (this == HomeModule.DEBT_OVERVIEW) AppRoute.ACCOUNTS else AppRoute.BUDGET

/** The budget card's one figure: to budget for an envelope budget, or this month's savings for a tracking one. */
internal fun homeBudgetFigure(
    isTrackingBudget: Boolean,
    month: LiveBudgetMonthSummary?,
): Pair<StringResource, Long> =
    if (isTrackingBudget) {
        val figures = trackingMonthFigures(month?.groups.orEmpty())
        (if (figures.savedMinor < 0) Res.string.home_overspent else Res.string.home_saved) to figures.savedMinor
    } else {
        Res.string.budget_to_budget to (month?.toBudgetMinor ?: 0)
    }
