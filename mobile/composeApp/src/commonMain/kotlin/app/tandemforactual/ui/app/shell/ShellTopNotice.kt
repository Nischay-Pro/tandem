@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.session.planning.extensionSyncBudgetOpen
import app.tandemforactual.ui.core.session.planning.extensionSyncServerKey
import app.tandemforactual.ui.core.session.planning.offersExtensionSync
import app.tandemforactual.ui.core.session.planning.showsExtensionSyncNotice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.isTab
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.feedback.TopNotice
import app.tandemforactual.ui.design.feedback.TopNoticeHost
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.extension_sync_found_detail
import app.tandemforactual.ui.generated.resources.extension_sync_found_not_now
import app.tandemforactual.ui.generated.resources.extension_sync_found_set_up
import app.tandemforactual.ui.generated.resources.extension_sync_found_title
import org.jetbrains.compose.resources.stringResource

/** The app's one important notice, above the main screens: today the offer to set up Tandem Extension Sync. */
@Composable
internal fun ShellTopNotice(
    chrome: ShellChromeState,
    layout: ShellLayout,
) {
    val ctx = chrome.ctx
    val state = ctx.state
    val session = ctx.mobileSession
    val server = session.apiClient.currentServerUrl
    val offered =
        offersExtensionSync(
            foundOn = session.serverVersionsServer.takeIf { session.serverVersions?.gateway != null },
            server = server,
            answered = state.extensionSyncAnswered,
            backend = state.planningSyncBackend,
        )
    val budgetOpen = extensionSyncBudgetOpen(state.selectedBudgetId, state.selectedBudgetEncrypted, state.encryptedPassword.isNotBlank())
    val onMainScreen = (ctx.route.isTab(state.interfaceMode) || layout.workspaceActive) && !ctx.transactionSheetActive
    val shown = onMainScreen && showsExtensionSyncNotice(offered, budgetOpen, state.readOnlyMode)
    TopNoticeHost(if (shown && server != null) extensionSyncNotice(state, ctx.navigation, server) else null)
}

@Composable
internal fun extensionSyncNotice(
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
            actionLabel = stringResource(Res.string.extension_sync_found_set_up),
            onAction = {
                answer()
                state.planningSyncBackend = PlanningSyncBackend.GATEWAY
                navigation.open(AppRoute.SYNC_PREFERENCES)
            },
            secondaryActionLabel = stringResource(Res.string.extension_sync_found_not_now),
            onSecondaryAction = answer,
        ),
    )
}
