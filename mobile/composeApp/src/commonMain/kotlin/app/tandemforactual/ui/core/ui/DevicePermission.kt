package app.tandemforactual.ui.core.ui

import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.StringResource

/** A system permission or setting Tandem can ask for, whether it's allowed now, and how to ask or open its setting. */
internal class DevicePermission(
    val id: String,
    val icon: ImageVector,
    val title: StringResource,
    val reason: StringResource,
    val allowed: Boolean,
    val allow: () -> Unit,
)
