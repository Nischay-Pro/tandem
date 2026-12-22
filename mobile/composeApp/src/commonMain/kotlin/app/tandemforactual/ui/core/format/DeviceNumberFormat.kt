package app.tandemforactual.ui.core.format

/** [minorUnits] in the phone's own currency format, at [fractionDigits] or the currency's own decimals, before a budget is open. */
internal expect fun platformFormatDeviceCurrency(
    minorUnits: Long,
    fractionDigits: Int?,
): String

/** [minorUnits], already rounded to [fractionDigits], in the phone's number format with no symbol. */
internal expect fun platformFormatDeviceDecimal(
    minorUnits: Long,
    fractionDigits: Int,
): String

/** The phone's decimal and grouping marks. */
internal expect fun platformDeviceSeparators(): DecimalSeparators

/** How many decimals the phone's own currency shows. */
internal expect fun platformDeviceCurrencyDigits(): Int
