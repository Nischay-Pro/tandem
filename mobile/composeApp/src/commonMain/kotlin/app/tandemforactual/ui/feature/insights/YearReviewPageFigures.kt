@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.ProvideTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily

@Composable
internal fun YearReviewFigure(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    val family = tandemAlloFamily()
    val resolved = if (color == Color.Unspecified) yearReviewScene.content else color
    YearReviewFittedFigure(text, modifier) { size ->
        Text(
            text,
            color = resolved,
            fontSize = size,
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            lineHeight = TandemTypography.posterLineHeight,
            softWrap = false,
            maxLines = 1,
        )
    }
}

@Composable
internal fun YearReviewAmountFigure(
    state: AppState,
    amountMinor: Long,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    /** The amount whose length sets the size, where several that take turns here share one. */
    sizedByMinor: Long = amountMinor,
) {
    val reveal = rememberYearReviewReveal()
    val counted = yearReviewStagger(reveal.value, HERO_START, 1f)
    val full = state.formatCurrency(amountMinor)
    val shown = if (counted >= 1f) full else state.formatCurrency((amountMinor * counted.toDouble()).toLong())
    val resolved = if (color == Color.Unspecified) yearReviewScene.content else color
    val hidden = state.privacyModeEnabled
    val described = if (hidden) Modifier else Modifier.clearAndSetSemantics { contentDescription = full }
    val family = tandemAlloFamily()
    val sizing = yearReviewSizingText(hidden, state.formatCurrency(sizedByMinor))
    YearReviewFittedFigure(sizing, modifier.then(described)) { size ->
        ProvideTextStyle(TextStyle(fontFamily = family)) {
            PrivacyAmountText(
                shown,
                privacyModeEnabled = hidden,
                color = resolved,
                fontSize = size,
                fontWeight = FontWeight.Medium,
                fractionDigits = state.currencyFractionDigitsForDisplay,
                revealOnOneLine = true,
            )
        }
    }
}

/** What an amount is sized by: hidden, a stand-in, so that its mask says nothing about how long it is. */
internal fun yearReviewSizingText(
    hidden: Boolean,
    amount: String,
): String = if (hidden) HIDDEN_FIGURE_STAND_IN else amount

/** Sizes a poster figure so [text] fills at most the width it has, on one line. */
@Composable
private fun YearReviewFittedFigure(
    text: String,
    modifier: Modifier,
    content: @Composable (TextUnit) -> Unit,
) {
    val largest =
        if (LocalYearReviewPage.current?.compact == true) TandemTypography.posterFigureCompact else TandemTypography.posterFigure
    val measurer = rememberTextMeasurer()
    val style =
        LocalTextStyle.current.merge(
            TextStyle(fontFamily = tandemAlloFamily(), fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR_NUMERALS),
        )
    BoxWithConstraints(modifier) {
        val available = constraints.maxWidth
        val size =
            remember(text, style, measurer, available, largest) {
                yearReviewFitSize(largest.value, available) {
                    measurer.measure(text, style.copy(fontSize = it.sp), softWrap = false).size.width
                }
            }
        content(size.sp)
    }
}

/**
 * The largest size up to [largest] at which [width] stays within [available]. It is measured again after each step, as
 * large system text doesn't grow in proportion to its size.
 */
internal fun yearReviewFitSize(
    largest: Float,
    available: Int,
    width: (Float) -> Int,
): Float {
    var size = largest
    repeat(FIT_STEPS) {
        val needed = width(size)
        if (needed <= available) return size
        size *= FIT_SLACK * available / needed
    }
    return size
}

private const val FIT_SLACK = 0.96f
private const val FIT_STEPS = 6
private const val HIDDEN_FIGURE_STAND_IN = "8,888,888.88"
