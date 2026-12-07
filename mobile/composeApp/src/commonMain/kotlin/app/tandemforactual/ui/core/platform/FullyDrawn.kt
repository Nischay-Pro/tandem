@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

/** Tells the platform the first screen is fully drawn, with its content loaded, once [ready] is true. */
@Composable
internal expect fun ReportFullyDrawnWhen(ready: () -> Boolean)
