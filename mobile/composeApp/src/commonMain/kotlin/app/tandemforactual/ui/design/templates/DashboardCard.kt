package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.Composable

/** One card on a dashboard page; [fullWidth] cards span every column. */
internal class DashboardCard(
    val key: Any,
    val fullWidth: Boolean = false,
    val content: @Composable () -> Unit,
)
