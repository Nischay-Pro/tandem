package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How Actual's spreadsheet engine adds and rounds numbers. */
internal object FormulaArithmetic {
    /** The relative difference the engine treats as no difference at all. */
    const val EPSILON = 1e-13
    private const val ROUNDING_DIGITS = 10

    fun add(
        left: Double,
        right: Double,
    ): Double {
        val sum = left + right
        return if (abs(sum) < EPSILON * abs(left)) 0.0 else sum
    }

    /** The result rounded to the engine's ten significant decimal places, as it hands values out. */
    fun rounded(value: Double): Double {
        if (value == 0.0) return value
        val places = 10.0.pow(ROUNDING_DIGITS - floor(log10(abs(value))))
        if (!places.isFinite()) return value
        return if (value < 0) -jsMathRound(-value * places) / places else jsMathRound(value * places) / places
    }

    /** Rounds half away from zero like the engine's ROUND, at [places] decimal places. */
    fun roundHalfAway(
        value: Double,
        places: Double,
    ): Double {
        val multiplier = 10.0.pow(places)
        return if (value < 0) -jsMathRound(-value * multiplier) / multiplier else jsMathRound(value * multiplier) / multiplier
    }
}
