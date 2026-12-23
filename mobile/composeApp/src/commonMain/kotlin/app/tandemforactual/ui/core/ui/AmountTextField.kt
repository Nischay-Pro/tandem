@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.plainNumberToUnits
import app.tandemforactual.ui.core.format.unitsToPlainNumber
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.budgetMoneySpec

private fun BudgetDisplaySettings?.amountDigits(): Int = this?.currencyFractionDigits ?: STORED_AMOUNT_DIGITS

/** An amount kept as text in the budget's number format, as the number field's plain text, or null while it is empty. */
internal fun BudgetDisplaySettings?.amountFieldValue(text: String): String? =
    text.takeIf(String::isNotBlank)?.let { parseAmountMinorUnits(it, this) }?.let { unitsToPlainNumber(it, amountDigits()) }

/** The number field's plain text as an amount in the budget's number format; empty when the field is. */
internal fun BudgetDisplaySettings?.amountFieldText(value: String?): String =
    value?.plainNumberToUnits(amountDigits())?.let { formatAmount(it, this) }.orEmpty()

/** A money field on the keypad whose amount is kept as text in the budget's number format. */
@Composable
internal fun AmountTextField(
    settings: BudgetDisplaySettings?,
    id: String,
    label: String,
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    negative: Boolean = false,
    placeholder: String = formatAmount(0, settings),
) {
    FormNumberField(
        id,
        label,
        budgetMoneySpec(settings, negative),
        settings.amountFieldValue(text),
        { onTextChange(settings.amountFieldText(it)) },
        modifier,
        placeholder,
    )
}
