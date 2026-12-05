@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role

/** What a [TouchTarget] does when tapped; [selected] makes it one choice of several. */
internal class TouchTargetAction(
    val onClick: () -> Unit,
    val role: Role = Role.Button,
    val onClickLabel: String? = null,
    val selected: Boolean? = null,
    val onLongClick: (() -> Unit)? = null,
    val onLongClickLabel: String? = null,
)

/**
 * Gives a compact control a [MIN_TOUCH_TARGET] tappable area without growing what it draws; [content] applies the
 * modifier it is given after its own clip and background, so press feedback stays on the visible shape.
 */
@Composable
internal fun TouchTarget(
    action: TouchTargetAction,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val selected = action.selected
    val tap =
        if (selected != null) {
            Modifier.selectable(selected, interactions, null, role = action.role, onClick = action.onClick)
        } else {
            Modifier.combinedClickable(
                interactions,
                null,
                role = action.role,
                onClickLabel = action.onClickLabel,
                onLongClickLabel = action.onLongClickLabel,
                onLongClick = action.onLongClick,
                onClick = action.onClick,
            )
        }
    Box(
        modifier.sizeIn(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET).then(tap),
        contentAlignment = Alignment.Center,
    ) {
        content(Modifier.indication(interactions, LocalIndication.current))
    }
}
