package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AMOUNT_SIGN_CHARACTERS
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.roundForDisplay
import app.tandemforactual.ui.core.format.transactionAmountInputError
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_amount_decimals
import app.tandemforactual.ui.generated.resources.automation_amount_missing
import app.tandemforactual.ui.generated.resources.automation_amount_sign
import app.tandemforactual.ui.generated.resources.automation_amount_whole
import app.tandemforactual.ui.generated.resources.automation_amount_zero
import app.tandemforactual.ui.generated.resources.session_amount_largest

/**
 * The amount in minor units, read with the app's strict parser; the sign must be given, `-` for money out. More decimals than
 * the budget's currency has are refused.
 */
internal fun automationAmount(
    text: String?,
    settings: BudgetDisplaySettings?,
): Long {
    val value = signedAmountText(text)
    val amount =
        parseAmountMinorUnits(value, settings)?.takeIf { roundForDisplay(it, settings?.currencyFractionDigits ?: 2) == it }
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, transactionAmountInputError(value, settings))
    return checkedAmount(amount, settings)
}

private fun signedAmountText(text: String?): String {
    val value = automationInput(text) ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    if (value.first() !in AMOUNT_SIGN_CHARACTERS) {
        throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
    }
    return value
}

private val PLAIN_AMOUNT = Regex("""^([+-])(\d{1,12})(?:\.(\d{1,6}))?$""")

/** A signed amount written with a dot, such as "-12.4"; more decimals than the budget's currency has are refused. */
internal fun automationPlainAmount(
    text: String?,
    settings: BudgetDisplaySettings?,
): Long {
    val (sign, whole, fraction) = plainAmountMatch(text).destructured
    val digits = (settings?.currencyFractionDigits ?: 2).coerceIn(0, 2)
    val kept = fraction.trimEnd('0')
    if (kept.length > digits) {
        throw AutomationException(
            AutomationErrorCode.AMOUNT,
            if (digits == 0) {
                uiText(Res.string.automation_amount_whole)
            } else {
                pluralUiText(Res.plurals.automation_amount_decimals, digits, digits)
            },
        )
    }
    val magnitude = whole.toLong() * HUNDREDTHS_PER_UNIT + kept.padEnd(2, '0').toLong()
    return checkedAmount(if (sign == "-") -magnitude else magnitude, settings)
}

private fun plainAmountMatch(text: String?): MatchResult {
    val value =
        automationInput(text)?.replace('−', '-')
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_missing))
    return PLAIN_AMOUNT.matchEntire(value)
        ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_sign))
}

private fun checkedAmount(
    amount: Long,
    settings: BudgetDisplaySettings?,
): Long {
    if (amount == 0L) throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_amount_zero))
    if (amount == Long.MIN_VALUE || kotlin.math.abs(amount) > MAX_TRANSACTION_AMOUNT_MINOR_UNITS) {
        throw AutomationException(
            AutomationErrorCode.AMOUNT,
            uiText(Res.string.session_amount_largest, formatCurrency(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, settings)),
        )
    }
    return amount
}

/** A transfer's amount without a sign moves money out of the account, to the account it's transferred to. */
internal fun AutomationTransactionInput.signedForTransfer(): AutomationTransactionInput {
    val text = automationInput(amount)
    if (automationInput(transferTo) == null || text == null || text.first() in AMOUNT_SIGN_CHARACTERS) return this
    return copy(amount = "-$text")
}
