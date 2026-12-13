@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.CARET_BLINKS
import app.tandemforactual.ui.core.CARET_BLINK_MILLIS
import app.tandemforactual.ui.design.money.amountAnnotatedString
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.templates_amount_description
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TransactionAmountField(
    amount: String,
    amountMinorUnits: Long,
    transactionType: String,
    neutralDisplay: Boolean = false,
    showCursor: Boolean = false,
    fractionDigits: Int = 2,
    onShowKeypad: () -> Unit,
    amountColorOverride: Color? = null,
) {
    val palette = tandemPalette
    val entered = amountMinorUnits != 0L
    val amountColor =
        amountColorOverride ?: if (neutralDisplay) {
            palette.text
        } else {
            transactionTypeColor(transactionType, palette)
        }
    val outline = if (entered && !neutralDisplay) amountColor else palette.outline
    val fill = if (entered && !neutralDisplay) amountColor.copy(alpha = 0.08f) else palette.surface
    val display = amount.ifBlank { "0.00" }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val caretShown = rememberCaretShown(blinking = showCursor && !tandemReduceMotion, restartKey = display)
    val description = stringResource(Res.string.templates_amount_description, display)
    AmountFieldShell(
        fill = fill,
        outline = outline,
        onClick = onShowKeypad,
    ) {
        Text(
            amountAnnotatedString(display, fractionDigits),
            style = tabularTextStyle,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = description }
                    .drawWithContent {
                        drawContent()
                        val caret = textLayout?.getCursorRect(display.length)
                        if (showCursor && caret != null) {
                            val inset = 3.dp.toPx()
                            drawLine(
                                color = palette.text.copy(alpha = if (caretShown.value) 1f else CARET_DIM_ALPHA),
                                start = Offset(caret.left, caret.top + inset),
                                end = Offset(caret.left, caret.bottom - inset),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    },
            color = amountColor,
            fontSize = TandemTypography.amountField,
            lineHeight = TandemTypography.amountFieldLineHeight,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            onTextLayout = { textLayout = it },
        )
    }
}

private const val CARET_DIM_ALPHA = 0.45f

/** Blinks between shown and dimmed, then rests shown until [restartKey] changes, so an idle field stops redrawing. */
@Composable
internal fun rememberCaretShown(
    blinking: Boolean,
    restartKey: Any,
): State<Boolean> {
    val shown = remember { mutableStateOf(true) }
    LaunchedEffect(blinking, restartKey) {
        shown.value = true
        if (!blinking) return@LaunchedEffect
        repeat(CARET_BLINKS) {
            delay(CARET_BLINK_MILLIS)
            shown.value = !shown.value
        }
        shown.value = true
    }
    return shown
}
