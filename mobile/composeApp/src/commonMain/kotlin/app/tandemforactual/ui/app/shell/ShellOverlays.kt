@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.BudgetSwitchSplash
import app.tandemforactual.ui.app.UNDO_NOTICE_MILLIS
import app.tandemforactual.ui.app.navigationTabs
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.session.ForgetBankIconsWhenOff
import app.tandemforactual.ui.core.session.planning.FetchExchangeRatesWhenOn
import app.tandemforactual.ui.core.session.transactions.undoTransactionDeletes
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.FeedbackMessageView
import app.tandemforactual.ui.design.feedback.FeedbackPresentation
import app.tandemforactual.ui.design.feedback.NoticeHost
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.feature.auth.AppLockGate
import app.tandemforactual.ui.feature.onboarding.nextSetupRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        ShellMenu(chrome)
        ShortcutSheet(
            visible = shell.showShortcuts,
            shortcuts = shortcutTable(navigationTabs(state.interfaceMode).map { it.second }),
            onClose = { shell.showShortcuts = false },
        )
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
    LaunchedEffect(undoNotice?.id) {
        val shown = undoNotice ?: return@LaunchedEffect
        delay(UNDO_NOTICE_MILLIS)
        mobileSession.transactions.dismissUndoNotice(shown.id)
    }
    NoticeHost(visible = undoNotice != null) {
        val notice = undoNotice ?: return@NoticeHost
        SurfaceCard(Modifier.widthIn(max = 560.dp)) {
            FeedbackMessageView(
                FeedbackMessage(
                    text = notice.message,
                    kind = notice.kind,
                    title = notice.title,
                    detail = notice.detail,
                    actionLabel = "Undo".takeIf { notice.transactionIds.isNotEmpty() || notice.undo != null },
                    onAction = {
                        ctx.coroutineScope.launch {
                            val undo = notice.undo
                            if (undo == null) {
                                mobileSession.transactions.undoTransactionDeletes(notice)
                            } else {
                                mobileSession.transactions.dismissUndoNotice(notice.id)
                                undo()
                            }
                        }
                    },
                    onDismiss = { mobileSession.transactions.dismissUndoNotice(notice.id) },
                ),
                FeedbackPresentation.BANNER,
            )
        }
    }
}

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
                ?: "the current amount"
        }
    val transactionSummary =
        when {
            amount != null && payee != null -> "$amount at $payee"
            amount != null -> amount
            payee != null -> "the transaction at $payee"
            else -> "this transaction"
        }
    DestructiveConfirmationDialog(
        title = if (isNewTransaction) "Discard this transaction?" else "Discard changes?",
        message =
            if (isNewTransaction) {
                "Discard $transactionSummary? The transaction and its notes will be lost."
            } else {
                "Discard your changes to ${payee ?: "this transaction"}${amount?.let { " ($it)" }.orEmpty()}? " +
                    "The current transaction will stay as it is."
            },
        confirmLabel = "Discard",
        dismissLabel = "Keep editing",
        onDismissRequest = { shell.showDiscardTransactionDialog = false },
        onConfirm = {
            restoreTransactionFormBaseline(state, formRoute)
            shell.showDiscardTransactionDialog = false
            shell.transactionSheetPopCount = 1
            shell.transactionSheetClosing = true
        },
    )
}
