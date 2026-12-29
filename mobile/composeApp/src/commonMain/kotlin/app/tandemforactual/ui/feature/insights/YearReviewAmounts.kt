@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TandemSpacing

/** An amount on one line at [size], shrinking as far as it must, so that it never breaks between its digits. */
@Composable
internal fun YearReviewOneLine(
    text: String,
    size: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight? = null,
    textAlign: TextAlign = TextAlign.Unspecified,
    family: FontFamily? = null,
) {
    BasicText(
        text,
        modifier,
        style =
            LocalTextStyle.current.merge(
                TextStyle(
                    color = color,
                    fontSize = size,
                    fontWeight = weight,
                    fontFamily = family,
                    textAlign = textAlign,
                    fontFeatureSettings = TABULAR_NUMERALS,
                ),
            ),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(SMALLEST_AMOUNT, size, AMOUNT_STEP),
    )
}

/**
 * [first] and [second] on one line while both fit whole with a gap between them, otherwise one above the other. With
 * [secondAtEnd], the second keeps to the end edge when below.
 */
@Composable
internal fun YearReviewPair(
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    secondAtEnd: Boolean = false,
) {
    Layout(
        content = {
            Box { first() }
            Box { second() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val (start, end) = measurables
        val gap = TandemSpacing.large.roundToPx()
        val width = constraints.maxWidth
        val startWidth = start.maxIntrinsicWidth(Constraints.Infinity)
        val endWidth = end.maxIntrinsicWidth(Constraints.Infinity)
        val beside = startWidth + gap + endWidth <= width
        val loose = Constraints(maxWidth = width)
        val endPlaceable = end.measure(if (beside) Constraints(maxWidth = endWidth) else loose)
        val startPlaceable = start.measure(if (beside) Constraints(maxWidth = width - gap - endPlaceable.width) else loose)
        val spacing = TandemSpacing.extraSmall.roundToPx()
        val height =
            if (beside) {
                maxOf(startPlaceable.height, endPlaceable.height)
            } else {
                startPlaceable.height + spacing + endPlaceable.height
            }
        layout(width, height) {
            val endX = if (beside || secondAtEnd) width - endPlaceable.width else 0
            startPlaceable.placeRelative(0, if (beside) (height - startPlaceable.height) / 2 else 0)
            endPlaceable.placeRelative(endX, if (beside) (height - endPlaceable.height) / 2 else height - endPlaceable.height)
        }
    }
}

/** How wide [text] is on one line in [style]. */
@Composable
internal fun yearReviewTextWidth(
    text: String,
    style: TextStyle,
): Dp {
    val measured = LocalTextStyle.current.merge(style.copy(fontFeatureSettings = TABULAR_NUMERALS))
    val width = rememberTextMeasurer().measure(text, measured, softWrap = false).size.width
    return with(LocalDensity.current) { width.toDp() }
}

/** [art] beside [words] while [figure] fits next to it on one line, otherwise above them. */
@Composable
internal fun YearReviewBeside(
    figure: String,
    figureStyle: TextStyle,
    artSize: Dp,
    art: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    words: @Composable (Modifier) -> Unit,
) {
    val needed = yearReviewTextWidth(figure, figureStyle) + artSize + TandemSpacing.large
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (needed <= maxWidth) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                art()
                words(weighted())
            }
        } else {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                art()
                words(Modifier)
            }
        }
    }
}

private fun RowScope.weighted(): Modifier = Modifier.weight(1f, fill = false)

private val SMALLEST_AMOUNT = 6.sp
private val AMOUNT_STEP = 0.5.sp
