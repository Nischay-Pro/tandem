package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS

/** Amounts in minor units and rates in basis points are both kept in hundredths: 12_345 is the text "123.45". */
internal fun Long.hundredthsText(): String = unitsToPlainNumber(this, STORED_AMOUNT_DIGITS)

/** The hundredths of a typed number such as "7.5" (750), or null when it is empty or has more than two decimals. */
internal fun String?.toHundredths(): Long? = this?.plainNumberToUnits(STORED_AMOUNT_DIGITS)
