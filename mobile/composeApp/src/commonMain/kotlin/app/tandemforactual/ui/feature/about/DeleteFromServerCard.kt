@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.security.LocalBackgroundBudgetKeyStore
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.LocalEncryptedBudgetVault
import app.tandemforactual.ui.core.session.PlanLoss
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.deleteBudgetFromServer
import app.tandemforactual.ui.core.session.mayLoseChanges
import app.tandemforactual.ui.core.session.planLossFor
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.namesHidden
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.local_data_delete_changes
import app.tandemforactual.ui.generated.resources.local_data_delete_confirm
import app.tandemforactual.ui.generated.resources.local_data_delete_from_server
import app.tandemforactual.ui.generated.resources.local_data_delete_from_server_detail
import app.tandemforactual.ui.generated.resources.local_data_delete_message
import app.tandemforactual.ui.generated.resources.local_data_delete_plans
import app.tandemforactual.ui.generated.resources.local_data_delete_title
import app.tandemforactual.ui.generated.resources.local_data_delete_type_name
import app.tandemforactual.ui.generated.resources.local_data_deleting
import app.tandemforactual.ui.generated.resources.plans_at_risk_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_old_copy
import app.tandemforactual.ui.generated.resources.server_back_up_first
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.setup_server
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Deleting the shared server copy after typing its name; offline copies on other devices may remain. */
@Composable
internal fun DeleteFromServerCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    SectionCard(stringResource(Res.string.setup_server)) {
        ListRow(
            stringResource(Res.string.local_data_delete_from_server),
            stringResource(Res.string.local_data_delete_from_server_detail),
            leading = RowLeading.Icon(Lucide.CloudOff, tint = tandemPalette.negative),
            options = ListRowOptions(titleColor = tandemPalette.negative),
            onClick = {
                error = null
                confirming = true
            },
        )
    }
    error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
    if (confirming) {
        DeleteFromServerDialog(state, mobileSession, navigation, onDismiss = { confirming = false }) { error = it }
    }
}

@Composable
private fun DeleteFromServerDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    onDismiss: () -> Unit,
    onError: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val vault = LocalEncryptedBudgetVault.current
    val authenticator = LocalDeviceAuthenticator.current
    val keyStore = LocalBackgroundBudgetKeyStore.current
    val name = state.selectedBudget
    var typed by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    val loss by produceState<PlanLoss?>(null, state.selectedBudgetId) { value = mobileSession.planLossFor(state.selectedBudgetId) }
    val losesChanges by produceState<Boolean?>(null, state.selectedBudgetId) {
        value = mobileSession.mayLoseChanges(state.selectedBudgetId)
    }
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.local_data_delete_title, name),
        message = stringResource(Res.string.local_data_delete_message),
        confirmLabel = stringResource(if (deleting) Res.string.local_data_deleting else Res.string.local_data_delete_confirm),
        dismissLabel = stringResource(Res.string.setup_cancel),
        enabled = !deleting && loss != null && losesChanges != null && deleteNameMatches(typed, name),
        dismissEnabled = !deleting,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                DeletionWarnings(loss, losesChanges == true, name)
                TandemActionButton(
                    stringResource(Res.string.server_back_up_first),
                    TandemActionButtonTone.NEUTRAL,
                    icon = Lucide.Download,
                    enabled = !deleting,
                ) {
                    onDismiss()
                    navigation.open(AppRoute.EXPORT)
                }
                TextFieldCard(
                    stringResource(Res.string.local_data_delete_type_name, name),
                    typed,
                    { typed = it },
                    TextFieldOptions(placeholder = name),
                )
            }
        },
        onDismissRequest = onDismiss,
        onConfirm = {
            deleting = true
            scope.launch {
                val budgetId = state.selectedBudgetId
                val failure = mobileSession.deleteBudgetFromServer(budgetId, vault)
                deleting = false
                onDismiss()
                if (failure != null) {
                    onError(failure.load(state.namesHidden))
                    return@launch
                }
                forgetBudgetHere(state, budgetId, authenticator, keyStore)
                navigation.reset(AppRoute.BUDGET_CHOOSER)
            }
        },
    )
}

@Composable
private fun DeletionWarnings(
    loss: PlanLoss?,
    losesChanges: Boolean,
    budgetName: String,
) {
    if (loss?.plans == true) InlineMessage(stringResource(Res.string.local_data_delete_plans), InlineMessageKind.WARNING)
    if (losesChanges) InlineMessage(stringResource(Res.string.local_data_delete_changes), InlineMessageKind.WARNING)
    if (loss?.setAside == true) {
        InlineMessage(stringResource(Res.string.plans_at_risk_old_copy, budgetName), InlineMessageKind.WARNING)
    }
    if (loss?.earlierCopies == true) {
        InlineMessage(stringResource(Res.string.plans_at_risk_earlier_copy, budgetName), InlineMessageKind.WARNING)
    }
}

/** The typed confirmation must be the budget's name, ignoring case and surrounding spaces. */
internal fun deleteNameMatches(
    typed: String,
    name: String,
): Boolean = name.isNotBlank() && typed.trim().equals(name.trim(), ignoreCase = true)
