package app.tandemforactual.ui.design.rows

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics

internal val UserTextMayEllipsize = SemanticsPropertyKey<Boolean>("UserTextMayEllipsize")

/** Lets a user-supplied name or note in a dense row, or text that expands when tapped, end in an ellipsis; all other text fits. */
internal fun Modifier.userTextMayEllipsize(): Modifier = semantics { this[UserTextMayEllipsize] = true }
