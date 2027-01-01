@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.BudgetSwitchSplash
import app.tandemforactual.ui.app.navigationRoutes
import app.tandemforactual.ui.app.navigationTabs
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.keyboard.shortcutTable
import app.tandemforactual.ui.core.session.ForgetBankIconsWhenOff
import app.tandemforactual.ui.core.session.planning.FetchExchangeRatesWhenOn
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.restoreTransactionDetailUnderForm
import app.tandemforactual.ui.core.state.restoreTransactionFormBaseline
import app.tandemforactual.ui.core.ui.FirstSyncRecoveryKeyPrompt
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.DiscardChangesDialog
import app.tandemforactual.ui.feature.auth.AppLockGate
import app.tandemforactual.ui.feature.onboarding.EarlierCopyDialog
import app.tandemforactual.ui.feature.onboarding.UnreadableCopyDialog
import app.tandemforactual.ui.feature.onboarding.nextSetupRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_discard_amount_at_payee
import app.tandemforactual.ui.generated.resources.transaction_discard_amount_to_account
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_message
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_message_amount
import app.tandemforactual.ui.generated.resources.transaction_discard_changes_title
import app.tandemforactual.ui.generated.resources.transaction_discard_confirm
import app.tandemforactual.ui.generated.resources.transaction_discard_current_amount
import app.tandemforactual.ui.generated.resources.transaction_discard_keep_editing
import app.tandemforactual.ui.generated.resources.transaction_discard_new_message
import app.tandemforactual.ui.generated.resources.transaction_discard_new_title
import app.tandemforactual.ui.generated.resources.transaction_discard_this_transaction
import app.tandemforactual.ui.generated.resources.transaction_discard_this_transfer
import app.tandemforactual.ui.generated.resources.transaction_discard_transaction_at_payee
import app.tandemforactual.ui.generated.resources.transaction_discard_transfer_to_account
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
        UndoNotices(ctx)
        DiscardDialogs(ctx)
        ShellMenu(chrome)
        ShortcutSheet(
            visible = shell.showShortcuts,
            shortcuts = shortcutTable(navigationTabs(state.interfaceMode).map { it.second }),
            onClose = { shell.showShortcuts = false },
        )
        QuickJumpSheet(ctx)
        FirstSyncRecoveryKeyPrompt(state, ctx.mobileSession)
        SignInQuestionDialog(state, ctx.mobileSession, ctx.navigation, ctx.route, ctx.coroutineScope)
        if (!state.biometricLockEnabled || shell.appLockState.unlocked) {
            EarlierCopyDialog(ctx.mobileSession, quietScreen = onQuietScreen(ctx))
            UnreadableCopyDialog(ctx.mobileSession, quietScreen = onQuietScreen(ctx))
        }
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
        startupLoaded = shell.cacheDiscoveryComplete && shell.sessionRestoreComplete,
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

/** A main tab with no menu and nothing unsaved on it. */
private fun onQuietScreen(ctx: ShellContext): Boolean =
    ctx.route in navigationRoutes(ctx.state.interfaceMode) && !ctx.state.menuOpen && ctx.state.unsavedChangesRoute == null

@Composable
private fun DiscardDialogs(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    if (shell.showDiscardTransactionDialog) DiscardTransactionDialog(ctx)
    if (shell.showDiscardChangesDialog) {
        DiscardChangesDialog(onKeepEditing = { shell.showDiscardChangesDialog = false }) {
            shell.showDiscardChangesDialog = false
            state.unsavedChangesRoute = null
            ctx.navigator.handleBack()
        }
    }
    state.budgetAwaitingDiscard?.let { chosen ->
        DiscardChangesDialog(onKeepEditing = { state.budgetAwaitingDiscard = null }) {
            state.budgetAwaitingDiscard = null
            ctx.signInActions.continueSwitch(chosen)
        }
    }
}

@Composable
internal fun DiscardTransactionDialog(ctx: ShellContext) {
    val state = ctx.state
    val shell = ctx.shell
    val formRoute = ctx.backStack.lastOrNull()?.route
    val isNewTransaction = formRoute == AppRoute.NEW_TRANSACTION
    val payee =
        state.transactionPayee
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { maskedName(it) }
    val amount = discardAmountLabel(state, isNewTransaction)
    val transfer = state.transactionType == TRANSFER
    val transactionSummary = discardTransactionSummary(amount, payee, transfer)
    val changed = payee.takeUnless { transfer } ?: thisTransaction(transfer)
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
            if (isNewTransaction) restoreTransactionDetailUnderForm(state)
            shell.showDiscardTransactionDialog = false
            shell.transactionSheetPopCount = 1
            shell.transactionSheetClosing = true
        },
    )
}

/** The amount to name in the discard prompt, or null when it's hidden or a new transaction has none yet. */
@Composable
private fun discardAmountLabel(
    state: AppState,
    isNewTransaction: Boolean,
): String? {
    val parsedAmount = state.parseAmountMinorUnits(state.transactionAmount)
    return when {
        state.privacyModeEnabled || (isNewTransaction && parsedAmount == 0L) -> null
        parsedAmount != null -> state.formatCurrency(kotlin.math.abs(parsedAmount))
        else -> stringResource(Res.string.transaction_discard_current_amount)
    }
}

@Composable
internal fun discardTransactionSummary(
    amount: String?,
    payee: String?,
    transfer: Boolean,
): String =
    when {
        transfer && amount != null && payee != null -> stringResource(Res.string.transaction_discard_amount_to_account, amount, payee)
        transfer && payee != null -> stringResource(Res.string.transaction_discard_transfer_to_account, payee)
        amount != null && payee != null -> stringResource(Res.string.transaction_discard_amount_at_payee, amount, payee)
        amount != null -> amount
        payee != null -> stringResource(Res.string.transaction_discard_transaction_at_payee, payee)
        else -> thisTransaction(transfer)
    }

@Composable
private fun thisTransaction(transfer: Boolean): String =
    stringResource(if (transfer) Res.string.transaction_discard_this_transfer else Res.string.transaction_discard_this_transaction)
