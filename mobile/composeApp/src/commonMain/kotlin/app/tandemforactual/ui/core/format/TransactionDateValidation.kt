package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.format.IsoCalendar.DATE_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.DAY_START
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_LENGTH
import app.tandemforactual.ui.core.format.IsoCalendar.MONTH_START
import app.tandemforactual.ui.core.format.IsoCalendar.YEAR_LENGTH
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_date_before_minimum
import app.tandemforactual.ui.generated.resources.transactions_date_confirm_future
import app.tandemforactual.ui.generated.resources.transactions_date_invalid

internal const val MIN_TRANSACTION_DATE = "1995-01-01"
internal const val TRANSACTION_DATE_CONFIRMATION_YEARS = 10

internal enum class TransactionDateValidationStatus {
    VALID,
    INVALID,
    BEFORE_MINIMUM,
    CONFIRMATION_REQUIRED,
}

internal data class TransactionDateValidation(
    val status: TransactionDateValidationStatus,
    val date: String? = null,
)

/** Validates the shared create and edit transaction date policy against the device's current date. */
internal fun validateTransactionDate(
    value: String,
    today: String,
    confirmedFutureDate: String? = null,
): TransactionDateValidation {
    val date = normalizeTransactionDate(value) ?: return TransactionDateValidation(TransactionDateValidationStatus.INVALID)
    val currentDate = normalizeTransactionDate(today) ?: return TransactionDateValidation(TransactionDateValidationStatus.INVALID)
    val confirmationBoundary = addCalendarYears(currentDate, TRANSACTION_DATE_CONFIRMATION_YEARS)

    return when {
        date < MIN_TRANSACTION_DATE -> {
            TransactionDateValidation(TransactionDateValidationStatus.BEFORE_MINIMUM, date)
        }

        date > confirmationBoundary && confirmedFutureDate != date -> {
            TransactionDateValidation(TransactionDateValidationStatus.CONFIRMATION_REQUIRED, date)
        }

        else -> {
            TransactionDateValidation(TransactionDateValidationStatus.VALID, date)
        }
    }
}

internal fun transactionDateValidationMessage(validation: TransactionDateValidation): UiText? =
    when (validation.status) {
        TransactionDateValidationStatus.VALID -> {
            null
        }

        TransactionDateValidationStatus.INVALID -> {
            uiText(Res.string.transactions_date_invalid)
        }

        TransactionDateValidationStatus.BEFORE_MINIMUM -> {
            uiText(Res.string.transactions_date_before_minimum, displayTransactionDate(MIN_TRANSACTION_DATE))
        }

        TransactionDateValidationStatus.CONFIRMATION_REQUIRED -> {
            uiText(Res.string.transactions_date_confirm_future)
        }
    }

internal fun normalizeTransactionDate(value: String): String? {
    val text = value.trim()
    if (!Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(text)) return null
    val year = text.substring(0, YEAR_LENGTH).toIntOrNull() ?: return null
    val month = text.substring(MONTH_START, MONTH_LENGTH).toIntOrNull() ?: return null
    val day = text.substring(DAY_START, DATE_LENGTH).toIntOrNull() ?: return null
    if (year == 0 || month !in 1..IsoCalendar.MONTHS_PER_YEAR) return null
    return text.takeIf { day in 1..daysInMonth(year, month) }
}

private fun addCalendarYears(
    isoDate: String,
    years: Int,
): String {
    val (year, month, day) =
        checkNotNull(normalizeTransactionDate(isoDate)).let { normalizedDate ->
            Triple(
                normalizedDate.substring(0, YEAR_LENGTH).toInt(),
                normalizedDate.substring(MONTH_START, MONTH_LENGTH).toInt(),
                normalizedDate.substring(DAY_START, DATE_LENGTH).toInt(),
            )
        }
    val targetYear = year + years
    if (targetYear > IsoCalendar.MAX_YEAR) return "9999-12-31"
    val targetDay = minOf(day, daysInMonth(targetYear, month))
    return transactionIsoDate(targetYear, month, targetDay)
}
