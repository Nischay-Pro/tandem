@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.core.format.LocalAppLocale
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
    val previousText = remember { mutableStateOf(value) }
    val synced =
        rememberSyncedStringField(value, onValueChange) { external ->
            selectAll.focusChanged(false, external)
            previousText.value = external
        }
    val state = synced.state
    LaunchedEffect(state, selectAll) {
        snapshotFlow { state.text.toString() to state.selection }
            .collect { (text, selection) ->
                if (state.text.toString() != text || state.selection != selection) return@collect
                val prev = previousText.value
                val current = selectAll.value(prev)
                if (text != prev || selection != current.selection) {
                    selectAll.change(current, TextFieldValue(text, selection))
                    previousText.value = text
                    val updated = selectAll.value(text)
                    if (updated.selection != selection && updated.text == state.text.toString()) {
                        state.edit { this.selection = updated.selection }
                    }
                }
            }
    }
    TextFieldCardFrame(
        label,
        state,
        options.copy(
            onFocusedChange = { focused ->
                val current = state.text.toString()
                previousText.value = current
                selectAll.focusChanged(focused, current)
                if (focused && current.isNotEmpty()) {
                    state.edit { selectAll() }
                }
                options.onFocusedChange?.invoke(focused)
            },
        ),
    ) { field ->
        StateTextField(state, options, field, synced.flushPending)
    }
}

@Composable
private fun PlainTextFieldCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions,
) {
    val synced = rememberSyncedStringField(value, onValueChange)
    TextFieldCardFrame(label, synced.state, options) { field ->
        StateTextField(synced.state, options, field, synced.flushPending)
    }
}

/** The same field holding a [TextFieldValue], for callers that move the cursor themselves. */
@Composable
internal fun TextFieldCard(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    options: TextFieldOptions = TextFieldOptions(),
) {
    val synced = rememberSyncedValueField(value, onValueChange)
    TextFieldCardFrame(label, synced.state, options) { field ->
        StateTextField(synced.state, options, field, synced.flushPending)
    }
}

@Composable
private fun StateTextField(
    state: TextFieldState,
    options: TextFieldOptions,
    field: TextFieldParts,
    flushPending: () -> Unit,
) {
    val keyboardOptions = textFieldKeyboardOptions(options)
    val onKeyboardAction = textFieldKeyboardActionHandler(options, keyboardOptions.imeAction, flushPending)
    if (options.isSecret) {
        BasicSecureTextField(
            state = state,
            enabled = options.enabled,
            textObfuscationMode = if (field.secretRevealed) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            textStyle = field.textStyle,
            cursorBrush = field.cursorBrush,
            modifier = field.modifier,
            decorator = field.decorator,
        )
    } else {
        BasicTextField(
            state = state,
            enabled = options.enabled,
            lineLimits = if (options.singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            outputTransformation = field.outputTransformation,
            textStyle = field.textStyle,
            cursorBrush = field.cursorBrush,
            modifier = field.modifier,
            decorator = field.decorator,
        )
    }
}

private class TextFieldParts(
    val modifier: Modifier,
    val textStyle: TextStyle,
    val cursorBrush: Brush,
    val secretRevealed: Boolean,
    val outputTransformation: OutputTransformation?,
    val decorator: TextFieldDecorator,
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
    state: TextFieldState,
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
        endsInButton = options.onClear != null,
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
                secretRevealed = secretRevealed,
                outputTransformation = textFieldOutputTransformation(options),
                decorator =
                    TextFieldDecorator { innerTextField ->
                        TextFieldDecoration(
                            state.text.isEmpty(),
                            label,
                            options,
                            SecretToggle(secretRevealed) { secretRevealed = !secretRevealed },
                            innerTextField,
                        )
                    },
            ),
        )
    }
}

/** A large field or one shown with a currency or fraction digits holds an amount, drawn with figures of equal width. */
private val TextFieldOptions.holdsAmount: Boolean
    get() = large || !currencySymbol.isNullOrBlank() || amountFractionDigits != null

/** Amount and number fields select their value on focus, as Actual's amount inputs do. */
internal val TextFieldOptions.selectsAllOnFocus: Boolean
    get() = !isSecret && (holdsAmount || keyboardOptions?.keyboardType in numberKeyboards)

private val numberKeyboards = setOf(KeyboardType.Decimal, KeyboardType.Number)

private fun textFieldOutputTransformation(options: TextFieldOptions): OutputTransformation? =
    when {
        options.isSecret -> {
            null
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
            null
        }
    }

private class SecretToggle(
    val revealed: Boolean,
    val onToggle: () -> Unit,
)

/** Leading icon, placeholder, input and secret toggle around a text field. */
@Composable
private fun TextFieldDecoration(
    isEmpty: Boolean,
    label: String,
    options: TextFieldOptions,
    secret: SecretToggle,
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
            if (isEmpty && options.placeholder.isNotEmpty()) {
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
        options.onClear?.let { ClearFieldButton(isEmpty, label, it) }
        if (options.isSecret) {
            val language = LocalAppLocale.current.substringBefore('-').substringBefore('_')
            val revealLabel =
                stringResource(
                    if (secret.revealed) Res.string.field_hide_secret else Res.string.field_show_secret,
                    labelInSentence(label, language),
                )
            TandemIconButton(
                if (secret.revealed) Lucide.EyeOff else Lucide.Eye,
                revealLabel,
                sizeDp = 32,
                iconSizeDp = 18,
                tint = palette.muted,
                onClick = secret.onToggle,
            )
        }
    }
}

/** Empties a field that offers clearing, shown once it holds text. */
@Composable
private fun ClearFieldButton(
    isEmpty: Boolean,
    label: String,
    onClear: () -> Unit,
) {
    if (isEmpty) return
    TandemIconButton(
        Lucide.X,
        stringResource(Res.string.field_clear, label),
        sizeDp = 32,
        iconSizeDp = 18,
        tint = tandemPalette.muted,
        onClick = onClear,
    )
}
