@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import app.tandemforactual.ui.core.platform.CameraAccess
import app.tandemforactual.ui.core.platform.CameraAccessStatus
import app.tandemforactual.ui.core.platform.QrCodeCamera
import app.tandemforactual.ui.core.platform.rememberCameraAccess
import app.tandemforactual.ui.core.session.RecoveryKeyScan
import app.tandemforactual.ui.core.session.readRecoveryKeyQr
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.extension_sync_found_enter_key
import app.tandemforactual.ui.generated.resources.recovery_key_scan
import app.tandemforactual.ui.generated.resources.recovery_key_scan_allow_camera
import app.tandemforactual.ui.generated.resources.recovery_key_scan_camera_denied
import app.tandemforactual.ui.generated.resources.recovery_key_scan_camera_reason
import app.tandemforactual.ui.generated.resources.recovery_key_scan_enter_instead
import app.tandemforactual.ui.generated.resources.recovery_key_scan_hint
import app.tandemforactual.ui.generated.resources.recovery_key_scan_newer
import app.tandemforactual.ui.generated.resources.recovery_key_scan_no_camera
import app.tandemforactual.ui.generated.resources.recovery_key_scan_not_key
import app.tandemforactual.ui.generated.resources.recovery_key_scan_open_settings
import app.tandemforactual.ui.generated.resources.recovery_key_scan_other_budget
import app.tandemforactual.ui.generated.resources.recovery_key_scan_title
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ScanQrCode
import com.composables.icons.lucide.Settings
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The two ways to give this device another device's recovery key, offered wherever Tandem asks for it. */
@Composable
internal fun RecoveryKeyEntryActions(
    message: String?,
    onScan: () -> Unit,
    onEnter: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        message?.let { InlineMessage(it, InlineMessageKind.INFO) }
        TandemActionButton(
            stringResource(Res.string.recovery_key_scan),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.ScanQrCode,
            onClick = onScan,
        )
        TandemActionButton(
            stringResource(Res.string.extension_sync_found_enter_key),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.Keyboard,
            onClick = onEnter,
        )
    }
}

/**
 * Reads another device's recovery key from its QR code. The camera is asked for only here, after saying why, and typing
 * the key stays one tap away whether the camera is allowed, turned down or missing.
 */
@Composable
internal fun ScanRecoveryKeySheet(
    visible: Boolean,
    budgetId: String,
    onKey: (ByteArray) -> Unit,
    onEnterInstead: () -> Unit,
    onDismiss: () -> Unit,
) {
    TandemTaskSheet(visible = visible, onDismissRequest = onDismiss, onDismissed = {}) {
        SheetCard(header = { TandemModalHeader(stringResource(Res.string.recovery_key_scan_title), onClose = onDismiss) }) {
            ScanRecoveryKeyBody(rememberCameraAccess(), budgetId, onKey)
            TandemActionButton(
                stringResource(Res.string.recovery_key_scan_enter_instead),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Keyboard,
                onClick = onEnterInstead,
            )
        }
    }
}

/** The camera once allowed, or why it's needed, or why it can't be used. */
@Composable
internal fun ScanRecoveryKeyBody(
    access: CameraAccess,
    budgetId: String,
    onKey: (ByteArray) -> Unit,
) {
    var cameraFailed by remember { mutableStateOf(false) }
    when {
        cameraFailed || access.status == CameraAccessStatus.UNAVAILABLE -> {
            InlineMessage(stringResource(Res.string.recovery_key_scan_no_camera), InlineMessageKind.WARNING)
        }

        access.status == CameraAccessStatus.ALLOWED -> {
            RecoveryKeyCamera(budgetId, onKey) { cameraFailed = true }
        }

        access.status == CameraAccessStatus.ASK -> {
            BodyText(stringResource(Res.string.recovery_key_scan_camera_reason))
            TandemActionButton(
                stringResource(Res.string.recovery_key_scan_allow_camera),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                icon = Lucide.Camera,
                onClick = access.request,
            )
        }

        else -> {
            InlineMessage(stringResource(Res.string.recovery_key_scan_camera_denied), InlineMessageKind.WARNING)
            TandemActionButton(
                stringResource(Res.string.recovery_key_scan_open_settings),
                TandemActionButtonTone.NEUTRAL,
                Modifier.fillMaxWidth(),
                icon = Lucide.Settings,
                onClick = access.request,
            )
        }
    }
}

/** The live camera with what to point it at, and why the last code it read didn't work. */
@Composable
private fun RecoveryKeyCamera(
    budgetId: String,
    onKey: (ByteArray) -> Unit,
    onUnavailable: () -> Unit,
) {
    val currentOnKey by rememberUpdatedState(onKey)
    val scanner = remember(budgetId) { RecoveryKeyScanner(budgetId) { currentOnKey(it) } }
    val problem = scanner.problem
    QrCodeCamera(
        onCode = scanner::read,
        onUnavailable = onUnavailable,
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(TandemShapes.large))
                .background(tandemPalette.raised),
    )
    Text(stringResource(Res.string.recovery_key_scan_hint), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
    AnimatedReveal(problem != null) {
        problem?.let { InlineMessage(stringResource(it), InlineMessageKind.WARNING) }
    }
}

/**
 * Reads the camera's codes for one budget without keeping their text, which holds the key: a code is read and dropped at
 * once, and after the first key is taken later frames are ignored.
 */
internal class RecoveryKeyScanner(
    private val budgetId: String,
    private val onKey: (ByteArray) -> Unit,
) {
    var problem by mutableStateOf<StringResource?>(null)
        private set
    private var taken = false

    fun read(text: String) {
        if (taken) return
        when (val scan = readRecoveryKeyQr(text, budgetId)) {
            is RecoveryKeyScan.Key -> {
                taken = true
                problem = null
                onKey(scan.key)
            }

            else -> {
                problem = scanProblem(scan)
            }
        }
    }
}

/** Why a scanned QR code can't give this budget its recovery key. */
internal fun scanProblem(scan: RecoveryKeyScan): StringResource? =
    when (scan) {
        is RecoveryKeyScan.Key -> null
        RecoveryKeyScan.OtherBudget -> Res.string.recovery_key_scan_other_budget
        RecoveryKeyScan.NewerVersion -> Res.string.recovery_key_scan_newer
        RecoveryKeyScan.NotRecoveryKey -> Res.string.recovery_key_scan_not_key
    }
