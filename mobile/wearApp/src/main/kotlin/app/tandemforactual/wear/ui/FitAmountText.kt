@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.wear.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign

/** An amount on one line that shrinks to fit the screen instead of being cut off. */
@Composable
fun FitAmountText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    BasicText(
        text,
        modifier,
        style = style.merge(TextStyle(color = color, textAlign = textAlign)),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * MIN_SCALE, maxFontSize = style.fontSize),
    )
}

private const val MIN_SCALE = 0.4f
