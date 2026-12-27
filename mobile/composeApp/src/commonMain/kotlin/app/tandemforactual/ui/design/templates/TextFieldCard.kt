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
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.Icon
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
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
import kotlinx.coroutines.flow.drop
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
    val state = rememberSyncedTextFieldState(value, onValueChange)
    LaunchedEffect(state, selectAll) {
        snapshotFlow { state.text.toString() to state.selection }
            .drop(1)
            .collect { (text, selection) ->
                val expected = selectAll.value(text)
                if (selection != expected.selection) {
                    selectAll.change(expected, TextFieldValue(text, selection))
                    val updated = selectAll.value(text)
                    if (updated.selection != selection && updated.text == state.text.toString()) {
                        state.edit { this.selection = updated.selection }
                    }
                }
            }
    }
    TextFieldCardFrame(
        label,
        value,
        options.copy(
            onFocusedChange = { focused ->
                selectAll.focusChanged(focused, state.text.toString())
                if (focused && state.text.isNotEmpty()) {
                    state.edit { selectAll() }
                }
                options.onFocusedChange?.invoke(focused)
            },
        ),
    ) { field ->
        StateTextField(state, options, field)
    }
}

@Composable
private fun PlainTextFieldCard(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: TextFieldOptions,
) {
    val state = rememberSyncedTextFieldState(value, onValueChange)
    TextFieldCardFrame(label, value, options) { field ->
        StateTextField(state, options, field)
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
    val state = rememberSyncedTextFieldValueState(value, onValueChange)
    TextFieldCardFrame(label, value.text, options) { field ->
        StateTextField(state, options, field)
    }
}

@Composable
private fun StateTextField(
    state: TextFieldState,
    options: TextFieldOptions,
    field: TextFieldParts,
) {
    val keyboardOptions = textFieldKeyboardOptions(options)
    val onKeyboardAction = textFieldKeyboardActionHandler(options, keyboardOptions.imeAction)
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

/** Bridges a controlled [value]/[onValueChange] string pair to a Compose [TextFieldState]. */
@Composable
internal fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText = value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .drop(1)
            .collect { text ->
                if (text != latestValue) {
                    latestOnValueChange(text)
                }
            }
    }
    return state
}

/** Bridges a controlled [TextFieldValue]/[onValueChange] pair to a Compose [TextFieldState]. */
@Composable
internal fun rememberSyncedTextFieldValueState(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText = value.text, initialSelection = value.selection)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(value.text, value.selection) {
        val currentText = state.text.toString()
        val targetSelection =
            TextRange(
                value.selection.start.coerceIn(0, value.text.length),
                value.selection.end.coerceIn(0, value.text.length),
            )
        if (currentText != value.text || state.selection != targetSelection) {
            state.edit {
                if (asCharSequence().toString() != value.text) {
                    replace(0, length, value.text)
                }
                selection = targetSelection
            }
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() to state.selection }
            .drop(1)
            .collect { (text, selection) ->
                if (text != latestValue.text || selection != latestValue.selection) {
                    latestOnValueChange(TextFieldValue(text, selection))
                }
            }
    }
    return state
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
                secretRevealed = secretRevealed,
                outputTransformation = textFieldOutputTransformation(options),
                decorator =
                    TextFieldDecorator { innerTextField ->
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

private fun textFieldKeyboardActionHandler(
    options: TextFieldOptions,
    imeAction: ImeAction,
): KeyboardActionHandler? {
    options.onSubmit?.let { submit -> return KeyboardActionHandler { submit() } }
    val actions = options.keyboardActions ?: return null
    val action =
        when (imeAction) {
            ImeAction.Done -> actions.onDone
            ImeAction.Go -> actions.onGo
            ImeAction.Search -> actions.onSearch
            ImeAction.Send -> actions.onSend
            ImeAction.Next -> actions.onNext
            ImeAction.Previous -> actions.onPrevious
            else -> null
        }
    return action?.let { callback ->
        KeyboardActionHandler {
            with(KEYBOARD_ACTION_SCOPE) { callback() }
        }
    }
}

private val KEYBOARD_ACTION_SCOPE =
    object : KeyboardActionScope {
        override fun defaultKeyboardAction(imeAction: ImeAction) = Unit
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
            val language = LocalLocale.current.language
            TandemIconButton(
                if (secretRevealed) Lucide.EyeOff else Lucide.Eye,
                stringResource(if (secretRevealed) Res.string.field_hide_secret else Res.string.field_show_secret, labelInSentence(label, language)),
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
