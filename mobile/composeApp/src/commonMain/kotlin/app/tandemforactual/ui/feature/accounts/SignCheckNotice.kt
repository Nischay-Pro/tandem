@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.SignFlipReason
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.dismissSignCheck
import app.tandemforactual.ui.core.session.budget.flipImportedSigns
import app.tandemforactual.ui.core.session.budget.signCheck
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.isCreditCard
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.session_undo
import app.tandemforactual.ui.generated.resources.sign_check_card
import app.tandemforactual.ui.generated.resources.sign_check_confirm
import app.tandemforactual.ui.generated.resources.sign_check_confirm_message
import app.tandemforactual.ui.generated.resources.sign_check_confirm_title
import app.tandemforactual.ui.generated.resources.sign_check_done
import app.tandemforactual.ui.generated.resources.sign_check_future
import app.tandemforactual.ui.generated.resources.sign_check_future_detail
import app.tandemforactual.ui.generated.resources.sign_check_history
import app.tandemforactual.ui.generated.resources.sign_check_review
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A reversal the person just made, kept so it can be undone; [autoFlip] says whether future imports were set to flip too. */
internal data class SignFlipDone(
    val finding: SignCheckFinding,
    val autoFlip: Boolean,
) {
    /** Flipping the same imports again restores them, and a setting turned on with the flip is turned back off. */
    val undoAutoFlip: Boolean? get() = false.takeIf { autoFlip }
}

/** The notice for a finding: what looks wrong, by the reason the check gave. */
internal fun SignCheckFinding.messageFor(): StringResource =
    when (verdict.reason) {
        SignFlipReason.CARD_SPENDING_POSITIVE -> Res.string.sign_check_card
        SignFlipReason.OPPOSITE_TO_HISTORY -> Res.string.sign_check_history
    }

/**
 * After bank sync or a file import, notices an account whose imported amounts look reversed and offers to flip them.
 * Nothing changes until the person confirms; a flip can be undone, and dismissing stops asking about these imports.
 */
@Composable
internal fun SignCheckNotice(
    state: AppState,
    mobileSession: TandemMobileSession,
    account: LiveAccountSummary,
) {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf(String::isNotBlank)
    val isCard = account.isCreditCard(mobileSession.planning.debtTerms)
    var finding by remember(budgetId, account.id) { mutableStateOf<SignCheckFinding?>(null) }
    var done by remember(budgetId, account.id) { mutableStateOf<SignFlipDone?>(null) }
    var confirming by remember(budgetId, account.id) { mutableStateOf(false) }
    var autoFlip by remember(budgetId, account.id) { mutableStateOf(true) }
    LaunchedEffect(budgetId, account.id, isCard, mobileSession.transactionRecords) {
        finding = mobileSession.budgetEdits.signCheck(budgetId, account.id, isCard, password)
    }
    val scope = mobileSession.sessionScope
    val name = maskedName(account.name)
    done?.let { flipped ->
        InlineMessage(
            pluralStringResource(Res.plurals.sign_check_done, flipped.finding.transactionIds.size, flipped.finding.transactionIds.size),
            InlineMessageKind.SUCCESS,
            actionLabel = stringResource(Res.string.session_undo).takeIf { !state.readOnlyMode },
            onAction = {
                scope.launch {
                    if (mobileSession.budgetEdits.flipImportedSigns(budgetId, flipped.finding, flipped.undoAutoFlip, password)) done = null
                }
            },
            onDismiss = { done = null },
        )
    }
    val current = finding?.takeIf { done == null } ?: return
    InlineMessage(
        stringResource(current.messageFor(), name),
        InlineMessageKind.WARNING,
        actionLabel = stringResource(Res.string.sign_check_review).takeIf { !state.readOnlyMode },
        onAction = { confirming = true },
        onDismiss = {
            finding = null
            scope.launch { mobileSession.budgetEdits.dismissSignCheck(budgetId, current, password) }
        },
    )
    if (confirming) {
        val count = current.transactionIds.size
        DestructiveConfirmationDialog(
            stringResource(Res.string.sign_check_confirm_title),
            pluralStringResource(Res.plurals.sign_check_confirm_message, count, count, name),
            stringResource(Res.string.sign_check_confirm),
            stringResource(Res.string.accounts_cancel),
            enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
            content = {
                ToggleRow(
                    stringResource(Res.string.sign_check_future),
                    stringResource(Res.string.sign_check_future_detail),
                    checked = autoFlip,
                ) { autoFlip = it }
            },
            onDismissRequest = { confirming = false },
        ) {
            confirming = false
            val chosen = autoFlip
            scope.launch {
                if (mobileSession.budgetEdits.flipImportedSigns(budgetId, current, chosen, password)) {
                    done = SignFlipDone(current, chosen)
                    finding = null
                }
            }
        }
    }
}
