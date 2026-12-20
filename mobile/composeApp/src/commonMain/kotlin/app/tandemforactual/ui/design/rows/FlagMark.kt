@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.FLAG_TEST_TAG
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette

/** A flag drawn at a fixed [size] whatever the font scale, hidden from screen readers since the row already names the country. */
@Composable
internal fun FlagGlyph(
    code: String,
    size: Dp,
) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Text(
        flagEmoji(code),
        Modifier.clearAndSetSemantics { testTag = FLAG_TEST_TAG },
        fontSize = fontSize,
        lineHeight = fontSize,
        textAlign = TextAlign.Center,
    )
}

/** The flag on the same tile a list row leads with, for cards that lay out their own row; [fallback] when [code] has no flag. */
@Composable
internal fun FlagTile(
    code: String?,
    fallback: ImageVector,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.medium)
    Box(
        Modifier
            .size(TandemLayout.listRowLeadingSize)
            .clip(shape)
            .tileOutline(shape)
            .background(palette.raised),
        contentAlignment = Alignment.Center,
    ) {
        if (code != null && flagEmoji(code).isNotEmpty()) {
            FlagGlyph(code, TandemLayout.listRowFlagSize)
        } else {
            Icon(fallback, null, Modifier.size(TandemLayout.listRowIconSize), tint = palette.accent)
        }
    }
}

@Composable
internal fun Modifier.tileOutline(shape: Shape): Modifier =
    if (tandemPalette.highContrast) border(1.dp, tandemPalette.outline, shape) else this
