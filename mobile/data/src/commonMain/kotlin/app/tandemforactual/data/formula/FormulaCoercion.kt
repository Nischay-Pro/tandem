package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.formatNumber
import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** How Actual's spreadsheet engine turns one kind of value into another, compares values and rounds results. */
internal object FormulaCoercion {
    private const val EPSILON = 1e-13
    private const val ROUNDING_DIGITS = 10
    private val NUMBER = Regex("""^[+-]?(\.\d+|\d+(\.\d*)?)([eE][+-]?\d+)?$""")
    private val ISO_DATE = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")
    private val DAY_FIRST_DATE = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""")
    private val SERIAL_ZERO = ActualDates.dayNumber(18_991_230L)
    private val DIACRITICS = buildDiacritics()

    fun error(value: FormulaValue): FormulaValue.Error? = value as? FormulaValue.Error

    /** A range reduced to its single value, or a value error when it holds more than one. */
    fun scalar(value: FormulaValue): FormulaValue =
        when {
            value !is FormulaValue.Range -> value
            value.values.size == 1 -> value.values.single()
            else -> FormulaValue.Error(FormulaErrorType.VALUE)
        }

    fun number(value: FormulaValue): FormulaValue =
        when (val single = scalar(value)) {
            is FormulaValue.Number, is FormulaValue.Error -> single
            is FormulaValue.Bool -> FormulaValue.Number(if (single.value) 1.0 else 0.0)
            is FormulaValue.Text -> textToNumber(single.value)?.let(FormulaValue::Number) ?: FormulaValue.Error(FormulaErrorType.VALUE)
            else -> FormulaValue.Number(0.0)
        }

    fun text(value: FormulaValue): FormulaValue =
        when (val single = scalar(value)) {
            is FormulaValue.Text, is FormulaValue.Error -> single
            is FormulaValue.Number -> FormulaValue.Text(formatNumber(single.value))
            is FormulaValue.Bool -> FormulaValue.Text(if (single.value) "TRUE" else "FALSE")
            else -> FormulaValue.Text("")
        }

    fun bool(value: FormulaValue): FormulaValue =
        when (val single = scalar(value)) {
            is FormulaValue.Bool, is FormulaValue.Error -> {
                single
            }

            is FormulaValue.Number -> {
                FormulaValue.Bool(single.value != 0.0)
            }

            is FormulaValue.Text -> {
                when (single.value.uppercase()) {
                    "TRUE" -> FormulaValue.Bool(true)
                    "FALSE", "" -> FormulaValue.Bool(false)
                    else -> FormulaValue.Error(FormulaErrorType.VALUE)
                }
            }

            else -> {
                FormulaValue.Bool(false)
            }
        }

    /** A finite number as a value, or the number error the engine gives for infinities and NaN. */
    fun finite(value: Double): FormulaValue = if (value.isFinite()) FormulaValue.Number(value) else FormulaValue.Error(FormulaErrorType.NUM)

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

    /** Below zero, equal or above zero, ordering values as the engine's comparison operators do. */
    fun compare(
        left: FormulaValue,
        right: FormulaValue,
    ): Int {
        if (left is FormulaValue.Text || right is FormulaValue.Text) {
            val l = dateOrSelf(left)
            val r = dateOrSelf(right)
            if (l is FormulaValue.Number && r is FormulaValue.Number) return floatCompare(l.value, r.value)
        }
        val l = if (left is FormulaValue.Empty) emptyLike(right) else left
        val r = if (right is FormulaValue.Empty) emptyLike(left) else right
        return when {
            l is FormulaValue.Text && r is FormulaValue.Text -> collationKey(l.value).compareTo(collationKey(r.value)).coerceIn(-1, 1)
            l is FormulaValue.Bool && r is FormulaValue.Bool -> l.value.compareTo(r.value)
            l is FormulaValue.Number && r is FormulaValue.Number -> floatCompare(l.value, r.value)
            else -> typeOrder(l).compareTo(typeOrder(r))
        }
    }

    /** Lower case without accents, so text compares the way the engine's base-sensitivity collator compares it. */
    fun collationKey(text: String): String =
        buildString {
            text.lowercase().forEach { char -> append(DIACRITICS[char] ?: char.toString()) }
        }

    private fun floatCompare(
        left: Double,
        right: Double,
    ): Int {
        val mod = 1 + EPSILON
        return when {
            right >= 0 && left * mod >= right && left <= right * mod -> 0
            right <= 0 && left * mod <= right && left >= right * mod -> 0
            left > right -> 1
            else -> -1
        }
    }

    private fun emptyLike(other: FormulaValue): FormulaValue =
        when (other) {
            is FormulaValue.Text -> FormulaValue.Text("")
            is FormulaValue.Number -> FormulaValue.Number(0.0)
            is FormulaValue.Bool -> FormulaValue.Bool(false)
            else -> FormulaValue.Empty
        }

    private fun typeOrder(value: FormulaValue): Int =
        when (value) {
            is FormulaValue.Empty -> 0
            is FormulaValue.Number -> 1
            is FormulaValue.Text -> 2
            else -> 3
        }

    private fun dateOrSelf(value: FormulaValue): FormulaValue =
        if (value is FormulaValue.Text) dateNumber(value.value.trim())?.let(FormulaValue::Number) ?: value else value

    private fun textToNumber(raw: String): Double? {
        val text = raw.trim()
        if (text.isEmpty()) return 0.0
        if (text.endsWith('%')) plainNumber(text.dropLast(1).trim())?.let { return it / 100 }
        if (text.startsWith('$')) plainNumber(text.drop(1).trim())?.let { return it }
        if (text.endsWith('$')) plainNumber(text.dropLast(1).trim())?.let { return it }
        return plainNumber(text) ?: dateNumber(text)
    }

    private fun plainNumber(text: String): Double? = text.takeIf(NUMBER::matches)?.toDouble()

    /** A date in one of the formats Actual gives the engine, as a spreadsheet serial day number. */
    fun dateNumber(text: String): Double? {
        val (year, month, day) =
            ISO_DATE.matchEntire(text)?.destructured?.let { (y, m, d) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
                ?: DAY_FIRST_DATE.matchEntire(text)?.destructured?.let { (d, m, y) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
                ?: return null
        if (month !in 1..12 || day < 1 || day > daysInMonth(year, month)) return null
        return (ActualDates.dayNumber(year * 10_000L + month * 100 + day) - SERIAL_ZERO).toDouble()
    }

    private fun daysInMonth(
        year: Int,
        month: Int,
    ): Int =
        when (month) {
            2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }

    private fun buildDiacritics(): Map<Char, String> {
        val groups =
            mapOf(
                "a" to "àáâãäåāăą",
                "c" to "çćĉċč",
                "d" to "ď",
                "e" to "èéêëēĕėęě",
                "g" to "ĝğġģ",
                "h" to "ĥ",
                "i" to "ìíîïĩīĭį",
                "j" to "ĵ",
                "k" to "ķ",
                "l" to "ĺļľł",
                "n" to "ñńņň",
                "o" to "òóôõöōŏőø",
                "r" to "ŕŗř",
                "s" to "śŝşš",
                "t" to "ţť",
                "u" to "ùúûüũūŭůűų",
                "w" to "ŵ",
                "y" to "ýÿŷ",
                "z" to "źżž",
                "ss" to "ß",
                "oe" to "œ",
            )
        return groups.flatMap { (plain, accented) -> accented.map { it to plain } }.toMap()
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
