@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.typedUnits
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.amountFractionDigits
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberFieldSpec
import app.tandemforactual.ui.design.templates.NumberKind

/** A schedule amount typed on the keypad: the draft keeps the budget's own text, the keypad works on plain digits. */
@Composable
internal fun ScheduleMoneyField(
    state: AppState,
    id: String,
    label: String,
    draft: String,
    tone: String,
    error: String?,
    onChange: (String) -> Unit,
) {
    val digits = state.amountFractionDigits
    val signed = rememberSaveable(id) { (state.parseAmountMinorUnits(draft) ?: 0L) < 0L }
    FormNumberField(
        id,
        label,
        NumberFieldSpec(
            NumberKind.MONEY,
            digits,
            negative = signed,
            largestUnits = typedUnits(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, digits),
        ),
        value = state.parseAmountMinorUnits(draft)?.let { unitsToPlainNumber(typedUnits(it, digits), digits) },
        onValueChange = { text -> if (text == null) onChange("") else state.moneyDraft(text)?.let(onChange) },
        error = error,
        prominentTone = tone,
    )
}

private fun AppState.moneyDraft(plain: String): String? = plain.plainNumberToUnits(STORED_AMOUNT_DIGITS)?.let(::formatAmount)

/** A schedule's count, such as how often it repeats, typed on the keypad as digits only. */
@Composable
internal fun ScheduleWholeField(
    state: AppState,
    id: String,
    label: String,
    draft: String,
    integerDigits: Int,
    placeholder: String,
    error: String?,
    onChange: (String) -> Unit,
) {
    FormNumberField(
        id,
        label,
        NumberFieldSpec(NumberKind.WHOLE, 0, integerDigits = integerDigits, grouped = false),
        value = draft.takeIf { it.isNotBlank() },
        onValueChange = { onChange(it.orEmpty()) },
        placeholder = placeholder,
        error = error,
    )
}
