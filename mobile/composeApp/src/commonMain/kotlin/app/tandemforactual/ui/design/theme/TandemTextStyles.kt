package app.tandemforactual.ui.design.theme

import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

/** Figures of equal width, so amounts line up in columns and don't shift as they change. */
internal const val TABULAR_NUMERALS = "tnum"

internal val TABULAR_NUMERALS_STYLE = TextStyle(fontFeatureSettings = TABULAR_NUMERALS)

/** Text roles: the size, weight and line height that go together, laid over the inherited font. */
internal object TandemTextStyles {
    val pageTitle: TextStyle
        @Composable get() = role(TandemTypography.pageTitle, FontWeight.Bold, TandemTypography.headingLineHeight)

    val sectionTitle: TextStyle
        @Composable get() = role(TandemTypography.sectionTitle, FontWeight.SemiBold)

    val cardTitle: TextStyle
        @Composable get() = role(TandemTypography.cardTitle, FontWeight.SemiBold)

    val title: TextStyle
        @Composable get() = role(TandemTypography.body, FontWeight.SemiBold)

    val rowTitle: TextStyle
        @Composable get() = role(TandemTypography.body, FontWeight.Medium)

    val body: TextStyle
        @Composable get() = role(TandemTypography.body, FontWeight.Normal, TandemTypography.bodyLineHeight)

    val compactBody: TextStyle
        @Composable get() = role(TandemTypography.compactBody, FontWeight.Normal)

    val label: TextStyle
        @Composable get() = role(TandemTypography.label, FontWeight.SemiBold)

    val caption: TextStyle
        @Composable get() = role(TandemTypography.caption, FontWeight.Normal)
}

@Composable
private fun role(
    fontSize: TextUnit,
    fontWeight: FontWeight,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextStyle = LocalTextStyle.current.merge(TextStyle(fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight))
