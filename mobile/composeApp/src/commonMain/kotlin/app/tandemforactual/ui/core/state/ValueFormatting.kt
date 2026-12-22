@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.state
import androidx.compose.foundation.layout.size
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.CalendarDate
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.format.formatSignedCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.format.typedAmountDigits

internal fun AppState.formatCurrency(minorUnits: Long): String = formatCurrency(minorUnits, budgetDisplaySettings)

internal fun AppState.maskAmount(formatted: String): String = if (privacyModeEnabled) HIDDEN_AMOUNT else formatted

internal fun AppState.maskedCurrency(minorUnits: Long): String = maskAmount(formatCurrency(minorUnits))

internal fun AppState.maskedSignedCurrency(minorUnits: Long): String = maskAmount(formatSignedCurrency(minorUnits))

internal val AppState.currencyFractionDigitsForDisplay: Int
    get() =
        budgetDisplaySettings?.let { settings ->
            if (settings.hideFraction) 0 else settings.currencyFractionDigits
        } ?: 2

/** How many decimals the keypad types in the budget's currency. */
internal val AppState.amountFractionDigits: Int get() = typedAmountDigits(budgetDisplaySettings?.currencyFractionDigits ?: 2)

internal fun AppState.formatAmount(minorUnits: Long): String = formatAmount(minorUnits, budgetDisplaySettings)

internal fun AppState.formatSignedCurrency(minorUnits: Long): String = formatSignedCurrency(minorUnits, budgetDisplaySettings)

internal fun AppState.parseAmountMinorUnits(value: String): Long? = parseAmountMinorUnits(value, budgetDisplaySettings)

internal fun formatLiveDate(value: String?): String = formatLiveDate(value, ENGLISH_TRANSACTION_DATE_LABELS.undated)

internal fun formatLiveDate(
    value: String?,
    undatedLabel: String,
): String {
    val parts = value?.split('-')
    val year = parts?.getOrNull(0)?.toIntOrNull()
    val month = parts?.getOrNull(1)?.toIntOrNull()
    val day = parts?.getOrNull(2)?.take(2)?.toIntOrNull()
    return if (year != null && month != null && day != null) {
        formatDate(CalendarDate(year, month, day))
    } else {
        value ?: undatedLabel
    }
}
