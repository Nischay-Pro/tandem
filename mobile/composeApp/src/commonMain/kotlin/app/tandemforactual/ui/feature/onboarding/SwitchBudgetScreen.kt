@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.SavedServer
import app.tandemforactual.ui.core.session.SwitchQuestion
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.beginAddingServer
import app.tandemforactual.ui.core.session.clearServerSwitchError
import app.tandemforactual.ui.core.session.mayShowBudget
import app.tandemforactual.ui.core.session.savedServerBudgetIds
import app.tandemforactual.ui.core.session.switchToSavedServer
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.budgetChoicesForSelection
import app.tandemforactual.ui.core.state.cachedBudgetsWithLocalSnapshots
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_sign_out
import app.tandemforactual.ui.generated.resources.setup_budgets
import app.tandemforactual.ui.generated.resources.setup_connect_this_device_to_your
import app.tandemforactual.ui.generated.resources.setup_get_started
import app.tandemforactual.ui.generated.resources.setup_loading_budgets
import app.tandemforactual.ui.generated.resources.setup_no_budgets_available
import app.tandemforactual.ui.generated.resources.setup_sign_in_to_this_server
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.switch_budget_add_server
import app.tandemforactual.ui.generated.resources.switch_budget_add_server_detail
import app.tandemforactual.ui.generated.resources.switch_budget_current_server
import app.tandemforactual.ui.generated.resources.switch_budget_only_here
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SwitchBudgetScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRefreshBudgets: () -> Unit,
    onPrepareBudgetUnlock: (BudgetCatalogItem) -> Unit,
    onOpenSelectedBudget: (BudgetCatalogItem) -> Unit,
) {
    val cachedBudgets by mobileSession.cachedBudgetsState.collectAsState()
    val cachedCatalog =
        remember(state.cachedBudgetCatalogJson, cachedBudgets) {
            cachedBudgetsWithLocalSnapshots(decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson), cachedBudgets)
        }
    val savedServerBudgets = mobileSession.savedServerBudgetIds()
    val budgets =
        budgetChoicesForSelection(mobileSession.budgets, cachedCatalog, mobileSession.budgetCatalogLoaded)
            .filterNot { it.budgetId in savedServerBudgets }
    val vaultAvailable = LocalEncryptedBudgetVault.current != null
    val scope = rememberCoroutineScope()
    val serverBudgets = rememberServerBudgetOpener(mobileSession, scope, vaultAvailable, onPrepareBudgetUnlock, onOpenSelectedBudget)
    val states = rememberBudgetRowStates(mobileSession, budgets + mobileSession.savedServers.flatMap { it.budgets })
    val refusal = remember { mutableStateOf<BudgetCatalogItem?>(null) }
    val openOrRefuse: (BudgetCatalogItem, () -> Unit) -> Unit = { budget, open ->
        if (states.cannotOpen(budget)) refusal.value = budget else open()
    }
    val openHere: (BudgetCatalogItem) -> Unit = { budget ->
        openOrRefuse(budget) {
            val current = budget.budgetId == state.selectedBudgetId
            val unlocks = unlocksFirst(budget, current && state.encryptedPassword.isNotBlank(), vaultAvailable)
            if (unlocks) onPrepareBudgetUnlock(budget) else onOpenSelectedBudget(budget)
        }
    }
    val openOnServer: (SavedServer, BudgetCatalogItem) -> Unit = { server, budget ->
        openOrRefuse(budget) { serverBudgets.open(server, budget) }
    }
    LaunchedEffect(Unit) {
        mobileSession.clearServerSwitchError()
        if (mobileSession.isAuthenticated) onRefreshBudgets()
    }
    SwitchRefusals(mobileSession, budgets, refusal, openHere)
    PageColumn {
        SwitchBudgetNotices(state, mobileSession, serverBudgets)
        if (budgets.isEmpty()) {
            NoBudgets(mobileSession, navigation, onRefreshBudgets) {
                NewBudgetOption(state, mobileSession, scope, onOpenSelectedBudget)
            }
            SavedServerSections(mobileSession, states, serverBudgets.opening, openOnServer)
            AddServerCard(state, mobileSession, navigation)
            return@PageColumn
        }
        BudgetListError(mobileSession, onRefreshBudgets)
        SignedInServerBudgets(state, mobileSession, navigation, budgets, states, openHere)
        SavedServerSections(mobileSession, states, serverBudgets.opening, openOnServer)
        when {
            !mobileSession.isAuthenticated -> ConnectToActualCard(navigation)
            !state.readOnlyMode -> NewBudgetCard(mobileSession, scope, onOpenSelectedBudget)
        }
        AddServerCard(state, mobileSession, navigation)
    }
}

/** Why the server's list couldn't be read, above the budgets, where it shows as the page opens. */
@Composable
private fun BudgetListError(
    mobileSession: TandemMobileSession,
    onRefreshBudgets: () -> Unit,
) {
    val error = mobileSession.budgetError ?: return
    InlineMessage(
        error.resolve(),
        InlineMessageKind.ERROR,
        actionLabel =
            stringResource(Res.string.setup_try_again).takeIf { mobileSession.isAuthenticated && !mobileSession.isLoadingBudgets },
        onAction = onRefreshBudgets,
    )
}

/** The signed-in server's budgets, then those saved here that it doesn't have. */
@Composable
private fun SignedInServerBudgets(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    budgets: List<BudgetCatalogItem>,
    states: BudgetRowStates,
    onOpen: (BudgetCatalogItem) -> Unit,
) {
    KeptChangesNotice(rememberBudgetsKeepingChanges(mobileSession))
    val onServer = mobileSession.budgets.mapTo(mutableSetOf()) { it.budgetId }
    // Until the server has answered, which budgets it has isn't known.
    val listed = mobileSession.isAuthenticated && mobileSession.budgetCatalogLoaded
    val (shown, onlyHere) = budgets.partition { !listed || it.budgetId in onServer }
    if (shown.isNotEmpty()) {
        SectionCard(
            signedInServerTitle(mobileSession),
            stringResource(Res.string.switch_budget_current_server).takeIf { mobileSession.savedServers.isNotEmpty() },
        ) {
            BudgetRows(shown, state.selectedBudgetId, states, onOpen)
            if (mobileSession.isAuthenticated) {
                DividerLine()
                LeaveServerRow(stringResource(Res.string.server_sign_out), busy = false) { navigation.open(AppRoute.SERVER_DEVICE) }
            }
        }
    }
    if (onlyHere.isNotEmpty()) {
        SectionCard(stringResource(Res.string.switch_budget_only_here)) { BudgetRows(onlyHere, state.selectedBudgetId, states, onOpen) }
    }
}

@Composable
private fun BudgetRows(
    budgets: List<BudgetCatalogItem>,
    currentId: String,
    states: BudgetRowStates,
    onOpen: (BudgetCatalogItem) -> Unit,
) {
    budgets.forEachIndexed { index, budget ->
        if (index > 0) DividerLine()
        BudgetRow(budget, states, current = budget.budgetId == currentId) { onOpen(budget) }
    }
}

/** Whether [budget] asks for its password on a page of its own first, as it does where nothing here can keep it locked. */
private fun unlocksFirst(
    budget: BudgetCatalogItem,
    unlocked: Boolean,
    vaultAvailable: Boolean,
): Boolean = budget.isEncrypted && !vaultAvailable && !unlocked

/** Loading, or why there are no budgets to choose, with a way to try again or connect, or to start one. */
@Composable
private fun NoBudgets(
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onRefreshBudgets: () -> Unit,
    newBudget: @Composable () -> Unit,
) {
    if (mobileSession.isLoadingBudgets) {
        BodyText(stringResource(Res.string.setup_loading_budgets))
        return
    }
    if (!mobileSession.isAuthenticated) {
        mobileSession.budgetError?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
        ConnectToActualCard(navigation)
        return
    }
    EmptyStateCard(
        stringResource(Res.string.setup_no_budgets_available),
        mobileSession.budgetError?.resolve() ?: stringResource(Res.string.setup_sign_in_to_this_server),
        actionLabel = stringResource(Res.string.setup_try_again),
        onAction = onRefreshBudgets,
    )
    newBudget()
}

@Composable
private fun ConnectToActualCard(navigation: AppNavigation) {
    SurfaceCard {
        ListRow(
            stringResource(Res.string.setup_get_started),
            stringResource(Res.string.setup_connect_this_device_to_your),
            leading = RowLeading.Icon(Lucide.Link),
            onClick = { navigation.open(AppRoute.SERVER_ADDRESS) },
        )
    }
}

@Composable
private fun signedInServerTitle(mobileSession: TandemMobileSession): String {
    val server = mobileSession.apiClient.currentServerUrl?.takeIf { mobileSession.isAuthenticated }
    return server?.let(::serverAddressHost) ?: stringResource(Res.string.setup_budgets)
}

/** Signs in to another server without signing out of this one. */
@Composable
private fun AddServerCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    if (!mobileSession.isAuthenticated) return
    val scope = rememberCoroutineScope()
    SurfaceCard {
        ListRow(
            stringResource(Res.string.switch_budget_add_server),
            stringResource(Res.string.switch_budget_add_server_detail),
            leading = RowLeading.Icon(Lucide.Server),
            onClick = {
                scope.launch {
                    mobileSession.beginAddingServer()
                    changeServerAddress(state, "")
                    navigation.open(AppRoute.SERVER_ADDRESS)
                }
            },
        )
    }
}

/** Switches to a saved server, then opens the budget chosen there the way one on this server opens. */
private class ServerBudgetOpener(
    private val mobileSession: TandemMobileSession,
    private val scope: CoroutineScope,
    private val wanted: MutableState<BudgetCatalogItem?>,
    private val onOpen: (BudgetCatalogItem) -> Unit,
) {
    /** The budget being opened while its server signs in. */
    val opening: String? get() = wanted.value?.budgetId?.takeIf { mobileSession.isSwitchingServer }

    fun open(
        server: SavedServer,
        budget: BudgetCatalogItem,
        approved: Set<String> = emptySet(),
    ) {
        wanted.value = budget
        scope.launch {
            if (mobileSession.switchToSavedServer(server, approved) && mobileSession.mayShowBudget(budget.budgetId)) onOpen(budget)
        }
    }

    fun goOn(question: SwitchQuestion) {
        mobileSession.clearServerSwitchError()
        wanted.value?.let { open(question.server, it, question.atRisk.budgetIds) }
    }
}

@Composable
private fun rememberServerBudgetOpener(
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    vaultAvailable: Boolean,
    onPrepareBudgetUnlock: (BudgetCatalogItem) -> Unit,
    onOpenSelectedBudget: (BudgetCatalogItem) -> Unit,
): ServerBudgetOpener {
    val wanted = remember { mutableStateOf<BudgetCatalogItem?>(null) }
    return ServerBudgetOpener(mobileSession, scope, wanted) { budget ->
        if (unlocksFirst(budget, unlocked = false, vaultAvailable)) {
            onPrepareBudgetUnlock(budget)
        } else {
            onOpenSelectedBudget(budget)
        }
    }
}

@Composable
private fun SwitchBudgetNotices(
    state: AppState,
    mobileSession: TandemMobileSession,
    serverBudgets: ServerBudgetOpener,
) {
    HeldBudgetNotices(mobileSession)
    mobileSession.switchQuestion?.let { question ->
        PlansAtRiskDialog(state, question.atRisk, onCancel = mobileSession::clearServerSwitchError) { serverBudgets.goOn(question) }
    }
}
