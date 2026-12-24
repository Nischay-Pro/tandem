@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.NearbyDevicesAccess
import app.tandemforactual.ui.core.platform.NearbyDevicesStatus
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.rememberNearbyDevicesAccess
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.watch_link_a_watch
import app.tandemforactual.ui.generated.resources.watch_link_allow
import app.tandemforactual.ui.generated.resources.watch_link_bluetooth_off
import app.tandemforactual.ui.generated.resources.watch_link_no_bluetooth
import app.tandemforactual.ui.generated.resources.watch_link_open_settings
import app.tandemforactual.ui.generated.resources.watch_link_permission_denied
import app.tandemforactual.ui.generated.resources.watch_link_permission_reason
import app.tandemforactual.ui.generated.resources.watch_link_stop_confirm
import app.tandemforactual.ui.generated.resources.watch_link_stop_keep
import app.tandemforactual.ui.generated.resources.watch_link_stop_message
import app.tandemforactual.ui.generated.resources.watch_link_stop_title
import app.tandemforactual.ui.generated.resources.watch_link_turn_on_bluetooth
import com.composables.icons.lucide.Bluetooth
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import org.jetbrains.compose.resources.stringResource

/** Links one watch: Nearby devices first, then Bluetooth, then the watch's QR code or code. */
@Composable
internal fun WatchLinkSheet(
    visible: Boolean,
    linking: WatchLinking,
    onLinked: () -> Unit,
    onDismiss: () -> Unit,
) {
    var checking by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (checking) {
            asking = true
        } else {
            onDismiss()
        }
    }
    if (asking) {
        StopLinkingDialog(onKeep = { asking = false }) {
            asking = false
            onDismiss()
        }
    }
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(header = { TandemModalHeader(stringResource(Res.string.watch_link_a_watch), onClose = close) }) {
            WatchLinkBody(linking, rememberNearbyDevicesAccess(), onLinked, onDismiss) { checking = it }
        }
    }
}

/** Asks before a sheet that is checking a watch closes and ends the attempt. */
@Composable
internal fun StopLinkingDialog(
    onKeep: () -> Unit,
    onStop: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.watch_link_stop_title),
        message = stringResource(Res.string.watch_link_stop_message),
        confirmLabel = stringResource(Res.string.watch_link_stop_confirm),
        dismissLabel = stringResource(Res.string.watch_link_stop_keep),
        onDismissRequest = onKeep,
        onConfirm = onStop,
    )
}

@Composable
internal fun WatchLinkBody(
    linking: WatchLinking,
    access: NearbyDevicesAccess,
    onLinked: () -> Unit,
    onDone: () -> Unit,
    onChecking: (Boolean) -> Unit = {},
) {
    val bluetooth by linking.bluetooth.collectAsState(initial = null)
    val gate = watchLinkGate(access.status, bluetooth) ?: return
    val reduceMotion = tandemReduceMotion
    AnimatedContent(
        gate,
        transitionSpec = {
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) togetherWith
                fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS))
        },
        label = "watch-link-gate",
    ) { current ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            when (current) {
                WatchLinkGate.PERMISSION -> NearbyDevicesStep(access)
                WatchLinkGate.BLUETOOTH_OFF -> BluetoothOffStep(linking)
                WatchLinkGate.NO_BLUETOOTH -> InlineMessage(stringResource(Res.string.watch_link_no_bluetooth), InlineMessageKind.WARNING)
                WatchLinkGate.READY -> WatchLinkSteps(linking, onLinked, onDone, onChecking)
            }
        }
    }
}

@Composable
private fun NearbyDevicesStep(access: NearbyDevicesAccess) {
    if (access.status == NearbyDevicesStatus.DENIED) {
        InlineMessage(stringResource(Res.string.watch_link_permission_denied), InlineMessageKind.WARNING)
        TandemActionButton(
            stringResource(Res.string.watch_link_open_settings),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.Settings,
            onClick = access.request,
        )
    } else {
        BodyText(stringResource(Res.string.watch_link_permission_reason))
        TandemActionButton(
            stringResource(Res.string.watch_link_allow),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            icon = Lucide.Bluetooth,
            onClick = access.request,
        )
    }
}

@Composable
private fun BluetoothOffStep(linking: WatchLinking) {
    InlineMessage(stringResource(Res.string.watch_link_bluetooth_off), InlineMessageKind.WARNING)
    TandemActionButton(
        stringResource(Res.string.watch_link_turn_on_bluetooth),
        TandemActionButtonTone.PRIMARY,
        Modifier.fillMaxWidth(),
        icon = Lucide.Bluetooth,
        onClick = linking::turnOnBluetooth,
    )
}
