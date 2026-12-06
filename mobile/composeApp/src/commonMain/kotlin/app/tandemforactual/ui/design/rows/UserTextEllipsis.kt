package app.tandemforactual.ui.design.rows

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics

internal val UserTextMayEllipsize = SemanticsPropertyKey<Boolean>("UserTextMayEllipsize")

/** Lets a user-supplied name or note in a dense row end in an ellipsis; every other text has to fit. */
internal fun Modifier.userTextMayEllipsize(): Modifier = semantics { this[UserTextMayEllipsize] = true }
