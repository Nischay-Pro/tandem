@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.session.SavedServer
import app.tandemforactual.ui.core.session.SavedServerCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.server_sign_out
import app.tandemforactual.ui.generated.resources.setup_budgets
import app.tandemforactual.ui.generated.resources.switch_budget_current_server
import app.tandemforactual.ui.generated.resources.switch_budget_only_here
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

/** The signed-in server's budgets, with its way out at the end. */
@Composable
internal fun SignedInServerBudgets(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    budgets: List<BudgetCatalogItem>,
    states: BudgetRowStates,
    onOpen: (BudgetCatalogItem) -> Unit,
) {
    KeptChangesNotice(rememberBudgetsKeepingChanges(mobileSession))
    if (budgets.isEmpty() && !mobileSession.isAuthenticated) return
    SectionCard(
        signedInServerTitle(mobileSession),
        stringResource(Res.string.switch_budget_current_server).takeIf {
            mobileSession.isAuthenticated &&
                mobileSession.savedServers.isNotEmpty()
        },
        titleIsAddress = mobileSession.isAuthenticated,
    ) {
        BudgetRows(budgets, state.selectedBudgetId, states, onOpen)
        if (mobileSession.isAuthenticated) {
            if (budgets.isNotEmpty()) DividerLine()
            LeaveServerRow(
                stringResource(Res.string.server_sign_out),
                Lucide.LogOut,
                busy = false,
            ) { navigation.open(AppRoute.SERVER_DEVICE) }
        }
    }
}

/** Copies no server lists any more: [mine] from this sign-in, and [others] that open by switching to their saved server. */
@Composable
internal fun OnlyHereBudgets(
    mine: Collection<BudgetCatalogItem>,
    others: List<SavedServerCopy>,
    currentId: String,
    states: BudgetRowStates,
    switching: ServerSwitching,
    onOpen: (BudgetCatalogItem) -> Unit,
    onOpenOther: (SavedServer, BudgetCatalogItem) -> Unit,
) {
    if (mine.isEmpty() && others.isEmpty()) return
    val rows = states.underOnlyHereHeading()
    SectionCard(stringResource(Res.string.switch_budget_only_here)) {
        BudgetRows(mine.toList(), currentId, rows, onOpen)
        others.distinctBy { it.budget }.forEachIndexed { index, copy ->
            if (mine.isNotEmpty() || index > 0) DividerLine()
            val busy = switching.busy
            BudgetRow(
                copy.budget,
                rows,
                current = copy.budget.budgetId == currentId,
                opening = copy.budget.budgetId == switching.opening,
                busy = busy,
            ) { if (!busy) onOpenOther(copy.server, copy.budget) }
        }
    }
}

/** Which budget is being opened by switching to its server, and whether a switch or sign-in is under way. */
internal data class ServerSwitching(
    val opening: String?,
    val busy: Boolean,
)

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

@Composable
private fun signedInServerTitle(mobileSession: TandemMobileSession): String {
    val server = mobileSession.apiClient.currentServerUrl?.takeIf { mobileSession.isAuthenticated }
    return server?.let(::serverAddressHost) ?: stringResource(Res.string.setup_budgets)
}
