@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemPalette

/** A text action in a card's header, for one that must not run when the rest of the card is tapped. */
@Composable
internal fun HeaderTextButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = TandemSpacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = tandemPalette.accent, style = TandemTextStyles.label)
    }
}
