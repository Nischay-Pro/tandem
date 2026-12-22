@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.session.HeldBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.claimHeldBudget
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.held_budget_claim_confirm
import app.tandemforactual.ui.generated.resources.held_budget_claim_message
import app.tandemforactual.ui.generated.resources.held_budget_claim_title
import app.tandemforactual.ui.generated.resources.held_budget_other_person
import app.tandemforactual.ui.generated.resources.held_budget_unknown
import app.tandemforactual.ui.generated.resources.held_budget_unknown_claim
import app.tandemforactual.ui.generated.resources.setup_cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Why a budget the server lists can't be opened here, with a way to take it over when nobody recorded whose copy it is. */
@Composable
internal fun HeldBudgetNotices(mobileSession: TandemMobileSession) {
    val scope = rememberCoroutineScope()
    var claiming by remember { mutableStateOf<HeldBudget?>(null) }
    mobileSession.heldBudgets.forEach { held ->
        if (held.ownerUnknown) {
            InlineMessage(
                stringResource(Res.string.held_budget_unknown, held.budget.name),
                InlineMessageKind.INFO,
                actionLabel = stringResource(Res.string.held_budget_unknown_claim).takeUnless { mobileSession.isLoadingBudgets },
                onAction = { claiming = held },
            )
        } else {
            InlineMessage(stringResource(Res.string.held_budget_other_person, held.budget.name), InlineMessageKind.INFO)
        }
    }
    claiming?.let { held ->
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.held_budget_claim_title, held.budget.name),
            message = stringResource(Res.string.held_budget_claim_message),
            confirmLabel = stringResource(Res.string.held_budget_claim_confirm),
            dismissLabel = stringResource(Res.string.setup_cancel),
            onDismissRequest = { claiming = null },
            onConfirm = {
                claiming = null
                scope.launch { mobileSession.claimHeldBudget(held) }
            },
        )
    }
}
