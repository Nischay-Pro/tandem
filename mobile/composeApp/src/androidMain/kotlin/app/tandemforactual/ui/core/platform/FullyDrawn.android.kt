@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.platform

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable

@Composable
internal actual fun ReportFullyDrawnWhen(ready: () -> Boolean): Unit = ReportDrawnWhen(ready)
