@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.LocalWatchLinking
import app.tandemforactual.ui.core.session.PlanLoss
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetIdsKeepingNames
import app.tandemforactual.ui.core.session.budgetServerMap
import app.tandemforactual.ui.core.session.budgetsKeptForOthers
import app.tandemforactual.ui.core.session.eraseLossSummary
import app.tandemforactual.ui.core.session.hasUnsentChanges
import app.tandemforactual.ui.core.session.lockedSealedCount
import app.tandemforactual.ui.core.session.planLossForAll
import app.tandemforactual.ui.core.session.signOutBlocker
import app.tandemforactual.ui.core.session.unsyncedPlanningRecords
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.plans_at_risk_locked_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_sealed
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_changes
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_earlier_copy
import app.tandemforactual.ui.generated.resources.plans_at_risk_some_old_copy
import app.tandemforactual.ui.generated.resources.server_back_up_first
import app.tandemforactual.ui.generated.resources.server_erase
import app.tandemforactual.ui.generated.resources.server_erase_abandoned
import app.tandemforactual.ui.generated.resources.server_erase_confirm_message
import app.tandemforactual.ui.generated.resources.server_erase_confirm_message_watches
import app.tandemforactual.ui.generated.resources.server_erase_confirm_title
import app.tandemforactual.ui.generated.resources.server_erase_other_people
import app.tandemforactual.ui.generated.resources.setup_cancel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Checks what erasing would lose before asking: edits that must sync first, and planning records found nowhere else. */
@Composable
internal fun EraseDataConfirmation(
    mobileSession: TandemMobileSession,
    openBudgetId: String,
    onDismiss: () -> Unit,
    onBackUpFirst: () -> Unit,
    onSignOut: () -> Unit,
) {
    val check by produceState<EraseCheck?>(null) {
        value =
            EraseCheck(
                mobileSession.signOutBlocker(),
                eraseLossSummary(mobileSession.unsyncedPlanningRecords(), openBudgetId),
                mobileSession.budgetsKeptForOthers().isNotEmpty(),
                mobileSession.hasUnsentChanges(mobileSession.abandonedBudgetIds),
                mobileSession.planLossForAll(openBudgetId),
                mobileSession.lockedSealedCount(mobileSession.budgetIdsKeepingNames() + mobileSession.budgetServerMap().keys),
            )
    }
    val ready = check
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.server_erase_confirm_title),
        message = eraseMessage(),
        confirmLabel = stringResource(Res.string.server_erase),
        dismissLabel = stringResource(Res.string.setup_cancel),
        enabled = ready != null && ready.blocker == null && !mobileSession.isSigningOut,
        dismissEnabled = !mobileSession.isSigningOut,
        content = {
            if (ready == null) {
                TandemLoadingIndicator(Modifier.size(TandemIconSize.medium), tandemPalette.accent, TandemSpacing.xxSmall)
            }
            ready?.let { EraseWarnings(it, openBudgetId, onBackUpFirst) }
        },
        onDismissRequest = { if (!mobileSession.isSigningOut) onDismiss() },
        onConfirm = {
            onDismiss()
            onSignOut()
        },
    )
}

@Composable
private fun EraseWarnings(
    ready: EraseCheck,
    openBudgetId: String,
    onBackUpFirst: () -> Unit,
) {
    ready.blocker?.let { InlineMessage(it.resolve(), InlineMessageKind.WARNING) }
    ready.lockedEntries.takeIf { it > 0 }?.let {
        InlineMessage(pluralStringResource(Res.plurals.plans_at_risk_sealed, it, it), InlineMessageKind.WARNING)
    }
    if (ready.erasesOthers) {
        InlineMessage(stringResource(Res.string.server_erase_other_people), InlineMessageKind.WARNING)
    }
    if (ready.losesAbandoned) {
        InlineMessage(stringResource(Res.string.server_erase_abandoned), InlineMessageKind.WARNING)
    }
    if (ready.copies.locked) {
        InlineMessage(stringResource(Res.string.plans_at_risk_locked_copy), InlineMessageKind.WARNING)
    }
    if (ready.copies.changes && ready.blocker == null) {
        InlineMessage(stringResource(Res.string.plans_at_risk_some_changes), InlineMessageKind.WARNING)
    }
    if (ready.copies.setAside) {
        InlineMessage(stringResource(Res.string.plans_at_risk_some_old_copy), InlineMessageKind.WARNING)
    }
    if (ready.copies.earlierCopies) {
        InlineMessage(stringResource(Res.string.plans_at_risk_some_earlier_copy), InlineMessageKind.WARNING)
    }
    ready.loss?.let {
        InlineMessage(
            it.resolve(),
            InlineMessageKind.WARNING,
            actionLabel = stringResource(Res.string.server_back_up_first).takeIf { openBudgetId.isNotBlank() },
            onAction = onBackUpFirst.takeIf { openBudgetId.isNotBlank() },
        )
    }
}

/** What erasing deletes, turns off and leaves; only Android links watches of its own. */
@Composable
private fun eraseMessage(): String {
    val linksWatches = LocalWatchLinking.current?.canLink == true
    return stringResource(if (linksWatches) Res.string.server_erase_confirm_message_watches else Res.string.server_erase_confirm_message)
}

private data class EraseCheck(
    val blocker: UiText?,
    val loss: UiText?,
    val erasesOthers: Boolean,
    val losesAbandoned: Boolean,
    val copies: PlanLoss,
    val lockedEntries: Int,
)
