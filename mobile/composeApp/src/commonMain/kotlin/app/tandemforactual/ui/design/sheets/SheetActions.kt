@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone

/**
 * The footer of a sheet or dialog with a form. The one primary action sits on the right, and a [secondary] action on its left
 * (Cancel, Not now, Clear) when the sheet has one, side by side while both labels fit and stacked when they don't. Without one the primary
 * action fills the width. [loading] shows the busy state and [enabled] turns the primary action off.
 */
@Composable
internal fun SheetActions(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    secondary: SheetSecondary? = null,
) {
    if (secondary == null) {
        TandemActionButton(
            label,
            TandemActionButtonTone.PRIMARY,
            modifier.fillMaxWidth(),
            icon,
            enabled,
            loading,
            onClick,
        )
    } else {
        ActionButtonRow(modifier) {
            TandemActionButton(secondary.label, TandemActionButtonTone.NEUTRAL, enabled = secondary.enabled, onClick = secondary.onClick)
            TandemActionButton(label, TandemActionButtonTone.PRIMARY, icon = icon, enabled = enabled, loading = loading, onClick = onClick)
        }
    }
}
