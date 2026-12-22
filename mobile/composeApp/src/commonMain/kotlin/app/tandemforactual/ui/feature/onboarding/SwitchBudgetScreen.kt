@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_budget_current
import app.tandemforactual.ui.generated.resources.setup_budgets
import app.tandemforactual.ui.generated.resources.setup_connect_this_device_to_your
import app.tandemforactual.ui.generated.resources.setup_encrypted
import app.tandemforactual.ui.generated.resources.setup_encrypted_saved_on_this_device
import app.tandemforactual.ui.generated.resources.setup_get_started
import app.tandemforactual.ui.generated.resources.setup_loading_budgets
import app.tandemforactual.ui.generated.resources.setup_no_budgets_available
import app.tandemforactual.ui.generated.resources.setup_on_this_server
import app.tandemforactual.ui.generated.resources.setup_saved_on_this_device
import app.tandemforactual.ui.generated.resources.setup_saved_with_unsent_changes
import app.tandemforactual.ui.generated.resources.setup_sign_in_to_this_server
import app.tandemforactual.ui.generated.resources.setup_try_again
import app.tandemforactual.ui.generated.resources.switch_budget_add_server
import app.tandemforactual.ui.generated.resources.switch_budget_add_server_detail
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.LockKeyhole
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Server
import com.composables.icons.lucide.WalletCards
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
    LaunchedEffect(Unit) {
        mobileSession.clearServerSwitchError()
        if (mobileSession.isAuthenticated) onRefreshBudgets()
    }
    PageColumn {
        SwitchBudgetNotices(state, mobileSession, serverBudgets)
        if (budgets.isEmpty()) {
            NoBudgets(mobileSession, navigation, onRefreshBudgets) {
                NewBudgetOption(state, mobileSession, scope, onOpenSelectedBudget)
            }
            SavedServerSections(mobileSession) { server, budget -> serverBudgets.open(server, budget) }
            AddServerCard(state, mobileSession, navigation)
            return@PageColumn
        }
        SignedInServerBudgets(state, mobileSession, budgets) { budget, action ->
            when (action) {
                SwitchAction.BACK -> navigation.back()
                SwitchAction.UNLOCK -> onPrepareBudgetUnlock(budget)
                SwitchAction.OPEN -> onOpenSelectedBudget(budget)
            }
        }
        SavedServerSections(mobileSession) { server, budget -> serverBudgets.open(server, budget) }
        when {
            !mobileSession.isAuthenticated -> ConnectToActualCard(navigation)
            !state.readOnlyMode -> NewBudgetCard(mobileSession, scope, onOpenSelectedBudget)
        }
        AddServerCard(state, mobileSession, navigation)
        mobileSession.budgetError?.let {
            InlineMessage(
                it.resolve(),
                InlineMessageKind.ERROR,
                actionLabel =
                    stringResource(Res.string.setup_try_again).takeIf {
                        mobileSession.isAuthenticated && !mobileSession.isLoadingBudgets
                    },
                onAction = onRefreshBudgets,
            )
        }
    }
}

/** The budgets on the signed-in server and the ones saved here, saying which saved ones hold changes it never got. */
@Composable
private fun SignedInServerBudgets(
    state: AppState,
    mobileSession: TandemMobileSession,
    budgets: List<BudgetCatalogItem>,
    onChoose: (BudgetCatalogItem, SwitchAction) -> Unit,
) {
    val keepingChanges = rememberBudgetsKeepingChanges(mobileSession)
    val vaultAvailable = LocalEncryptedBudgetVault.current != null
    val savedCopyTimes = rememberSavedCopyTimes(mobileSession, budgets)
    KeptChangesNotice(keepingChanges)
    SectionCard(signedInServerTitle(mobileSession)) {
        budgets.forEachIndexed { index, budget ->
            if (index > 0) DividerLine()
            val current = budget.budgetId == state.selectedBudgetId
            val onServer = mobileSession.budgets.any { it.budgetId == budget.budgetId }
            SwitchBudgetRow(budget, current, onServer, budget.budgetId in keepingChanges, savedCopyTimes[budget.budgetId]) {
                onChoose(budget, switchAction(budget, current, state.encryptedPassword, vaultAvailable))
            }
        }
    }
}

private enum class SwitchAction { BACK, UNLOCK, OPEN }

private fun switchAction(
    budget: BudgetCatalogItem,
    current: Boolean,
    encryptedPassword: String,
    vaultAvailable: Boolean,
): SwitchAction =
    when {
        current && !(budget.isEncrypted && encryptedPassword.isBlank()) -> SwitchAction.BACK
        budget.isEncrypted && !vaultAvailable && !(current && encryptedPassword.isNotBlank()) -> SwitchAction.UNLOCK
        else -> SwitchAction.OPEN
    }

@Composable
private fun SwitchBudgetRow(
    budget: BudgetCatalogItem,
    current: Boolean,
    onServer: Boolean,
    keepsChanges: Boolean,
    lastSynced: String?,
    onClick: () -> Unit,
) {
    ListRow(
        budget.name,
        savedCopyDetail(
            when {
                keepsChanges -> stringResource(Res.string.setup_saved_with_unsent_changes)
                budget.isEncrypted && !onServer -> stringResource(Res.string.setup_encrypted_saved_on_this_device)
                budget.isEncrypted -> stringResource(Res.string.setup_encrypted)
                !onServer -> stringResource(Res.string.setup_saved_on_this_device)
                else -> stringResource(Res.string.setup_on_this_server)
            },
            lastSynced,
        ),
        if (current) stringResource(Res.string.setup_budget_current) else null,
        leading = RowLeading.Icon(if (budget.isEncrypted) Lucide.LockKeyhole else Lucide.WalletCards),
        options = ListRowOptions(trailingColor = tandemPalette.accent),
        onClick = onClick,
    )
}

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
    val server =
        mobileSession.apiClient.currentServerUrl?.takeIf {
            mobileSession.isAuthenticated && mobileSession.savedServers.isNotEmpty()
        }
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
        if (switchAction(budget, false, "", vaultAvailable) == SwitchAction.UNLOCK) {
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
    mobileSession.serverSwitchError?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
    HeldBudgetNotices(mobileSession)
    mobileSession.switchQuestion?.let { question ->
        PlansAtRiskDialog(state, question.atRisk, onCancel = mobileSession::clearServerSwitchError) { serverBudgets.goOn(question) }
    }
}
