@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.platform.FullBrightness
import app.tandemforactual.ui.core.security.DeviceAuthResult
import app.tandemforactual.ui.core.security.LocalDeviceAuthenticator
import app.tandemforactual.ui.core.security.failureMessage
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.formatRecoveryKey
import app.tandemforactual.ui.core.session.recoveryKeyQrText
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.HelpDisclosure
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemQrColors
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_qr_hint
import app.tandemforactual.ui.generated.resources.recovery_key_qr_image
import app.tandemforactual.ui.generated.resources.recovery_key_qr_manual
import app.tandemforactual.ui.generated.resources.recovery_key_qr_reveal
import app.tandemforactual.ui.generated.resources.recovery_key_qr_title
import app.tandemforactual.ui.generated.resources.recovery_key_qr_unlock_reason
import app.tandemforactual.ui.generated.resources.recovery_key_qr_warning
import app.tandemforactual.ui.generated.resources.recovery_key_reveal
import app.tandemforactual.ui.generated.resources.recovery_key_reveal_warning
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.QrCode
import kotlin.math.floor
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import qrcode.raw.ErrorCorrectionLevel
import qrcode.raw.QRCodeProcessor

/** What the QR sheet shows once the person confirmed: the code's text and the key in groups for typing. */
private class RevealedRecoveryKey(
    val qrText: String,
    val groupedKey: String,
)

/**
 * Shows the planning recovery key as a QR code a new device scans. The code stays hidden until the person confirms,
 * with the app lock when it's on, and the sheet is kept out of screenshots and recordings while it's open.
 */
@Composable
internal fun RecoveryKeyQrSheet(
    visible: Boolean,
    budgetId: String,
    keyring: PlanningKeyring,
    appLockOn: Boolean,
    onDismiss: () -> Unit,
) {
    var revealed by remember(budgetId) { mutableStateOf<RevealedRecoveryKey?>(null) }
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = { revealed = null }, secure = true) {
        SheetCard(header = { TandemModalHeader(stringResource(Res.string.recovery_key_qr_title), onClose = onDismiss) }) {
            val shown = revealed
            if (shown == null) {
                RecoveryKeyGate(
                    appLockOn,
                    stringResource(Res.string.recovery_key_qr_warning),
                    stringResource(Res.string.recovery_key_qr_reveal),
                    Lucide.QrCode,
                ) {
                    val key = keyring.recoveryKey(budgetId)
                    revealed = RevealedRecoveryKey(recoveryKeyQrText(budgetId, key), formatRecoveryKey(key))
                }
            } else {
                FullBrightness()
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    QrCodeImage(shown.qrText, stringResource(Res.string.recovery_key_qr_image), Modifier.widthIn(max = QR_MAX_WIDTH))
                }
                Text(stringResource(Res.string.recovery_key_qr_hint), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
                HelpDisclosure(stringResource(Res.string.recovery_key_qr_manual), shown.groupedKey)
            }
        }
    }
}

/** Whether showing the recovery key takes the app lock check: the app lock is on and this device can check it. */
@Composable
internal fun recoveryKeyLocked(appLockEnabled: Boolean): Boolean = appLockEnabled && LocalDeviceAuthenticator.current != null

/** Says who can use the key, then shows it after the app lock check when the app lock is on, or after a tap otherwise. */
@Composable
internal fun RecoveryKeyGate(
    appLockOn: Boolean,
    warning: String,
    label: String,
    icon: ImageVector,
    onConfirmed: () -> Unit,
) {
    val authenticator = LocalDeviceAuthenticator.current
    val reason = stringResource(Res.string.recovery_key_qr_unlock_reason)
    var failure by remember { mutableStateOf<StringResource?>(null) }
    Text(warning, color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
    failure?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
    TandemActionButton(label, TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), icon = icon) {
        failure = null
        if (appLockOn && authenticator != null && authenticator.isAvailable()) {
            authenticator.authenticate(reason) { result ->
                if (result == DeviceAuthResult.SUCCESS) onConfirmed() else failure = result.failureMessage()
            }
        } else {
            onConfirmed()
        }
    }
}

/** The recovery key as text with what [content] offers for it, behind the app lock check while the app lock is on. */
@Composable
internal fun LockedRecoveryKey(
    appLockOn: Boolean,
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    var revealed by remember(visible) { mutableStateOf(false) }
    if (appLockOn && !revealed) {
        RecoveryKeyGate(
            appLockOn = true,
            warning = stringResource(Res.string.recovery_key_reveal_warning),
            label = stringResource(Res.string.recovery_key_reveal),
            icon = Lucide.KeyRound,
        ) { revealed = true }
    } else {
        content()
    }
}

/** Dark modules on a light ground with a four-module quiet zone, snapped to whole pixels so no seams show between modules. */
@Composable
internal fun QrCodeImage(
    text: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val modules = remember(text) { QRCodeProcessor(text, ErrorCorrectionLevel.MEDIUM).encode().map { row -> row.map { it.dark } } }
    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .background(TandemQrColors.background)
            .semantics {
                contentDescription = description
                role = Role.Image
            },
    ) {
        val count = modules.size + QUIET_ZONE * 2
        val cell = floor(size.minDimension / count)
        val origin = floor((size.minDimension - cell * count) / 2) + cell * QUIET_ZONE
        modules.forEachIndexed { y, row ->
            row.forEachIndexed { x, dark ->
                if (dark) drawRect(TandemQrColors.modules, Offset(origin + x * cell, origin + y * cell), Size(cell, cell))
            }
        }
    }
}

private const val QUIET_ZONE = 4
private val QR_MAX_WIDTH = 320.dp
