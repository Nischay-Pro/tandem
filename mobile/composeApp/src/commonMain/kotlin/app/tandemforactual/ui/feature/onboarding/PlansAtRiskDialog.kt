@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.PlansAtRisk
import app.tandemforactual.ui.core.session.planList
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.cachedBudgetName
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.plans_at_risk_budget
import app.tandemforactual.ui.generated.resources.plans_at_risk_changes
import app.tandemforactual.ui.generated.resources.plans_at_risk_confirm
import app.tandemforactual.ui.generated.resources.plans_at_risk_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_keep
import app.tandemforactual.ui.generated.resources.plans_at_risk_locked
import app.tandemforactual.ui.generated.resources.plans_at_risk_lost
import app.tandemforactual.ui.generated.resources.plans_at_risk_lost_address
import app.tandemforactual.ui.generated.resources.plans_at_risk_lost_keep
import app.tandemforactual.ui.generated.resources.plans_at_risk_lost_other_sign_in
import app.tandemforactual.ui.generated.resources.plans_at_risk_message
import app.tandemforactual.ui.generated.resources.plans_at_risk_old_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_other_sign_in
import app.tandemforactual.ui.generated.resources.plans_at_risk_title
import app.tandemforactual.ui.generated.resources.session_saved_budget
import app.tandemforactual.ui.generated.resources.setup_cancel
import org.jetbrains.compose.resources.stringResource

/** Asks before a sign-in deletes plans or changes kept only on this device, naming the budgets that are this person's own. */
@Composable
internal fun PlansAtRiskDialog(
    state: AppState,
    atRisk: PlansAtRisk,
    onCancel: () -> Unit,
    onContinue: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.plans_at_risk_title),
        message = stringResource(Res.string.plans_at_risk_message, atRisk.serverUrl),
        confirmLabel = stringResource(Res.string.plans_at_risk_confirm),
        dismissLabel = stringResource(Res.string.setup_cancel),
        preferDismiss = atRisk.losesChanges,
        content = {
            LostChangesNotice(state, atRisk)
            atRisk.plans.groupBy { it.budgetId }.forEach { (budgetId, plans) ->
                InlineMessage(
                    stringResource(Res.string.plans_at_risk_budget, savedBudgetName(state, budgetId), planList(plans).resolve()),
                    InlineMessageKind.WARNING,
                )
            }
            atRisk.lockedBudgetIds.forEach { budgetId ->
                InlineMessage(stringResource(Res.string.plans_at_risk_locked, savedBudgetName(state, budgetId)), InlineMessageKind.WARNING)
            }
            atRisk.changedBudgetIds.forEach { budgetId ->
                InlineMessage(stringResource(Res.string.plans_at_risk_changes, savedBudgetName(state, budgetId)), InlineMessageKind.WARNING)
            }
            atRisk.setAsideBudgetIds.forEach { budgetId ->
                InlineMessage(
                    stringResource(Res.string.plans_at_risk_old_copy, savedBudgetName(state, budgetId)),
                    InlineMessageKind.WARNING,
                )
            }
            atRisk.earlierCopyBudgetIds.forEach { budgetId ->
                InlineMessage(
                    stringResource(Res.string.plans_at_risk_earlier_copy, savedBudgetName(state, budgetId)),
                    InlineMessageKind.WARNING,
                )
            }
            if (atRisk.hiddenBudgetIds.isNotEmpty()) {
                InlineMessage(stringResource(Res.string.plans_at_risk_other_sign_in), InlineMessageKind.WARNING)
            }
            if (atRisk.canBeKept) InlineMessage(stringResource(Res.string.plans_at_risk_keep), InlineMessageKind.INFO)
        },
        onDismissRequest = onCancel,
        onConfirm = onContinue,
    )
}

/** Names the budgets whose changes nothing can send any more, and how to keep them if their server comes back. */
@Composable
private fun LostChangesNotice(
    state: AppState,
    atRisk: PlansAtRisk,
) {
    if (!atRisk.losesChanges) return
    atRisk.lostBudgetIds.forEach { budgetId ->
        InlineMessage(stringResource(Res.string.plans_at_risk_lost, savedBudgetName(state, budgetId)), InlineMessageKind.WARNING)
    }
    if (atRisk.losesHiddenChanges) {
        InlineMessage(stringResource(Res.string.plans_at_risk_lost_other_sign_in), InlineMessageKind.WARNING)
    }
    val addresses = atRisk.lostServerUrls.joinToString("\n").ifEmpty { stringResource(Res.string.plans_at_risk_lost_address) }
    InlineMessage(stringResource(Res.string.plans_at_risk_lost_keep, addresses), InlineMessageKind.INFO)
}

@Composable
private fun savedBudgetName(
    state: AppState,
    budgetId: String,
): String {
    val catalog = remember(state.cachedBudgetCatalogJson) { decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson) }
    val unnamed = BudgetCatalogItem(budgetId, stringResource(Res.string.session_saved_budget), isEncrypted = false)
    return cachedBudgetName(state.selectedBudgetId, state.selectedBudget, catalog.firstOrNull { it.budgetId == budgetId } ?: unnamed)
}
