@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.BudgetSwitchSplash
import app.tandemforactual.ui.app.navigationTabs
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_NOTICE_MILLIS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.session.ForgetBankIconsWhenOff
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.planning.FetchExchangeRatesWhenOn
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.core.ui.FirstSyncRecoveryKeyPrompt
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.FeedbackMessageView
import app.tandemforactual.ui.design.feedback.FeedbackPresentation
import app.tandemforactual.ui.design.feedback.NoticeHost
import app.tandemforactual.ui.design.feedback.swipeToDismissNotice
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.DiscardChangesDialog
import app.tandemforactual.ui.feature.auth.AppLockGate
import app.tandemforactual.ui.feature.onboarding.nextSetupRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_discard_amount_at_payee
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_message
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_message_amount
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_title
import app.tandemforactual.ui.generated.resources.transaction_discard_confirm
import app.tandemforactual.ui.generated.resources.transaction_discard_current_amount
import app.tandemforactual.ui.generated.resources.transaction_discard_keep_editing
import app.tandemforactual.ui.generated.resources.transaction_discard_new_message
import app.tandemforactual.ui.generated.resources.transaction_discard_new_title
import app.tandemforactual.ui.generated.resources.transaction_discard_this_transaction
import app.tandemforactual.ui.generated.resources.transaction_discard_transaction_at_payee
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The layers above the scaffold: undo notice, discard dialog, menu and shortcut sheet while unlocked, then the switch cover and lock. */
@Composable
internal fun ShellOverlays(
    chrome: ShellChromeState,
    isAppInForeground: Boolean,
) {
    val ctx = chrome.ctx
    val state = ctx.state
    val shell = ctx.shell
    ForgetBankIconsWhenOff(state.bankIconsEnabled, state.settingsStorageReady)
    FetchExchangeRatesWhenOn(state, ctx.mobileSession)
    PublishWatchSummary(ctx, isAppInForeground)
    if (!ctx.contentLocked) {
        UndoNotice(ctx)
        if (shell.showDiscardTransactionDialog) DiscardTransactionDialog(ctx)
        if (shell.showDiscardChangesDialog) {
            DiscardChangesDialog(onKeepEditing = { shell.showDiscardChangesDialog = false }) {
                shell.showDiscardChangesDialog = false
                state.unsavedChangesRoute = null
                ctx.navigator.handleBack()
            }
        }
        ShellMenu(chrome)
        ShortcutSheet(
            visible = shell.showShortcuts,
            shortcuts = shortcutTable(navigationTabs(state.interfaceMode).map { it.second }),
            onClose = { shell.showShortcuts = false },
        )
        QuickJumpSheet(ctx)
        FirstSyncRecoveryKeyPrompt(state, ctx.mobileSession)
    }
    BudgetSwitchSplash(
        state.selectedBudget.takeIf { state.modeSwitchTarget == null && state.budgetSwitchSplashId != null },
        state.modeSwitchTarget,
    )
    AppLockGate(
        state = state,
        mobileSession = ctx.mobileSession,
        route = ctx.backStack.lastOrNull()?.route ?: AppRoute.BUDGET,
        authenticator = ctx.env.deviceAuthenticator,
        lockState = shell.appLockState,
        appInForeground = isAppInForeground,
        onChooseBudget = { ctx.navigation.open(AppRoute.SWITCH_BUDGET) },
        vault = ctx.env.encryptedBudgetVault,
        backTargetRoute = shell.backPreviewRoute?.route,
        backProgress = shell.backGestureProgress,
        onUnlocked = {
            if (state.pendingSetupAfterUnlock) {
                state.pendingSetupAfterUnlock = false
                shell.routeTransitionDirection = 0f
                shell.savedTabBackStacks = ""
                ctx.backStack.clear()
                ctx.backStack.add(ctx.navigator.newRouteEntry(AppRoute.BUDGET_CHOOSER))
                ctx.backStack.add(ctx.navigator.newRouteEntry(nextSetupRoute(state)))
            }
        },
    )
}

@Composable
private fun UndoNotice(ctx: ShellContext) {
    val mobileSession = ctx.mobileSession
    val undoNotice = mobileSession.transactions.undoNotice
    val accessibility = LocalAccessibilityManager.current
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val actionLabel = undoNotice?.let(::undoNoticeActionLabel)?.resolve()
    LaunchedEffect(undoNotice?.id, hovered || focused) {
        val shown = undoNotice ?: return@LaunchedEffect
        if (hovered || focused) return@LaunchedEffect
        val base = undoNoticeBaseMillis(shown)
        val timeout =
            accessibility?.calculateRecommendedTimeoutMillis(
                base,
                containsText = true,
                containsControls = actionLabel != null,
            ) ?: base
        delay(timeout)
        mobileSession.transactions.dismissUndoNotice(shown.id)
    }
    NoticeHost(visible = undoNotice != null) {
        val notice = undoNotice ?: return@NoticeHost
        key(notice.id) { UndoNoticeCard(ctx, notice, actionLabel, interactions) { focused = it } }
    }
}

@Composable
private fun UndoNoticeCard(
    ctx: ShellContext,
    notice: UndoNotice,
    actionLabel: String?,
    interactions: MutableInteractionSource,
    onFocusChanged: (Boolean) -> Unit,
) {
    val mobileSession = ctx.mobileSession
    SurfaceCard(
        Modifier
            .swipeToDismissNotice { mobileSession.transactions.dismissUndoNotice(notice.id) }
            .widthIn(max = 560.dp)
            .onFocusChanged { onFocusChanged(it.hasFocus) }
            .hoverable(interactions),
    ) {
        FeedbackMessageView(
            FeedbackMessage(
                text = notice.message.resolve(),
                kind = notice.kind,
                title = notice.title?.resolve(),
                detail = notice.detail?.resolve(),
                actionLabel = actionLabel,
                onAction = {
                    val route = notice.openRoute
                    ctx.coroutineScope.launch {
                        if (route != null) {
                            mobileSession.transactions.dismissUndoNotice(notice.id)
                            ctx.navigation.open(route)
                        } else {
                            mobileSession.transactions.runUndo(notice)
                        }
                    }
                },
                onDismiss = { mobileSession.transactions.dismissUndoNotice(notice.id) },
            ),
            FeedbackPresentation.BANNER,
        )
    }
}

/** How long a notice stays before timing out: longer when it can undo, so there's time to read it and reach the button. */
internal fun undoNoticeBaseMillis(notice: UndoNotice): Long =
    if (notice.transactionIds.isNotEmpty() || notice.undo != null) UNDO_ACTION_NOTICE_MILLIS else UNDO_NOTICE_MILLIS

@Composable
private fun DiscardTransactionDialog(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val formRoute = ctx.backStack.lastOrNull()?.route
    val isNewTransaction = formRoute == AppRoute.NEW_TRANSACTION
    val payee = state.transactionPayee.trim().takeIf { it.isNotBlank() }
    val amount =
        if (state.privacyModeEnabled) {
            null
        } else {
            state.parseAmountMinorUnits(state.transactionAmount)?.let { state.formatCurrency(kotlin.math.abs(it)) }
                ?: stringResource(Res.string.transaction_discard_current_amount)
        }
    val thisTransaction = stringResource(Res.string.transaction_discard_this_transaction)
    val transactionSummary =
        when {
            amount != null && payee != null -> stringResource(Res.string.transaction_discard_amount_at_payee, amount, payee)
            amount != null -> amount
            payee != null -> stringResource(Res.string.transaction_discard_transaction_at_payee, payee)
            else -> thisTransaction
        }
    val changed = payee ?: thisTransaction
    val title = if (isNewTransaction) Res.string.transaction_discard_new_title else Res.string.transaction_discard_changes_title
    DestructiveConfirmationDialog(
        title = stringResource(title),
        message =
            when {
                isNewTransaction -> stringResource(Res.string.transaction_discard_new_message, transactionSummary)
                amount != null -> stringResource(Res.string.transaction_discard_changes_message_amount, changed, amount)
                else -> stringResource(Res.string.transaction_discard_changes_message, changed)
            },
        confirmLabel = stringResource(Res.string.transaction_discard_confirm),
        dismissLabel = stringResource(Res.string.transaction_discard_keep_editing),
        onDismissRequest = { shell.showDiscardTransactionDialog = false },
        onConfirm = {
            restoreTransactionFormBaseline(state, formRoute)
            shell.showDiscardTransactionDialog = false
            shell.transactionSheetPopCount = 1
            shell.transactionSheetClosing = true
        },
    )
}
