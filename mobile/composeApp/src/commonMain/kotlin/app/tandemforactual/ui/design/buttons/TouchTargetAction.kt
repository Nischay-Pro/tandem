package app.tandemforactual.ui.design.buttons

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
