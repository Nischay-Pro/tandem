package app.tandemforactual.ui.core.format

internal const val MONTH_NAME_REFERENCE_YEAR = 2000

internal expect fun platformFormatMonth(
    year: Int,
    month: Int,
    abbreviated: Boolean,
): String

internal expect fun platformFormatMonthName(
    month: Int,
    abbreviated: Boolean,
): String

internal fun formatMonth(
    year: Int,
    month: Int,
): String = platformFormatMonth(year, month, abbreviated = false)

internal fun formatShortMonth(
    year: Int,
    month: Int,
): String = platformFormatMonth(year, month, abbreviated = true)

internal fun formatMonthName(month: Int): String = platformFormatMonthName(month, abbreviated = false)

internal fun formatShortMonthName(month: Int): String = platformFormatMonthName(month, abbreviated = true)
