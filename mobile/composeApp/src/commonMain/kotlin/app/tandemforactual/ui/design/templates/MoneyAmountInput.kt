@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette

@Composable
internal fun MoneyAmountInput(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    fractionDigits: Int = 2,
    autoFocus: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    val palette = tandemPalette
    val entered = value.isNotBlank()
    val focusRequester = remember { FocusRequester() }
    val selectAll = remember { SelectAllOnFocus() }
    val fieldValue = selectAll.value(value)
    if (autoFocus) LaunchedEffect(focusRequester) { runCatching { focusRequester.requestFocus() } }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        FieldLabel(label)
        AmountFieldShell(
            fill = if (entered) palette.accent.copy(alpha = 0.08f) else palette.surface,
            outline = if (entered) palette.accent else palette.outline,
        ) {
            BasicTextField(
                value = fieldValue,
                onValueChange = { onValueChange(selectAll.change(fieldValue, it)) },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
                    ),
                keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
                visualTransformation = amountFractionTransformation(fractionDigits),
                textStyle =
                    TextStyle(
                        color = palette.accent,
                        fontSize = TandemTypography.amountField,
                        lineHeight = TandemTypography.amountFieldLineHeight,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        fontFeatureSettings = TABULAR_NUMERALS,
                    ),
                cursorBrush = SolidColor(palette.accent),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (autoFocus) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged { selectAll.focusChanged(it.isFocused, value) }
                        .semantics { contentDescription = label },
                decorationBox = { innerTextField ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                placeholder,
                                color = palette.muted,
                                fontSize = TandemTypography.keypadNumber,
                                textAlign = TextAlign.Center,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
    }
}
