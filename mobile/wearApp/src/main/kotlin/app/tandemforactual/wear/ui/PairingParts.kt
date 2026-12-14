@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tandemforactual.wear.QR_CORNER
import app.tandemforactual.wear.QR_QUIET_ZONE
import kotlin.math.floor
import qrcode.raw.ErrorCorrectionLevel
import qrcode.raw.QRCodeProcessor

/** The pairing QR code, dark on light with a quiet border so a phone camera reads it off a dark watch face. */
@Composable
fun PairingQrCode(
    text: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val modules = remember(text) { QRCodeProcessor(text, ErrorCorrectionLevel.LOW).encode().map { row -> row.map { it.dark } } }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(QR_CORNER.dp))
                .background(WearColors.qrBackground)
                .semantics {
                    contentDescription = description
                    role = Role.Image
                },
        ) {
            val count = modules.size + QR_QUIET_ZONE * 2
            val cell = floor(size.minDimension / count)
            val origin = floor((size.minDimension - cell * count) / 2) + cell * QR_QUIET_ZONE
            modules.forEachIndexed { y, row ->
                row.forEachIndexed { x, dark ->
                    if (dark) drawRect(WearColors.qrModules, Offset(origin + x * cell, origin + y * cell), Size(cell, cell))
                }
            }
        }
    }
}

/** Whether the app may reach Bluetooth devices, [refused] once the person said no, and how to ask. */
class NearbyPermission(
    val granted: Boolean,
    val refused: Boolean,
    val request: () -> Unit,
)

@Composable
internal fun rememberNearbyPermission(): NearbyPermission {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasNearbyPermission(context)) }
    var refused by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            granted = allowed
            refused = !allowed
        }
    return NearbyPermission(granted, refused) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) launcher.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }
}

/** Nearby devices is a runtime permission from Android 12; before that the install-time Bluetooth permission is enough. */
fun hasNearbyPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
