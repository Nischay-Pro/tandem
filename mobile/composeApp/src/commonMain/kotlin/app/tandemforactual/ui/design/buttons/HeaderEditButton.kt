@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil

/** The way to edit the thing a page shows: an accent pencil in the page header, named for what it edits. */
@Composable
internal fun HeaderEditButton(
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TandemIconButton(
        icon = Lucide.Pencil,
        contentDescription = contentDescription,
        modifier = modifier,
        enabled = enabled,
        tint = tandemPalette.accent,
        onClick = onClick,
    )
}
