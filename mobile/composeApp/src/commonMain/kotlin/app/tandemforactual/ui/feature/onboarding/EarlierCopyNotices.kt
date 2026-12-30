@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.ui.core.session.EarlierCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.VaultPlans
import app.tandemforactual.ui.core.session.closeEarlierCopyQuestion
import app.tandemforactual.ui.core.session.markedEarlierCopies
import app.tandemforactual.ui.core.session.startKeepingEarlierCopy
import app.tandemforactual.ui.core.session.startRemovingEarlierCopy
import app.tandemforactual.ui.core.session.strandedVaultPlans
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.openLayerCount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.earlier_copy_keep
import app.tandemforactual.ui.generated.resources.earlier_copy_kept
import app.tandemforactual.ui.generated.resources.earlier_copy_maybe_unsent
import app.tandemforactual.ui.generated.resources.earlier_copy_message
import app.tandemforactual.ui.generated.resources.earlier_copy_open
import app.tandemforactual.ui.generated.resources.earlier_copy_photo
import app.tandemforactual.ui.generated.resources.earlier_copy_plan
import app.tandemforactual.ui.generated.resources.earlier_copy_remove_failed
import app.tandemforactual.ui.generated.resources.earlier_copy_title
import app.tandemforactual.ui.generated.resources.earlier_copy_unsent
import app.tandemforactual.ui.generated.resources.earlier_copy_vault_left
import app.tandemforactual.ui.generated.resources.earlier_copy_vault_locked
import app.tandemforactual.ui.generated.resources.earlier_copy_vault_plans
import app.tandemforactual.ui.generated.resources.local_data_remove_confirm
import app.tandemforactual.ui.generated.resources.local_data_this_budget
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Asks about an old unencrypted copy once [quietScreen] shows no sheet or dialog to interrupt. */
@Composable
internal fun EarlierCopyDialog(
    mobileSession: TandemMobileSession,
    quietScreen: Boolean,
) {
    val question = mobileSession.earlierCopies.question ?: return
    var shown by remember(question) { mutableStateOf(false) }
    val ready = quietScreen && openLayerCount == 0
    LaunchedEffect(question, ready) { if (ready) shown = true }
    if (shown) {
        EarlierCopyChoice(mobileSession, question, asked = true, onClose = { mobileSession.closeEarlierCopyQuestion(question) })
    }
}

/** Only Keep records keeping; closing it any other way leaves the question open. */
@Composable
private fun EarlierCopyChoice(
    mobileSession: TandemMobileSession,
    copy: EarlierCopy,
    asked: Boolean,
    onClose: () -> Unit,
) {
    val failed = copy.budgetId in mobileSession.earlierCopies.failed
    val message = if (copy.need == null && !failed) Res.string.earlier_copy_message else copy.status(failed)
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.earlier_copy_title),
        message = stringResource(message, copy.name),
        confirmLabel = stringResource(Res.string.local_data_remove_confirm),
        dismissLabel = stringResource(Res.string.earlier_copy_keep),
        preferDismiss = true,
        onDismissAction = {
            onClose()
            mobileSession.startKeepingEarlierCopy(copy)
        },
        onDismissRequest = onClose,
        onConfirm = {
            onClose()
            mobileSession.startRemovingEarlierCopy(copy, asked)
        },
    )
}

/** The old unencrypted copies, wherever the budgets on this device are listed, with why one can't be removed. */
@Composable
internal fun KeptCopyNotices(mobileSession: TandemMobileSession) {
    val copies by produceState(
        emptyList<EarlierCopy>(),
        mobileSession.budgetCatalogVersion,
        mobileSession.earlierCopies.marks,
    ) { value = mobileSession.markedEarlierCopies() + mobileSession.strandedVaultPlans() }
    var asking by remember { mutableStateOf<EarlierCopy?>(null) }
    copies.forEach { copy ->
        val failed = copy.need == null && copy.budgetId in mobileSession.earlierCopies.failed
        val name = copy.name.ifEmpty { stringResource(Res.string.local_data_this_budget) }
        InlineMessage(
            stringResource(copy.status(failed), name),
            if (failed) InlineMessageKind.ERROR else InlineMessageKind.WARNING,
            actionLabel = if (copy.removable) stringResource(Res.string.local_data_remove_confirm) else null,
            onAction = if (copy.removable) ({ asking = copy }) else null,
        )
    }
    asking?.let { EarlierCopyChoice(mobileSession, it, asked = false, onClose = { asking = null }) }
}

private val EarlierCopy.removable: Boolean get() = need == null && vaultPlans == null

/** Why the copy is still here: its removal [failed], or what it holds. */
private fun EarlierCopy.status(failed: Boolean): StringResource =
    when (vaultPlans) {
        VaultPlans.AWAIT_PASSWORD -> Res.string.earlier_copy_vault_plans
        VaultPlans.LOCKED -> Res.string.earlier_copy_vault_locked
        VaultPlans.LEFT -> Res.string.earlier_copy_vault_left
        null -> unencryptedStatus(failed)
    }

private fun EarlierCopy.unencryptedStatus(failed: Boolean): StringResource =
    when (need) {
        null -> if (failed) Res.string.earlier_copy_remove_failed else Res.string.earlier_copy_kept
        BudgetNeed.OPEN -> Res.string.earlier_copy_open
        BudgetNeed.UNSENT -> Res.string.earlier_copy_unsent
        BudgetNeed.MAY_BE_UNSENT -> Res.string.earlier_copy_maybe_unsent
        BudgetNeed.PHOTO -> Res.string.earlier_copy_photo
        BudgetNeed.PLAN -> Res.string.earlier_copy_plan
    }
