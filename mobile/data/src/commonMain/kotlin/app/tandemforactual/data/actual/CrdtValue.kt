package app.tandemforactual.data.actual

/** A cell value in Actual's sync messages: `0:` for null, `N:` for numbers and `S:` for strings. */
sealed class CrdtValue {
    data object Null : CrdtValue()

    data class Number(
        val value: Double,
    ) : CrdtValue()

    data class Text(
        val value: String,
    ) : CrdtValue()

    /** A value written by a newer Actual in a format this version can't read. */
    data class Unknown(
        val raw: String,
    ) : CrdtValue()

    fun serialize(): String =
        when (this) {
            Null -> "0:"
            is Number -> "N:" + formatNumber(value)
            is Text -> "S:$value"
            is Unknown -> raw
        }

    companion object {
        fun of(value: Any?): CrdtValue =
            when (value) {
                null -> Null
                is Boolean -> Number(if (value) 1.0 else 0.0)
                is kotlin.Number -> Number(value.toDouble())
                is String -> Text(value)
                else -> throw IllegalArgumentException("unsupported value $value")
            }

        fun deserialize(value: String): CrdtValue =
            when (value.takeIf { it.length >= 2 && it[1] == ':' }?.first()) {
                '0' -> Null
                'N' -> parseJsNumber(value.substring(2))?.let(::Number) ?: Unknown(value)
                'S' -> Text(value.substring(2))
                else -> Unknown(value)
            }
    }
}

/** Formats a number the way JavaScript's `String(number)` does for the values Actual stores. */
internal fun formatNumber(value: Double): String =
    when {
        value != kotlin.math.floor(value) || kotlin.math.abs(value) >= JS_EXPONENT_FROM -> value.toString()
        kotlin.math.abs(value) < FITS_IN_LONG -> value.toLong().toString()
        else -> expandExponent(value.toString())
    }

internal fun expandExponent(text: String): String {
    val (mantissa, exponent) = text.split('E').takeIf { it.size == 2 } ?: return text
    val sign = if (mantissa.startsWith('-')) "-" else ""
    return sign + mantissa.trimStart('-').replace(".", "").padEnd(exponent.toInt() + 1, '0')
}

/** JavaScript's `parseFloat`: the longest leading decimal number, or null. */
private fun parseJsNumber(text: String): Double? {
    val match = Regex("""^\s*[+-]?(Infinity|(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?)""").find(text) ?: return null
    val number = match.value.trim()
    return when (number.trimStart('+', '-')) {
        "Infinity" -> if (number.startsWith("-")) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
        else -> number.toDouble()
    }
}

/** JavaScript prints numbers from 1e21 up with an exponent. */
private const val JS_EXPONENT_FROM = 1e21
private const val FITS_IN_LONG = 9e18
