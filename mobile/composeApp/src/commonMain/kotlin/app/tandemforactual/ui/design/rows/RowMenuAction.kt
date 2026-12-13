package app.tandemforactual.ui.design.rows

import androidx.compose.ui.graphics.vector.ImageVector

/** One choice in a row's right-click menu. */
internal class RowMenuAction(
    val label: String,
    val icon: ImageVector,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)
