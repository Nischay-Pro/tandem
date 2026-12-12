@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.session.planning.extensionSyncServerKey
import app.tandemforactual.ui.core.session.planning.offersExtensionSync
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.FeedbackMessageView
import app.tandemforactual.ui.design.feedback.FeedbackPresentation
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.extension_sync_found_setup_detail
import app.tandemforactual.ui.generated.resources.extension_sync_found_skip
import app.tandemforactual.ui.generated.resources.extension_sync_found_title
import app.tandemforactual.ui.generated.resources.extension_sync_found_turn_on
import org.jetbrains.compose.resources.stringResource

/**
 * When the version check after sign-in found Tandem Extension Sync on the server, asks whether planning details sync
 * through it. Either answer settles it for that server, so the notice above the app doesn't ask again.
 */
@Composable
internal fun SetupExtensionSyncOffer(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val server = mobileSession.apiClient.currentServerUrl
    val offered =
        offersExtensionSync(
            foundOn = mobileSession.serverVersionsServer.takeIf { mobileSession.serverVersions?.gateway != null },
            server = server,
            answered = state.extensionSyncAnswered,
            backend = state.planningSyncBackend,
        )
    SetupExtensionSyncCard(offered) { backend ->
        if (server != null) state.extensionSyncAnswered += extensionSyncServerKey(server)
        state.planningSyncBackend = backend
        state.planningSyncChoices += 1
    }
}

@Composable
internal fun SetupExtensionSyncCard(
    offered: Boolean,
    onAnswer: (PlanningSyncBackend) -> Unit,
) {
    AnimatedReveal(visible = offered) {
        FeedbackMessageView(
            FeedbackMessage(
                text = stringResource(Res.string.extension_sync_found_setup_detail),
                kind = InlineMessageKind.INFO,
                title = stringResource(Res.string.extension_sync_found_title),
                actionLabel = stringResource(Res.string.extension_sync_found_turn_on),
                onAction = { onAnswer(PlanningSyncBackend.GATEWAY) },
                secondaryActionLabel = stringResource(Res.string.extension_sync_found_skip),
                onSecondaryAction = { onAnswer(PlanningSyncBackend.OFF) },
            ),
            FeedbackPresentation.BANNER,
        )
    }
}
