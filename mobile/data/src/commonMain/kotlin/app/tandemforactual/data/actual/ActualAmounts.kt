package app.tandemforactual.data.actual

import kotlin.math.abs

/** Actual keeps every amount as a whole number of hundredths of the budget currency, whatever that currency's own decimals. */
internal object ActualAmounts {
    const val DECIMALS = 2
    const val MINOR_PER_MAJOR = 100L

    /** [minor] hundredths as currency units. */
    fun toMajor(minor: Double): Double = minor / MINOR_PER_MAJOR

    /** [major] currency units as hundredths, not yet rounded. */
    fun toMinor(major: Double): Double = major * MINOR_PER_MAJOR

    /** [minor] hundredths as plain text with a dot and both decimals, such as `-12.05`. */
    fun plainText(minor: Long): String {
        val magnitude = abs(minor)
        val fraction = (magnitude % MINOR_PER_MAJOR).toString().padStart(DECIMALS, '0')
        return (if (minor < 0) "-" else "") + (magnitude / MINOR_PER_MAJOR) + "." + fraction
    }
}
