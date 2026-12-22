@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.platform.DeviceAccess
import app.tandemforactual.ui.core.platform.rememberDeviceAccess
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.nav_settings
import app.tandemforactual.ui.generated.resources.notifications_background_blocked
import app.tandemforactual.ui.generated.resources.notifications_background_off
import app.tandemforactual.ui.generated.resources.notifications_background_unavailable
import app.tandemforactual.ui.generated.resources.setup_about_every_six_hours_even
import org.jetbrains.compose.resources.stringResource

/** The switch for scheduled background sync; an encrypted budget asks first, and [widgetAmounts] adds what widgets may show. */
@Composable
internal fun BackgroundSyncToggle(
    state: AppState,
    widgetAmounts: Boolean = true,
) {
    if (state.selectedBudgetEncrypted) {
        EncryptedBackgroundSyncToggle(state, widgetAmounts)
    } else {
        ToggleRow(
            stringResource(Res.string.budget_sync_locked_title),
            stringResource(Res.string.setup_about_every_six_hours_even),
            state.backgroundSyncEnabled,
        ) { state.backgroundSyncEnabled = it }
    }
}

/** Which alerts wait for background sync while it can't run, with its switch and the system setting that holds it back. */
@Composable
internal fun BackgroundAlertsNotice(
    state: AppState,
    backgroundSyncSupported: Boolean,
) {
    if (!backgroundSyncSupported) {
        InfoBubble(stringResource(Res.string.notifications_background_unavailable))
        return
    }
    val access = rememberDeviceAccess(homeNetwork = false)
    if (!state.backgroundSyncEnabled) {
        InlineMessage(stringResource(Res.string.notifications_background_off), InlineMessageKind.WARNING)
    } else if (access.backgroundBlocked) {
        InlineMessage(
            stringResource(Res.string.notifications_background_blocked),
            InlineMessageKind.WARNING,
            actionLabel = stringResource(Res.string.nav_settings),
            onAction = { access.request(DeviceAccess.BACKGROUND) },
        )
    }
    SurfaceCard { BackgroundSyncToggle(state, widgetAmounts = false) }
}
