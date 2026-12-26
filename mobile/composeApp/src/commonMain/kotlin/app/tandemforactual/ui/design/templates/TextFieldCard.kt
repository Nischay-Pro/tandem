@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.core.format.labelInSentence
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.field_clear
import app.tandemforactual.ui.generated.resources.field_hide_secret
import app.tandemforactual.ui.generated.resources.field_show_secret
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TextFieldCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions = TextFieldOptions(),
) {
    if (options.selectsAllOnFocus) {
        NumberTextFieldCard(label, value, onValueChange, options)
    } else {
        PlainTextFieldCard(label, value, onValueChange, options)
    }
}

/** A number field: focusing it selects the whole value, so typing replaces a prefilled amount. */
@Composable
private fun NumberTextFieldCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions,
) {
    val selectAll = remember { SelectAllOnFocus() }
    val fieldValue = selectAll.value(value)
    TextFieldCard(
        label,
        fieldValue,
        { onValueChange(selectAll.change(fieldValue, it)) },
        options.copy(
            onFocusedChange = { focused ->
                selectAll.focusChanged(focused, value)
                options.onFocusedChange?.invoke(focused)
            },
        ),
    )
}

@Composable
private fun PlainTextFieldCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions,
) = TextFieldCardFrame(label, value, options) { field ->
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = options.enabled,
        singleLine = options.singleLine,
        keyboardOptions = textFieldKeyboardOptions(options),
        keyboardActions = textFieldKeyboardActions(options),
        visualTransformation = field.visualTransformation,
        textStyle = field.textStyle,
        cursorBrush = field.cursorBrush,
        modifier = field.modifier,
        decorationBox = field.decorationBox,
    )
}

/** The same field holding a [TextFieldValue], for callers that move the cursor themselves. */
@Composable
internal fun TextFieldCard(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    options: TextFieldOptions = TextFieldOptions(),
) = TextFieldCardFrame(label, value.text, options) { field ->
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = options.enabled,
        singleLine = options.singleLine,
        keyboardOptions = textFieldKeyboardOptions(options),
        keyboardActions = textFieldKeyboardActions(options),
        visualTransformation = field.visualTransformation,
        textStyle = field.textStyle,
        cursorBrush = field.cursorBrush,
        modifier = field.modifier,
        decorationBox = field.decorationBox,
    )
}

private class TextFieldParts(
    val modifier: Modifier,
    val textStyle: TextStyle,
    val cursorBrush: Brush,
    val visualTransformation: VisualTransformation,
    val decorationBox: @Composable (@Composable () -> Unit) -> Unit,
)

/** A search field in a cramped page has no label line, so an empty one shows its label as the placeholder. */
@Composable
private fun searchOptionsInCrampedPage(
    label: String,
    options: TextFieldOptions,
): TextFieldOptions =
    if (options.searchField && keyboardCrampsPage() && options.placeholder.isBlank()) options.copy(placeholder = label) else options

@Composable
private fun TextFieldCardFrame(
    label: String,
    text: String,
    frameOptions: TextFieldOptions,
    field: @Composable (TextFieldParts) -> Unit,
) {
    val options = searchOptionsInCrampedPage(label, frameOptions)
    val palette = tandemPalette
    var secretRevealed by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val multiline = !options.singleLine
    val focusRequester = remember { FocusRequester() }
    FocusOnOpen(focusRequester, 0L, options.autoFocus, Unit)
    FieldFrame(
        label,
        large = options.large,
        minHeight = 96.dp.takeIf { multiline && !options.large },
        verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically,
        focused = isFocused,
        compactEnd = options.isSecret && !options.large,
        compactWhenCramped = options.searchField,
    ) {
        field(
            TextFieldParts(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (multiline && !options.large) Modifier.defaultMinSize(minHeight = 72.dp) else Modifier)
                        .then(if (options.autoFocus) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged { focusState ->
                            isFocused = focusState.isFocused
                            options.onFocusedChange?.invoke(focusState.isFocused)
                        }.semantics { contentDescription = label },
                textStyle =
                    TextStyle(
                        color = palette.text,
                        fontSize = if (options.large) TandemTypography.amount else TandemTypography.action,
                        lineHeight = if (options.large) TandemTypography.largeInputLineHeight else TandemTypography.bodyLineHeight,
                        fontWeight = if (options.large) FontWeight.SemiBold else FontWeight.Normal,
                        fontFamily = if (options.monospace) FontFamily.Monospace else null,
                        textAlign = options.textAlign,
                        fontFeatureSettings = if (options.holdsAmount) TABULAR_NUMERALS else null,
                    ),
                cursorBrush = SolidColor(palette.accent),
                visualTransformation = textFieldVisualTransformation(options, secretRevealed),
                decorationBox = { innerTextField ->
                    TextFieldDecoration(text, label, options, secretRevealed, { secretRevealed = !secretRevealed }, innerTextField)
                },
            ),
        )
    }
}

/** The keyboard for a field: a secret one without suggestions, and a Done key when Enter submits the form. */
internal fun textFieldKeyboardOptions(options: TextFieldOptions): KeyboardOptions {
    val base =
        options.keyboardOptions ?: if (options.isSecret) {
            KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = options.secretKeyboardType,
            )
        } else {
            KeyboardOptions.Default
        }
    return if (options.onSubmit != null && options.keyboardOptions == null) base.copy(imeAction = ImeAction.Done) else base
}

private fun textFieldKeyboardActions(options: TextFieldOptions): KeyboardActions {
    val submit = options.onSubmit ?: return options.keyboardActions ?: KeyboardActions.Default
    return KeyboardActions(onDone = { submit() }, onGo = { submit() }, onSearch = { submit() })
}

/** A large field or one shown with a currency or fraction digits holds an amount, drawn with figures of equal width. */
private val TextFieldOptions.holdsAmount: Boolean
    get() = large || !currencySymbol.isNullOrBlank() || amountFractionDigits != null

/** Amount and number fields select their value on focus, as Actual's amount inputs do. */
internal val TextFieldOptions.selectsAllOnFocus: Boolean
    get() = !isSecret && (holdsAmount || keyboardOptions?.keyboardType in numberKeyboards)

private val numberKeyboards = setOf(KeyboardType.Decimal, KeyboardType.Number)

private fun textFieldVisualTransformation(
    options: TextFieldOptions,
    secretRevealed: Boolean,
): VisualTransformation =
    when {
        options.isSecret && secretRevealed -> {
            VisualTransformation.None
        }

        options.isSecret -> {
            PasswordVisualTransformation()
        }

        !options.currencySymbol.isNullOrBlank() -> {
            currencySymbolTransformation(
                options.currencySymbol,
                options.currencySymbolAfter,
                options.currencySymbolSpace,
                options.amountFractionDigits ?: 0,
            )
        }

        options.amountFractionDigits != null -> {
            amountFractionTransformation(options.amountFractionDigits)
        }

        else -> {
            VisualTransformation.None
        }
    }

/** Leading icon, placeholder, input and secret toggle around a text field. */
@Composable
private fun TextFieldDecoration(
    value: String,
    label: String,
    options: TextFieldOptions,
    secretRevealed: Boolean,
    onToggleSecret: () -> Unit,
    innerTextField: @Composable () -> Unit,
) {
    val palette = tandemPalette
    Row(verticalAlignment = if (options.singleLine) Alignment.CenterVertically else Alignment.Top) {
        options.leadingIcon?.let { icon ->
            Icon(
                icon,
                contentDescription = options.leadingIconDescription,
                modifier = Modifier.padding(end = TandemSpacing.small).size(TandemIconSize.medium),
                tint = options.leadingIconTint ?: palette.muted,
            )
        }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty() && options.placeholder.isNotEmpty()) {
                Text(
                    options.placeholder,
                    modifier = Modifier.fillMaxWidth(),
                    color = palette.muted,
                    fontSize = if (options.large) TandemTypography.keypadNumber else TandemTypography.body,
                    lineHeight = if (options.large) TandemTypography.largeInputLineHeight else TandemTypography.bodyLineHeight,
                    textAlign = options.textAlign,
                    style = if (options.holdsAmount) tabularTextStyle else LocalTextStyle.current,
                )
            }
            innerTextField()
        }
        options.onClear?.let { ClearFieldButton(value, label, it) }
        if (options.isSecret) {
            TandemIconButton(
                if (secretRevealed) Lucide.EyeOff else Lucide.Eye,
                stringResource(if (secretRevealed) Res.string.field_hide_secret else Res.string.field_show_secret, labelInSentence(label)),
                sizeDp = 32,
                iconSizeDp = 18,
                tint = palette.muted,
            ) { onToggleSecret() }
        }
    }
}

/** Empties a field that offers clearing, shown once it holds text. */
@Composable
private fun ClearFieldButton(
    value: String,
    label: String,
    onClear: () -> Unit,
) {
    if (value.isEmpty()) return
    TandemIconButton(
        Lucide.X,
        stringResource(Res.string.field_clear, label),
        sizeDp = 32,
        iconSizeDp = 18,
        tint = tandemPalette.muted,
        onClick = onClear,
    )
}
