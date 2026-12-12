@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.extensionSyncAlreadyWorks
import app.tandemforactual.ui.core.session.planning.extensionSyncBudgetOpen
import app.tandemforactual.ui.core.session.planning.extensionSyncServerKey
import app.tandemforactual.ui.core.session.planning.offersExtensionSync
import app.tandemforactual.ui.core.session.planning.showsExtensionSyncNotice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TopNotice
import app.tandemforactual.ui.design.feedback.TopNoticeHost
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.extension_sync_found_detail
import app.tandemforactual.ui.generated.resources.extension_sync_found_enter_key
import app.tandemforactual.ui.generated.resources.extension_sync_found_not_now
import app.tandemforactual.ui.generated.resources.extension_sync_found_title
import org.jetbrains.compose.resources.stringResource

/** The app's one important notice, above the main screens: today the offer to finish setting up Tandem Extension Sync. */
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
 * Asks for the recovery key another device made when Tandem Extension Sync turns up on the server. Once planning
 * details sync through it on a main screen, the server counts as answered, so people already syncing are never asked.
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
    val budgetOpen = extensionSyncBudgetOpen(state.selectedBudgetId, state.selectedBudgetEncrypted, state.encryptedPassword.isNotBlank())
    val settled = onMainScreen && budgetOpen && extensionSyncAlreadyWorks(offered, status)
    LaunchedEffect(settled, server) {
        if (settled && server != null) state.extensionSyncAnswered += extensionSyncServerKey(server)
    }
    val shown = onMainScreen && showsExtensionSyncNotice(offered, status, budgetOpen, state.readOnlyMode)
    TopNoticeHost(if (shown && server != null) extensionSyncNotice(state, navigation, server) else null)
}

@Composable
private fun extensionSyncNotice(
    state: AppState,
    navigation: AppNavigation,
    server: String,
): TopNotice {
    val answer = { state.extensionSyncAnswered += extensionSyncServerKey(server) }
    return TopNotice(
        "extension-sync-found",
        FeedbackMessage(
            text = stringResource(Res.string.extension_sync_found_detail),
            kind = InlineMessageKind.INFO,
            title = stringResource(Res.string.extension_sync_found_title),
            actionLabel = stringResource(Res.string.extension_sync_found_enter_key),
            onAction = {
                answer()
                navigation.open(AppRoute.SETTINGS)
            },
            secondaryActionLabel = stringResource(Res.string.extension_sync_found_not_now),
            onSecondaryAction = answer,
        ),
    )
}
