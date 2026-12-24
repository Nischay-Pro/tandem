@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.serverAddressHost
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.PlanLoss
import app.tandemforactual.ui.core.session.SavedServer
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planLossFor
import app.tandemforactual.ui.core.session.removeSavedServer
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.rows.breakableAddress
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.plans_at_risk_locked_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_changes
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_old_copy
import app.tandemforactual.ui.generated.resources.setup_no_budgets_available
import app.tandemforactual.ui.generated.resources.switch_budget_other_server
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server_confirm
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server_dismiss
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server_message
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server_plans
import app.tandemforactual.ui.generated.resources.switch_budget_remove_server_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The budgets on each other server this device is signed in to; opening one switches to its server. */
@Composable
internal fun SavedServerSections(
    mobileSession: TandemMobileSession,
    states: BudgetRowStates,
    opening: String?,
    onOpen: (SavedServer, BudgetCatalogItem) -> Unit,
) {
    val busy = mobileSession.isSigningIn || mobileSession.isSwitchingServer
    var removing by remember { mutableStateOf<SavedServer?>(null) }
    mobileSession.savedServers.forEach { server ->
        SectionCard(
            serverAddressHost(server.serverUrl),
            stringResource(Res.string.switch_budget_other_server),
            titleIsAddress = true,
        ) {
            if (server.budgets.isEmpty()) {
                SectionCardBody { BodyText(stringResource(Res.string.setup_no_budgets_available)) }
            }
            server.budgets.forEach { budget ->
                BudgetRow(budget, states, opening = budget.budgetId == opening, busy = busy) { if (!busy) onOpen(server, budget) }
                DividerLine()
            }
            LeaveServerRow(stringResource(Res.string.switch_budget_remove_server), Lucide.Trash2, busy) { removing = server }
        }
    }
    removing?.let { server -> RemoveServerDialog(mobileSession, server) { removing = null } }
}

/** The way out of a server, at the end of its budgets. */
@Composable
internal fun LeaveServerRow(
    label: String,
    icon: ImageVector,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    ListRow(
        label,
        leading = RowLeading.Icon(icon, tint = palette.negative),
        options = ListRowOptions(muted = busy, titleColor = palette.negative, showChevron = false),
        onClick = { if (!busy) onClick() },
    )
}

@Composable
private fun RemoveServerDialog(
    mobileSession: TandemMobileSession,
    server: SavedServer,
    onDone: () -> Unit,
) {
    val vault = LocalEncryptedBudgetVault.current
    val loss by produceState<PlanLoss?>(null, server) { value = mobileSession.planLossFor(server) }
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.switch_budget_remove_server_title, breakableAddress(serverAddressHost(server.serverUrl))),
        message = stringResource(Res.string.switch_budget_remove_server_message),
        confirmLabel = stringResource(Res.string.switch_budget_remove_server_confirm),
        dismissLabel = stringResource(Res.string.switch_budget_remove_server_dismiss),
        enabled = loss != null && !mobileSession.isSwitchingServer,
        content = {
            if (loss?.plans == true) {
                InlineMessage(stringResource(Res.string.switch_budget_remove_server_plans), InlineMessageKind.WARNING)
            }
            if (loss?.locked == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_locked_copy), InlineMessageKind.WARNING)
            }
            if (loss?.changes == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_changes), InlineMessageKind.WARNING)
            }
            if (loss?.setAside == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_old_copy), InlineMessageKind.WARNING)
            }
            if (loss?.earlierCopies == true) {
                InlineMessage(stringResource(Res.string.plans_at_risk_some_earlier_copy), InlineMessageKind.WARNING)
            }
        },
        onDismissRequest = onDone,
    ) {
        mobileSession.sessionScope.launch { mobileSession.removeSavedServer(server, vault) }
        onDone()
    }
}
