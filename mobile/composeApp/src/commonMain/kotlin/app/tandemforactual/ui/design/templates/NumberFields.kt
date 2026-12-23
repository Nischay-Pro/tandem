@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit

private val NUMBER_KEYPAD_MAX_WIDTH = 560.dp

private const val PERCENT_SIGN = "%"
private const val ZERO_PLACEHOLDER = "0"
private const val PERCENT_INTEGER_DIGITS = 3
private const val DECIMAL_INTEGER_DIGITS = 9
private const val MAX_PLAN_WHOLE_UNITS = 999_999_999L

/** The keypad of the screen and the budget's number marks, so a field only needs its own id, label and rules. */
@Immutable
internal class NumberContext(
    val keypad: NumberKeypadState,
    val separators: DecimalSeparators,
)

private val LocalNumberContext = compositionLocalOf<NumberContext?> { null }

/** An amount in the budget's currency, with the currency's own decimals. */
internal fun budgetMoneySpec(
    settings: BudgetDisplaySettings?,
    negative: Boolean = false,
): NumberFieldSpec = NumberFieldSpec(NumberKind.MONEY, settings?.currencyFractionDigits ?: STORED_AMOUNT_DIGITS, negative = negative)

/** A plain decimal such as an exchange rate or a quantity, with up to [fractionDigits] decimals and [integerDigits] before them. */
internal fun decimalSpec(
    fractionDigits: Int,
    integerDigits: Int = DECIMAL_INTEGER_DIGITS,
): NumberFieldSpec = NumberFieldSpec(NumberKind.DECIMAL, fractionDigits, integerDigits)

/** A percentage with up to two decimals, 5 being 5 %, and nothing above [largest]. */
internal fun percentSpec(largest: Int = 100): NumberFieldSpec =
    NumberFieldSpec(
        NumberKind.PERCENT,
        STORED_AMOUNT_DIGITS,
        PERCENT_INTEGER_DIGITS,
        unit = PERCENT_SIGN,
        largestUnits = largest.toLong() * BASIS_POINTS_PER_PERCENT,
    )

/** A whole percentage such as a share, 1 to [largest], with no decimal key. */
internal fun wholePercentSpec(largest: Int = 100): NumberFieldSpec =
    NumberFieldSpec(NumberKind.PERCENT, 0, PERCENT_INTEGER_DIGITS, unit = PERCENT_SIGN, largestUnits = largest.toLong())

/** A whole number such as an age, a year or a count, of at most [digits] digits, never grouped. */
internal fun wholeSpec(digits: Int): NumberFieldSpec = NumberFieldSpec(NumberKind.WHOLE, 0, digits, grouped = false)

/** An amount kept in hundredths whatever the currency, as plans keep theirs, of at most [largestWhole] whole units. */
internal fun planMoneySpec(largestWhole: Long = MAX_PLAN_WHOLE_UNITS): NumberFieldSpec =
    NumberFieldSpec(NumberKind.MONEY, STORED_AMOUNT_DIGITS, largestUnits = largestWhole * HUNDREDTHS_PER_UNIT)

/** Gives the fields below it one number keypad; the caller places it with [NumberKeypadSlot]. */
@Composable
internal fun ProvideNumberKeypad(
    separators: DecimalSeparators,
    content: @Composable (NumberKeypadState) -> Unit,
) {
    val keypad = rememberNumberKeypadState()
    val context = remember(keypad, separators) { NumberContext(keypad, separators) }
    CompositionLocalProvider(LocalNumberContext provides context) { content(keypad) }
}

/** The keypad of the nearest [ProvideNumberKeypad], opening under the fields when one is tapped. */
@Composable
internal fun NumberKeypadSlot(modifier: Modifier = Modifier) {
    val context = requireNotNull(LocalNumberContext.current)
    val reduceMotion = tandemReduceMotion
    AnimatedVisibility(
        visible = context.keypad.activeId != null,
        modifier = modifier.fillMaxWidth(),
        enter = tandemRevealEnter(reduceMotion),
        exit = tandemRevealExit(reduceMotion),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            NumberKeypad(context.keypad, Modifier.widthIn(max = NUMBER_KEYPAD_MAX_WIDTH))
        }
    }
}

/** A full-height page whose fields share one keypad that opens at its foot. */
@Composable
internal fun NumberKeypadPage(
    separators: DecimalSeparators,
    content: @Composable (NumberKeypadState) -> Unit,
) {
    ProvideNumberKeypad(separators) { keypad ->
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { content(keypad) }
            NumberKeypadSlot()
        }
    }
}

/** A number field on the keypad of the nearest [ProvideNumberKeypad]; [id] must be unique on the screen. */
@Composable
internal fun FormNumberField(
    id: String,
    label: String,
    spec: NumberFieldSpec,
    value: String?,
    onValueChange: (String?) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = ZERO_PLACEHOLDER,
    error: String? = null,
    help: String? = null,
) {
    val context = requireNotNull(LocalNumberContext.current)
    NumberField(context.keypad, id, label, spec, value, onValueChange, context.separators, modifier, placeholder, error, help)
}
