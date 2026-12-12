@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.extensionSyncAlreadyWorks
import app.tandemforactual.ui.core.session.planning.extensionSyncBudgetOpen
import app.tandemforactual.ui.core.session.planning.extensionSyncServerKey
import app.tandemforactual.ui.core.session.planning.offersExtensionSync
import app.tandemforactual.ui.core.session.planning.showsRecoveryKeyNotice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.RecoveryKeyRequest
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TopNotice
import app.tandemforactual.ui.design.feedback.TopNoticeHost
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.extension_sync_found_detail
import app.tandemforactual.ui.generated.resources.extension_sync_found_enter_key
import app.tandemforactual.ui.generated.resources.extension_sync_found_title
import app.tandemforactual.ui.generated.resources.recovery_key_scan
import org.jetbrains.compose.resources.stringResource

/** The app's one important notice, above the main screens: today the request for the recovery key Tandem Extension Sync needs. */
@Composable
internal fun ShellTopNotice(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    ExtensionSyncTopNotice(
        ctx.state,
        ctx.mobileSession,
        ctx.navigation,
        ctx.mobileSession.apiClient.currentServerUrl,
        showsTopNotice(ctx.route, ctx.state.interfaceMode, layout.workspaceActive, ctx.transactionSheetActive),
    )
}

/** Main screens show the notice: tabs and the workspace panes, but not while the transaction editor covers them. */
internal fun showsTopNotice(
    route: AppRoute,
    mode: InterfaceMode,
    workspaceActive: Boolean,
    transactionSheetActive: Boolean,
): Boolean = (route.isTab(mode) || workspaceActive) && !transactionSheetActive

/**
 * Asks for the recovery key another device made whenever this device needs it on a main screen, by scanning that
 * device's QR code or typing the key. Once planning details sync through the service on a main screen, the server
 * counts as answered, so people already syncing are never offered it again.
 */
@Composable
internal fun ExtensionSyncTopNotice(
    state: AppState,
    session: TandemMobileSession,
    navigation: AppNavigation,
    server: String?,
    onMainScreen: Boolean,
) {
    val status = session.planning.syncStatus
    val offered =
        offersExtensionSync(
            foundOn = session.serverVersionsServer.takeIf { session.serverVersions?.gateway != null },
            server = server,
            answered = state.extensionSyncAnswered,
            backend = state.planningSyncBackend,
        )
    val budgetId = state.selectedBudgetId
    val budgetOpen = extensionSyncBudgetOpen(budgetId, state.selectedBudgetEncrypted, state.encryptedPassword.isNotBlank())
    val settled = onMainScreen && budgetOpen && extensionSyncAlreadyWorks(offered, status)
    LaunchedEffect(settled, server) {
        if (settled && server != null) state.extensionSyncAnswered += extensionSyncServerKey(server)
    }
    val shown =
        onMainScreen &&
            showsRecoveryKeyNotice(
                status,
                state.planningSyncBackend,
                budgetOpen,
                state.selectedBudgetEncrypted,
                state.readOnlyMode,
                putOff = budgetId in state.recoveryKeyNoticeSnoozed,
            )
    TopNoticeHost(if (shown) recoveryKeyNotice(state, navigation, server) else null)
}

@Composable
private fun recoveryKeyNotice(
    state: AppState,
    navigation: AppNavigation,
    server: String?,
): TopNotice {
    val answer: () -> Unit = { if (server != null) state.extensionSyncAnswered += extensionSyncServerKey(server) }
    val open: (RecoveryKeyRequest) -> Unit = { request ->
        answer()
        state.recoveryKeyRequest = request
        navigation.open(AppRoute.PLANNING_RECOVERY_KEY)
    }
    return TopNotice(
        "extension-sync-needs-key",
        FeedbackMessage(
            text = stringResource(Res.string.extension_sync_found_detail),
            kind = InlineMessageKind.INFO,
            title = stringResource(Res.string.extension_sync_found_title),
            actionLabel = stringResource(Res.string.recovery_key_scan),
            onAction = { open(RecoveryKeyRequest.SCAN) },
            secondaryActionLabel = stringResource(Res.string.extension_sync_found_enter_key),
            onSecondaryAction = { open(RecoveryKeyRequest.ENTER) },
            onDismiss = {
                answer()
                state.recoveryKeyNoticeSnoozed += state.selectedBudgetId
            },
        ),
    )
}
