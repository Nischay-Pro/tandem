@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

private val tandemColors =
    ColorScheme(
        primary = WearColors.accent,
        primaryDim = WearColors.accentDim,
        primaryContainer = WearColors.accentContainer,
        onPrimary = WearColors.onAccent,
        onPrimaryContainer = WearColors.accent,
        surfaceContainerLow = WearColors.surface,
        surfaceContainer = WearColors.surface,
        surfaceContainerHigh = WearColors.surfaceHigh,
        onSurfaceVariant = WearColors.muted,
        error = WearColors.over,
        errorContainer = WearColors.overContainer,
        background = Color.Black,
    )

@Composable
fun TandemWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = tandemColors, content = content)
}
