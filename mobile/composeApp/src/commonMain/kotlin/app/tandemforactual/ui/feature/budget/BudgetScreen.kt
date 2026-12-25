@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.PageAboveFloatingActions
import app.tandemforactual.ui.core.BUDGET_GROUP_ORDER_SCOPE
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.navigation.openTransaction
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.DragReorderState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.budgetReorderMovesFor
import app.tandemforactual.ui.core.session.budget.budgetReorderStatus
import app.tandemforactual.ui.core.session.budget.pendingBudgetMutationsFor
import app.tandemforactual.ui.core.session.budgetOrderForScreen
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetSheetRequest
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.LocalRouteLazyListState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.homeLayout
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.core.state.isCategoryPinned
import app.tandemforactual.ui.core.state.isTrackingBudget
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.core.state.startsDateGroup
import app.tandemforactual.ui.core.state.toggleBudgetSection
import app.tandemforactual.ui.core.ui.AutoAssignSheet
import app.tandemforactual.ui.core.ui.LiveUpcomingBillsCard
import app.tandemforactual.ui.core.ui.TransactionRow
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.CollapsibleSectionCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.templates.bottomBarOverlap
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.budget.components.BudgetGroupListContext
import app.tandemforactual.ui.feature.budget.components.BudgetGroupSection
import app.tandemforactual.ui.feature.budget.components.BudgetMonthEmptyCard
import app.tandemforactual.ui.feature.budget.components.BudgetMonthLoadingCard
import app.tandemforactual.ui.feature.budget.components.BudgetMonthSummaryCard
import app.tandemforactual.ui.feature.budget.components.BudgetMonthsToggle
import app.tandemforactual.ui.feature.budget.components.BudgetPinnedCategoriesSection
import app.tandemforactual.ui.feature.budget.components.BudgetReorderActions
import app.tandemforactual.ui.feature.budget.components.BudgetReorderState
import app.tandemforactual.ui.feature.budget.components.BudgetScreenDialogs
import app.tandemforactual.ui.feature.budget.components.BudgetScreenDock
import app.tandemforactual.ui.feature.budget.components.BudgetScreenSheets
import app.tandemforactual.ui.feature.budget.components.HoldSheetFigures
import app.tandemforactual.ui.feature.budget.components.MonthNoteSection
import app.tandemforactual.ui.feature.budget.components.TrackingMonthSummaryCard
import app.tandemforactual.ui.feature.budget.components.budgetCreateShown
import app.tandemforactual.ui.feature.budget.components.budgetGroupItems
import app.tandemforactual.ui.feature.budget.components.budgetMonthsTableItems
import app.tandemforactual.ui.feature.budget.components.budgetOverviewItems
import app.tandemforactual.ui.feature.budget.components.rememberActionDockScrolledAway
import app.tandemforactual.ui.feature.budget.components.rememberBudgetGroupSections
import app.tandemforactual.ui.feature.budget.components.rememberBudgetReorderState
import app.tandemforactual.ui.feature.budget.components.rememberBudgetScreenDialogs
import app.tandemforactual.ui.feature.budget.components.rememberHoldSheetState
import app.tandemforactual.ui.feature.budget.grid.GridKeypadHost
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_choose_a_budget
import app.tandemforactual.ui.generated.resources.budget_choose_budget
import app.tandemforactual.ui.generated.resources.budget_choose_plan_detail
import app.tandemforactual.ui.generated.resources.module_recent_activity
import app.tandemforactual.ui.generated.resources.module_recent_activity_detail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

private const val SUMMARY_SCROLL_MIN_ITEMS = 3
private const val SUMMARY_SCROLL_DELAY_MILLIS = MILLIS_PER_SECOND
private const val RECENT_ACTIVITY_ROWS = 3

@Composable
internal fun BudgetScreen(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    liveTransactions: List<TransactionItem>,
    liveSchedules: List<LiveScheduleSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    onSyncNow: () -> Unit,
    onGroupReorderModeChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dialogs = rememberBudgetScreenDialogs(state.selectedBudgetId, state.selectedMonthId)
    val isLiveBudget = state.selectedBudgetId.isNotBlank()
    if (!isLiveBudget) {
        ChooseBudgetPage(navigation)
        return
    }
    val reorder = rememberBudgetReorderState(state.selectedBudgetId, state.selectedMonthId)
    LaunchedEffect(reorder.selectedGroupOrderId) {
        onGroupReorderModeChange(reorder.selectedGroupOrderId != null)
    }
    val groups = rememberVisibleBudgetGroups(mobileSession, state.selectedBudgetId, liveBudgetMonth)
    val displayGroups = rememberOrderedGroups(state, mobileSession, groups, reorder.groupDrag)
    val readyToAssignMinor = liveBudgetMonth?.toBudgetMinor ?: 0
    val hold = rememberHoldSheetState(state.selectedBudgetId, state.selectedMonthId, readyToAssignMinor)
    val holdFigures = remember(liveBudgetMonth, readyToAssignMinor) { holdSheetFigures(liveBudgetMonth, readyToAssignMinor) }
    val context = rememberBudgetGroupListContext(state, navigation, mobileSession, reorder, groups, liveSchedules, scope)
    val month =
        remember(liveBudgetMonth, groups, displayGroups, holdFigures) {
            BudgetListMonth(liveBudgetMonth, groups, displayGroups, holdFigures)
        }
    val openHold = {
        mobileSession.feedback.clearBudgetActionMessage()
        hold.open(readyToAssignMinor)
    }
    BudgetScrollToSummaryEffect(state)
    BudgetSheetRequestEffect(state, dialogs, openHold)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val createShown = budgetCreateShown(isLiveBudget, reorder)
        val dockScrolledAway = rememberActionDockScrolledAway(LocalRouteLazyListState.current)
        PageAboveFloatingActions(createShown) {
            BudgetList(
                context = context,
                month = month,
                months = rememberBudgetMonthsView(state, mobileSession, liveBudgetMonth, maxWidth - TandemSpacing.screen * 2),
                liveTransactions = liveTransactions,
                liveSchedules = liveSchedules,
                onSyncNow = onSyncNow,
                onCopyLastMonth = { dialogs.showCopyLastMonth = true },
                onPlanTemplates = { dialogs.showTemplates = true },
                onOpenHold = openHold,
                onAutoAssign = { dialogs.showAutoAssign = true },
            )
        }
        val dockModifier = Modifier.align(Alignment.BottomEnd).padding(bottom = bottomBarOverlap())
        BudgetScreenDock(
            state,
            navigation,
            showCreateActions = createShown,
            actionDockScrolledAway = dockScrolledAway,
            modifier = dockModifier,
        ) {
            mobileSession.feedback.clearBudgetActionMessage()
            dialogs.openCreateCategoryGroup()
        }
    }
    BudgetScreenSheets(dialogs, hold, state, mobileSession, groups, displayGroups, holdFigures, isLiveBudget, state.isTrackingBudget, scope)
    AutoAssignSheet(dialogs.showAutoAssign, state, mobileSession, liveBudgetMonth) { dialogs.showAutoAssign = false }
}

@Composable
private fun ChooseBudgetPage(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.budget_choose_a_budget),
            stringResource(Res.string.budget_choose_plan_detail),
            actionLabel = stringResource(Res.string.budget_choose_budget),
            onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
        )
    }
}

private fun holdSheetFigures(
    liveBudgetMonth: LiveBudgetMonthSummary?,
    readyToAssignMinor: Long,
): HoldSheetFigures =
    HoldSheetFigures(
        readyToAssignMinor = readyToAssignMinor,
        assignmentPresentation = presentBudgetAssignment(readyToAssignMinor),
        heldForNextMonthMinor = liveBudgetMonth?.heldForNextMonthMinor?.coerceAtLeast(0) ?: 0L,
        heldPending = liveBudgetMonth?.heldForNextMonthPending == true,
        heldByHandMinor = liveBudgetMonth?.heldByHandMinor?.coerceAtLeast(0) ?: 0L,
        autoHeldMinor = liveBudgetMonth?.autoHeldMinor ?: 0L,
    )

private class BudgetListMonth(
    val liveBudgetMonth: LiveBudgetMonthSummary?,
    val groups: List<LiveCategoryGroupSummary>,
    val displayGroups: List<LiveCategoryGroupSummary>,
    val figures: HoldSheetFigures,
)

@Composable
private fun rememberBudgetGroupListContext(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    reorder: BudgetReorderState,
    groups: List<LiveCategoryGroupSummary>,
    liveSchedules: List<LiveScheduleSummary>,
    scope: CoroutineScope,
): BudgetGroupListContext {
    val actions =
        remember(state, mobileSession, scope, groups, reorder) {
            BudgetReorderActions(state, mobileSession, scope, groups, reorder)
        }
    val today = rememberTodayIsoDate()
    val billsDue = remember(liveSchedules, today) { billsStillDue(liveSchedules, today) }
    val isTrackingBudget = state.isTrackingBudget
    val compact = state.homeLayout == "Compact"
    return remember(state, navigation, mobileSession, reorder, actions, isTrackingBudget, compact, billsDue) {
        BudgetGroupListContext(
            state = state,
            navigation = navigation,
            mobileSession = mobileSession,
            reorder = reorder,
            actions = actions,
            isLiveBudget = true,
            isTrackingBudget = isTrackingBudget,
            compact = compact,
            billsDue = billsDue,
        )
    }
}

@Composable
private fun rememberVisibleBudgetGroups(
    mobileSession: TandemMobileSession,
    budgetId: String,
    liveBudgetMonth: LiveBudgetMonthSummary?,
): List<LiveCategoryGroupSummary> {
    val pendingDeletedGroupIds =
        mobileSession
            .budgetQueue
            .pendingBudgetMutationsFor(budgetId)
            .filter { it.kind == BudgetReorderKind.DELETE_CATEGORY_GROUP }
            .mapTo(mutableSetOf()) { it.itemId }
    return remember(liveBudgetMonth, pendingDeletedGroupIds) {
        liveBudgetMonth?.groups.orEmpty().filterNot { it.id in pendingDeletedGroupIds }
    }
}

@Composable
private fun rememberOrderedGroups(
    state: AppState,
    mobileSession: TandemMobileSession,
    groups: List<LiveCategoryGroupSummary>,
    groupDrag: DragReorderState,
): List<LiveCategoryGroupSummary> {
    val queuedGroupMoves = mobileSession.budgetQueue.budgetReorderMovesFor(state.selectedBudgetId, BUDGET_GROUP_ORDER_SCOPE)
    val groupReorderStatus = mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, BUDGET_GROUP_ORDER_SCOPE)
    val queuedGroupOrder =
        budgetOrderForScreen(
            groups.map { it.id },
            groupReorderStatus,
            queuedGroupMoves,
        )
    val orderedGroupIds = groupDrag.currentOrder(queuedGroupOrder)
    return remember(groups, orderedGroupIds) {
        val groupsById = groups.associateBy { it.id }
        orderedGroupIds.mapNotNull(groupsById::get) + groups.filterNot { it.id in orderedGroupIds }
    }
}

@Composable
private fun BudgetScrollToSummaryEffect(state: AppState) {
    val routeListState = LocalRouteLazyListState.current
    LaunchedEffect(state.budgetScrollToSummaryRequested, routeListState) {
        val listState = routeListState ?: return@LaunchedEffect
        if (state.budgetScrollToSummaryRequested) {
            snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > SUMMARY_SCROLL_MIN_ITEMS }
            delay(SUMMARY_SCROLL_DELAY_MILLIS)
            listState.animateScrollToItem(2)
            state.budgetScrollToSummaryRequested = false
        }
    }
}

@Composable
private fun BudgetSheetRequestEffect(
    state: AppState,
    dialogs: BudgetScreenDialogs,
    openHold: () -> Unit,
) {
    LaunchedEffect(state.budgetSheetRequest) {
        val request = state.budgetSheetRequest ?: return@LaunchedEffect
        state.budgetSheetRequest = null
        when (request) {
            BudgetSheetRequest.AUTO_ASSIGN -> dialogs.showAutoAssign = true
            BudgetSheetRequest.COPY_LAST_MONTH -> dialogs.showCopyLastMonth = true
            BudgetSheetRequest.HOLD -> openHold()
            BudgetSheetRequest.TEMPLATES -> dialogs.showTemplates = true
        }
    }
}

@Composable
private fun BudgetList(
    context: BudgetGroupListContext,
    month: BudgetListMonth,
    months: BudgetMonthsView,
    liveTransactions: List<TransactionItem>,
    liveSchedules: List<LiveScheduleSummary>,
    onSyncNow: () -> Unit,
    onCopyLastMonth: () -> Unit,
    onPlanTemplates: () -> Unit,
    onOpenHold: () -> Unit,
    onAutoAssign: () -> Unit,
) {
    GridKeypadHost(months.grid) {
        BudgetListBody(
            context,
            month,
            months,
            liveTransactions,
            liveSchedules,
            onSyncNow,
            onCopyLastMonth,
            onPlanTemplates,
            onOpenHold,
            onAutoAssign,
        )
    }
}

@Composable
private fun BudgetListBody(
    context: BudgetGroupListContext,
    month: BudgetListMonth,
    months: BudgetMonthsView,
    liveTransactions: List<TransactionItem>,
    liveSchedules: List<LiveScheduleSummary>,
    onSyncNow: () -> Unit,
    onCopyLastMonth: () -> Unit,
    onPlanTemplates: () -> Unit,
    onOpenHold: () -> Unit,
    onAutoAssign: () -> Unit,
) {
    val state = context.state
    val mobileSession = context.mobileSession
    val isLiveBudget = context.isLiveBudget
    val liveBudgetMonth = month.liveBudgetMonth
    val sectionSpacing = if (context.compact) 10.dp else 16.dp
    val sections = rememberBudgetGroupSections(month.displayGroups, context)
    val pinnedCategories =
        remember(month.groups, state.pinnedCategoryIds) {
            month.groups.flatMap { group ->
                group.categories.filter { state.isCategoryPinned(it.id) }.map { group to it }
            }
        }
    val recentTransactions = remember(liveTransactions) { liveTransactions.filterNot(TransactionItem::isSplitParent) }
    PageLazyColumn(
        verticalSpacing = sectionSpacing,
        horizontalPadding = if (context.compact) 16.dp else 20.dp,
        isRefreshing = isLiveBudget && mobileSession.isSyncing,
        onRefresh = onSyncNow.takeIf { isLiveBudget },
        contentWidth = if (months.sideBySide) BudgetMonthsMaxWidth else TandemLayout.readableContentWidth,
    ) {
        budgetOverviewItems(
            state,
            context.navigation,
            mobileSession,
            isLiveBudget,
            liveBudgetMonth,
            mobileSession.budgetQueue.budgetReorderStatus(state.selectedBudgetId, BUDGET_GROUP_ORDER_SCOPE),
            onCopyLastMonth,
            onPlanTemplates,
        )
        val budgetMonthMissing = !mobileSession.isLoadingSelectedBudgetMonth && mobileSession.selectedBudgetMonthRecord == null
        if (isLiveBudget && liveBudgetMonth == null && budgetMonthMissing) {
            item(key = "budget-month-empty") { BudgetMonthEmptyCard() }
        } else if (isLiveBudget && liveBudgetMonth == null) {
            item(key = "budget-month-loading") { BudgetMonthLoadingCard(state.selectedMonth) }
        } else {
            budgetMonthItems(context, month, months, pinnedCategories, sections, sectionSpacing, onOpenHold, onAutoAssign)
        }
        budgetActivityItems(context, liveSchedules, recentTransactions)
    }
}

private fun LazyListScope.budgetMonthItems(
    context: BudgetGroupListContext,
    month: BudgetListMonth,
    months: BudgetMonthsView,
    pinnedCategories: List<Pair<LiveCategoryGroupSummary, LiveCategorySummary>>,
    sections: List<BudgetGroupSection>,
    sectionSpacing: Dp,
    onOpenHold: () -> Unit,
    onAutoAssign: () -> Unit,
) {
    val state = context.state
    if (context.isTrackingBudget) {
        val summaryKey = "live:${state.selectedBudgetId}:tracking-summary:${state.selectedMonthId}"
        item(key = summaryKey) {
            TrackingMonthSummaryCard(
                state,
                summaryKey,
                month.groups,
                context.billsDue,
                month.liveBudgetMonth,
                sectionSpacing,
            )
        }
    } else {
        val summaryKey = "live:${state.selectedBudgetId}:summary:${state.selectedMonthId}"
        item(key = summaryKey) {
            BudgetMonthSummaryCard(
                state = state,
                summaryKey = summaryKey,
                groups = month.groups,
                holdFigures = month.figures,
                isLiveBudget = context.isLiveBudget,
                billsDue = context.billsDue,
                totalBalanceMinor = month.liveBudgetMonth?.totalBalanceMinor,
                sectionSpacing = sectionSpacing,
                onOpenHold = onOpenHold,
                onAutoAssign = onAutoAssign,
            )
        }
    }
    if (context.isLiveBudget) {
        item(key = "budget-month-note:${state.selectedMonthId}") { MonthNoteSection(state, context.mobileSession) }
    }
    if (pinnedCategories.isNotEmpty()) {
        val pinnedSectionKey = "live:${state.selectedBudgetId}:pinned"
        val pinnedExpanded = !state.isBudgetSectionCollapsed(pinnedSectionKey)
        item(key = "$pinnedSectionKey:section") {
            BudgetPinnedCategoriesSection(state, context.navigation, pinnedCategories, pinnedSectionKey, pinnedExpanded, sectionSpacing)
        }
    }
    if (months.available) item(key = "budget-months-toggle") { BudgetMonthsToggle(months, state) }
    if (months.sideBySide) {
        budgetMonthsTableItems(context, months, month.displayGroups)
    } else {
        sections.forEach { section ->
            budgetGroupItems(section, month.displayGroups, context, sectionSpacing)
        }
    }
}

private fun LazyListScope.budgetActivityItems(
    context: BudgetGroupListContext,
    liveSchedules: List<LiveScheduleSummary>,
    recentTransactions: List<TransactionItem>,
) {
    val state = context.state
    val navigation = context.navigation
    if (context.isLiveBudget && liveSchedules.isNotEmpty()) {
        item(key = "actual-upcoming-schedules") {
            LiveUpcomingBillsCard(state, context.mobileSession, navigation, liveSchedules)
        }
    }
    if (recentTransactions.isNotEmpty()) {
        val recentSectionKey = "live:${state.selectedBudgetId}:recent-activity"
        val recentExpanded = !state.isBudgetSectionCollapsed(recentSectionKey)
        item(key = "$recentSectionKey:section") {
            CollapsibleSectionCard(
                stringResource(Res.string.module_recent_activity),
                stringResource(Res.string.module_recent_activity_detail),
                expanded = recentExpanded,
                onToggleExpanded = { state.toggleBudgetSection(recentSectionKey) },
            ) {
                val shown = recentTransactions.take(RECENT_ACTIVITY_ROWS)
                shown.forEachIndexed { index, transaction ->
                    if (index > 0) DividerLine()
                    TransactionRow(transaction, state.privacyModeEnabled, showDateHeader = shown.startsDateGroup(index)) {
                        openTransaction(
                            state,
                            navigation,
                            transaction,
                            isLive = true,
                        )
                    }
                }
            }
        }
    }
}
