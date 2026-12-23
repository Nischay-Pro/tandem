@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.feedback.badgeSurface
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography

/** The small tag on a row that says what state it is in, such as Waiting. Use it instead of a message box in the list. */
@Composable
internal fun RowStatusTag(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        label,
        modifier
            .badgeSurface(color, RoundedCornerShape(TandemShapes.capsule))
            .padding(horizontal = TandemSpacing.small, vertical = TandemSpacing.xxSmall),
        color = color,
        fontSize = TandemTypography.micro,
        fontWeight = FontWeight.SemiBold,
    )
}
