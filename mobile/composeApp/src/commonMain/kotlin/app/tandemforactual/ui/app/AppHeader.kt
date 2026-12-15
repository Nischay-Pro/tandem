@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.ADD_ACCOUNTS_ACTION
import app.tandemforactual.ui.core.LINKED_BANKS_ACCOUNTS_ACTION
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LocalInterfaceMode
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.isBeta
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.buttons.TandemBackButton
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalCloseButton
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.inputs.tandemPressable
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.badge_beta
import app.tandemforactual.ui.generated.resources.header_account
import app.tandemforactual.ui.generated.resources.header_actual_budgets
import app.tandemforactual.ui.generated.resources.header_add_period
import app.tandemforactual.ui.generated.resources.header_add_shared_bill
import app.tandemforactual.ui.generated.resources.header_add_transaction
import app.tandemforactual.ui.generated.resources.header_category
import app.tandemforactual.ui.generated.resources.header_category_group
import app.tandemforactual.ui.generated.resources.header_choose_a_budget
import app.tandemforactual.ui.generated.resources.header_choose_budget
import app.tandemforactual.ui.generated.resources.header_close_account_search
import app.tandemforactual.ui.generated.resources.header_connect_to_actual
import app.tandemforactual.ui.generated.resources.header_menu
import app.tandemforactual.ui.generated.resources.header_new_report
import app.tandemforactual.ui.generated.resources.header_offline_copy
import app.tandemforactual.ui.generated.resources.header_refresh_budgets
import app.tandemforactual.ui.generated.resources.header_search_accounts
import app.tandemforactual.ui.generated.resources.header_sync_settings
import app.tandemforactual.ui.generated.resources.route_account_options
import app.tandemforactual.ui.generated.resources.route_manage_payees
import app.tandemforactual.ui.generated.resources.route_residence_period
import app.tandemforactual.ui.generated.resources.route_transfer_to
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Menu
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AppHeader(
    route: AppRoute,
    state: AppState,
    showBack: Boolean,
    onBack: () -> Unit,
    onSync: () -> Unit,
    syncStatus: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    onBudget: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
    actualConnected: Boolean,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    activitySelectionTotalMinor: Long?,
    conflictTitle: String?,
    compactHeight: Boolean = false,
    onAddTransaction: (() -> Unit)? = null,
    addTransactionEnabled: Boolean = true,
    syncCaption: String? = null,
    onRefreshBudgets: (() -> Unit)? = null,
    refreshingBudgets: Boolean = false,
    onOpenMenu: (() -> Unit)? = null,
) {
    val headerFontScale = LocalDensity.current.fontScale
    val budgetHeaderSlotHeight = maxOf(88.dp, 88.dp * headerFontScale)
    val headerMinHeight =
        if (route == AppRoute.BUDGET || route == AppRoute.BUDGET_CHOOSER) {
            if (compactHeight && headerFontScale < 1.5f) 64.dp else budgetHeaderSlotHeight
        } else {
            64.dp
        }
    val headerTitle = appHeaderTitle(route, state, liveAccounts, liveBudgetMonth, activitySelectionTotalMinor)
    if (route == AppRoute.BUDGET) {
        val groupSectionKeys =
            liveBudgetMonth?.groups.orEmpty().map { "live:${state.selectedBudgetId}:group:${it.id}" }
        BudgetAppHeader(
            route,
            state,
            headerTitle,
            headerMinHeight,
            syncStatus,
            pendingWriteStatuses,
            onSync,
            onBudget,
            syncCaption,
            onAddTransaction,
            addTransactionEnabled,
            onOpenMenu,
            groupSectionKeys,
        )
    } else {
        StandardAppHeader(
            route,
            state,
            headerTitle,
            headerMinHeight,
            showBack,
            onBack,
            onOpenMenu,
            onBudget,
        ) {
            AppHeaderActions(
                route,
                state,
                syncStatus,
                pendingWriteStatuses,
                onSync,
                onBack,
                onBudget,
                onOpenRoute,
                actualConnected,
                onRefreshBudgets,
                refreshingBudgets,
            )
        }
    }
}

/** Header row for every route other than Budget: back and menu buttons, title, and route actions. */
@Composable
private fun StandardAppHeader(
    route: AppRoute,
    state: AppState,
    headerTitle: String,
    headerMinHeight: Dp,
    showBack: Boolean,
    onBack: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    onBudget: () -> Unit,
    actions: @Composable () -> Unit,
) {
    if (route == AppRoute.HOME) {
        HomeAppHeader(headerTitle, headerMinHeight, onOpenMenu, onBudget, actions)
        return
    }
    val palette = tandemPalette
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = headerMinHeight)
                .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack && !route.isTransactionForm()) {
            TandemBackButton(onClick = onBack)
            Spacer(Modifier.width(6.dp))
        }
        val mode = LocalInterfaceMode.current
        HeaderMenuButton(route, mode, onOpenMenu)
        Box(Modifier.weight(1f).padding(end = TandemSpacing.small), contentAlignment = Alignment.CenterStart) {
            if (headerTitle.isNotBlank()) {
                HeaderTitle(headerTitle, choosesBudget = false, route.isBeta(), onBudget)
            }
        }
        actions()
    }
}

/** The header title grows with the text size only up to [HEADER_TITLE_MAX_FONT_SCALE], so it keeps room beside the buttons. */
@Composable
internal fun headerTitleSize(): TextUnit {
    val fontScale = LocalDensity.current.fontScale
    val cap = if (fontScale > HEADER_TITLE_MAX_FONT_SCALE) HEADER_TITLE_MAX_FONT_SCALE / fontScale else 1f
    return TandemTypography.periodTitle * cap
}

private const val HEADER_TITLE_MAX_FONT_SCALE = 1.5f

/** The route's title; when it names the budget it opens the budget picker, with a chevron that says so. */
@Composable
internal fun HeaderTitle(
    title: String,
    choosesBudget: Boolean,
    beta: Boolean,
    onBudget: () -> Unit,
) {
    val palette = tandemPalette
    val interactions = remember { MutableInteractionSource() }
    Row(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .tandemPressable(interactions)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                enabled = choosesBudget,
                role = Role.Button,
                onClickLabel = stringResource(Res.string.header_choose_budget),
                onClick = onBudget,
            ).padding(end = if (choosesBudget) TandemSpacing.extraSmall else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
            Row(
                Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    color = palette.text,
                    fontSize = headerTitleSize(),
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = tandemAlloFamily(),
                )
                if (beta) Badge(stringResource(Res.string.badge_beta))
            }
            if (choosesBudget) {
                Icon(
                    Lucide.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.padding(top = TandemSpacing.xxSmall).size(TandemIconSize.medium),
                    tint = palette.muted,
                )
            }
        }
    }
}

/** Menu button shown on tab routes when a menu handler is provided. */
@Composable
internal fun HeaderMenuButton(
    route: AppRoute,
    mode: InterfaceMode,
    onOpenMenu: (() -> Unit)?,
) {
    if (onOpenMenu != null && route.isTab(mode)) {
        TandemIconButton(Lucide.Menu, stringResource(Res.string.header_menu), containerColor = tandemPalette.surface, onClick = onOpenMenu)
        Spacer(Modifier.width(TandemSpacing.medium))
    }
}

@Composable
private fun appHeaderTitle(
    route: AppRoute,
    state: AppState,
    liveAccounts: List<LiveAccountSummary>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    activitySelectionTotalMinor: Long?,
): String =
    when (route) {
        AppRoute.NEW_TRANSACTION -> {
            stringResource(Res.string.header_add_transaction)
        }

        AppRoute.HOME, AppRoute.BUDGET -> {
            state.selectedBudget.ifBlank { stringResource(Res.string.header_choose_a_budget) }
        }

        AppRoute.CATEGORY_GROUP, AppRoute.CATEGORY_DETAIL -> {
            categoryHeaderTitle(route, state, liveBudgetMonth)
        }

        AppRoute.ACCOUNT_DETAIL -> {
            liveAccounts.firstOrNull { it.id == state.selectedAccountId }?.name ?: stringResource(Res.string.header_account)
        }

        AppRoute.TRANSACTION_DETAIL -> {
            state.transactionPayee.ifBlank { stringResource(route.title) }
        }

        AppRoute.CHOOSE_PAYEE -> {
            stringResource(choosePayeeTitle(state))
        }

        AppRoute.ACTIVITY,
        AppRoute.ACTIVITY_SEARCH,
        -> {
            activitySelectionTotalMinor?.let(state::maskedCurrency) ?: stringResource(route.title)
        }

        AppRoute.REPORT_DETAIL, AppRoute.CUSTOM_REPORT, AppRoute.RESIDENCE_PERIOD, AppRoute.SHARED_BILL_EDIT -> {
            editorHeaderTitle(route, state)
        }

        else -> {
            stringResource(route.title)
        }
    }

/** The payee picker's title: Transfer to while it picks a transfer's destination account. */
internal fun choosePayeeTitle(state: AppState): StringResource =
    if (state.selectedBudgetId.isNotBlank() && state.transactionType == TRANSFER) {
        Res.string.route_transfer_to
    } else {
        AppRoute.CHOOSE_PAYEE.title
    }

@Composable
private fun categoryHeaderTitle(
    route: AppRoute,
    state: AppState,
    liveBudgetMonth: LiveBudgetMonthSummary?,
): String {
    val headerCategoryGroups = liveBudgetMonth?.groups.orEmpty()
    return if (route == AppRoute.CATEGORY_GROUP) {
        val headerGroup =
            headerCategoryGroups.firstOrNull { it.id == state.selectedCategoryGroupId }
                ?: headerCategoryGroups.firstOrNull()
        headerGroup?.name ?: stringResource(Res.string.header_category_group)
    } else {
        headerCategoryGroups
            .asSequence()
            .flatMap { it.categories.asSequence() }
            .firstOrNull { it.id == state.selectedCategoryId }
            ?.name ?: stringResource(Res.string.header_category)
    }
}

@Composable
private fun editorHeaderTitle(
    route: AppRoute,
    state: AppState,
): String =
    when (route) {
        AppRoute.REPORT_DETAIL -> {
            ReportKind.entries
                .firstOrNull { it.name == state.selectedReportKindName }
                ?.title
                .let { stringResource(it ?: route.title) }
        }

        AppRoute.CUSTOM_REPORT -> {
            state.selectedCustomReportName.ifBlank { stringResource(Res.string.header_new_report) }
        }

        AppRoute.RESIDENCE_PERIOD -> {
            stringResource(
                if (state.selectedJurisdictionPeriodId.isBlank()) Res.string.header_add_period else Res.string.route_residence_period,
            )
        }

        else -> {
            stringResource(if (state.selectedSharedBillId.isBlank()) Res.string.header_add_shared_bill else route.title)
        }
    }

/** Route-specific actions at the end of the standard header row. */
@Composable
private fun AppHeaderActions(
    route: AppRoute,
    state: AppState,
    syncStatus: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    onSync: () -> Unit,
    onBack: () -> Unit,
    onBudget: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
    actualConnected: Boolean,
    onRefreshBudgets: (() -> Unit)?,
    refreshingBudgets: Boolean,
) {
    val palette = tandemPalette
    when (route) {
        AppRoute.CHOOSE_PAYEE -> {
            if (state.selectedBudgetId.isNotBlank() && state.transactionType != TRANSFER) {
                TandemIconButton(
                    Lucide.Store,
                    stringResource(Res.string.route_manage_payees),
                    onClick = { onOpenRoute(AppRoute.MANAGE_PAYEES) },
                )
            }
        }

        AppRoute.ACCOUNTS -> {
            AccountsHeaderActions(route, state, onBudget, onOpenRoute)
        }

        AppRoute.SWITCH_BUDGET -> {
            if (onRefreshBudgets != null) {
                TandemIconButton(
                    Lucide.RefreshCw,
                    stringResource(Res.string.header_refresh_budgets),
                    loading = refreshingBudgets,
                    onClick = onRefreshBudgets,
                )
            }
        }

        AppRoute.SYNC_CENTER -> {
            TandemIconButton(
                Lucide.Settings,
                stringResource(Res.string.header_sync_settings),
                onClick = { onOpenRoute(AppRoute.SYNC_PREFERENCES) },
            )
        }

        AppRoute.BUDGET_CHOOSER -> {
            Text(
                stringResource(
                    when {
                        actualConnected -> Res.string.header_actual_budgets
                        state.selectedBudgetId.isNotBlank() -> Res.string.header_offline_copy
                        else -> Res.string.header_connect_to_actual
                    },
                ),
                color = palette.muted,
                fontSize = TandemTypography.micro,
                fontWeight = FontWeight.Bold,
            )
        }

        else -> {
            DefaultHeaderActions(route, state, syncStatus, pendingWriteStatuses, onSync, onBack)
        }
    }
}

@Composable
private fun DefaultHeaderActions(
    route: AppRoute,
    state: AppState,
    syncStatus: MainCloudStatus,
    pendingWriteStatuses: Collection<String>,
    onSync: () -> Unit,
    onBack: () -> Unit,
) {
    if (route == AppRoute.HOME) {
        AdvancedModeSwitch(state)
        Spacer(Modifier.width(TandemSpacing.small))
    }
    if (route.isTab(state.interfaceMode)) MainCloudStatusButton(syncStatus, pendingWriteStatuses, onSync)
    if (route.isTransactionForm()) TandemModalCloseButton(onClick = onBack)
}

/** Search toggle and overflow menu on the accounts header. */
@Composable
private fun AccountsHeaderActions(
    route: AppRoute,
    state: AppState,
    onBudget: () -> Unit,
    onOpenRoute: (AppRoute) -> Unit,
) {
    var headerMenuExpanded by rememberSaveable(route) { mutableStateOf(false) }
    TandemIconButton(
        if (state.accountsSearchExpanded) Lucide.X else Lucide.Search,
        stringResource(if (state.accountsSearchExpanded) Res.string.header_close_account_search else Res.string.header_search_accounts),
        onClick = { state.accountsSearchExpanded = !state.accountsSearchExpanded },
    )
    Box {
        TandemIconButton(
            Lucide.EllipsisVertical,
            stringResource(Res.string.route_account_options),
            onClick = { headerMenuExpanded = true },
        )
        AccountHeaderMenu(
            expanded = headerMenuExpanded,
            onDismiss = { headerMenuExpanded = false },
            onAddAccount = {
                headerMenuExpanded = false
                state.accountsRequestedAction = ADD_ACCOUNTS_ACTION
            },
            onManageBanks = {
                headerMenuExpanded = false
                state.accountsRequestedAction = LINKED_BANKS_ACCOUNTS_ACTION
            },
            onSwitchBudget = {
                headerMenuExpanded = false
                onBudget()
            },
            onOpenSync = {
                headerMenuExpanded = false
                onOpenRoute(AppRoute.SYNC_CENTER)
            },
            activeSort = state.accountsActiveSort,
            onSort = { sort ->
                headerMenuExpanded = false
                state.accountsRequestedAction = sort?.let { "sort:${it.name}" } ?: "sort:custom"
            },
        )
    }
}
