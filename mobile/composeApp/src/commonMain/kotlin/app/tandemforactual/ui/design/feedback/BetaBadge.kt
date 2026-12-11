@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.badge_beta
import org.jetbrains.compose.resources.stringResource

/** Marks a feature that is still in beta, beside its name in menus and titles. */
@Composable
internal fun BetaBadge(modifier: Modifier = Modifier) {
    val palette = tandemPalette
    val label = stringResource(Res.string.badge_beta)
    Text(
        label,
        modifier
            .clearAndSetSemantics { contentDescription = label }
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.accentSurface)
            .padding(horizontal = TandemSpacing.small, vertical = TandemSpacing.xxSmall),
        color = palette.accent,
        fontSize = TandemTypography.micro,
        lineHeight = TandemTypography.microLineHeight,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = TandemTypography.captionLetterSpacing,
    )
}
