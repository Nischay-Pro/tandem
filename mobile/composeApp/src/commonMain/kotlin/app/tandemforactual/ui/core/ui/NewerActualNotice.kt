@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.session.NewerActual
import app.tandemforactual.ui.core.state.SyncSettings
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_center_actual_newer
import org.jetbrains.compose.resources.stringResource

/** [newer] unless its notice was already dismissed on this device. */
internal fun SyncSettings.undismissed(newer: NewerActual?): NewerActual? = newer?.takeIf { it.version !in dismissedActualVersions }

/** Says the server's Actual is newer than Tandem was checked with, once per version. It only informs. */
@Composable
internal fun NewerActualNotice(
    newer: NewerActual,
    settings: SyncSettings,
) {
    InlineMessage(
        stringResource(Res.string.sync_center_actual_newer, newer.version, newer.checked),
        InlineMessageKind.INFO,
        onDismiss = { settings.dismissedActualVersions += newer.version },
    )
}
