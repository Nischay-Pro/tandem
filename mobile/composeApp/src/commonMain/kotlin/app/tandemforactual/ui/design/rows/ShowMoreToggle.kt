@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.note_show_less
import app.tandemforactual.ui.generated.resources.note_show_more
import org.jetbrains.compose.resources.stringResource

/** The "Show more" or "Show less" under something that folds. */
@Composable
internal fun ShowMoreToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Text(
        stringResource(if (expanded) Res.string.note_show_less else Res.string.note_show_more),
        color = tandemPalette.accent,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
        modifier =
            Modifier
                .defaultMinSize(minWidth = MIN_TOUCH_TARGET, minHeight = MIN_TOUCH_TARGET)
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(top = TandemSpacing.small, bottom = TandemSpacing.extraSmall),
    )
}
