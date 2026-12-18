package app.tandemforactual.ui.core.format

internal expect fun platformFormatInteger(value: Long): String

internal expect fun platformFormatReportPercentage(ratio: Double): String

internal expect fun platformFormatWholePercentage(value: Long): String

/** [ratio] as a percentage with exactly two decimals, as Actual's donut writes a slice's share. */
internal expect fun platformFormatExactPercentage(ratio: Double): String

internal expect fun platformCurrencyCode(): String

internal fun formatInteger(value: Int): String = platformFormatInteger(value.toLong())

internal fun formatInteger(value: Long): String = platformFormatInteger(value)

internal fun formatReportPercentage(ratio: Double): String = platformFormatReportPercentage(ratio)
