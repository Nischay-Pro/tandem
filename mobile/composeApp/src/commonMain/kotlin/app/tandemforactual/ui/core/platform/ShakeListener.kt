@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Calls [onShake] when the phone is shaken while [enabled]; listens to the motion sensor only then. */
@Composable
internal expect fun ShakeListener(
    enabled: Boolean,
    onShake: () -> Unit,
)
