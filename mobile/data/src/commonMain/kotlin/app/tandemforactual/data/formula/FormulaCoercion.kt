package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.formatNumber
import app.tandemforactual.data.calendar.CivilCalendar

/** How Actual's spreadsheet engine turns one kind of value into another. */
internal object FormulaCoercion {
    private const val PERCENT_DIVISOR = 100
    private val NUMBER = Regex("""^[+-]?(\.\d+|\d+(\.\d*)?)([eE][+-]?\d+)?$""")
    private val ISO_DATE = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})$""")
    private val DAY_FIRST_DATE = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""")
    private val SERIAL_ZERO = ActualDates.dayNumber(18_991_230L)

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

    private fun textToNumber(raw: String): Double? {
        val text = raw.trim()
        val marked =
            when {
                text.isEmpty() -> 0.0
                text.endsWith('%') -> plainNumber(text.dropLast(1).trim())?.let { it / PERCENT_DIVISOR }
                text.startsWith('$') -> plainNumber(text.drop(1).trim())
                text.endsWith('$') -> plainNumber(text.dropLast(1).trim())
                else -> null
            }
        return marked ?: plainNumber(text) ?: dateNumber(text)
    }

    private fun plainNumber(text: String): Double? = text.takeIf(NUMBER::matches)?.toDouble()

    /** A date in one of the formats Actual gives the engine, as a spreadsheet serial day number. */
    fun dateNumber(text: String): Double? {
        val (year, month, day) =
            ISO_DATE.matchEntire(text)?.destructured?.let { (y, m, d) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
                ?: DAY_FIRST_DATE.matchEntire(text)?.destructured?.let { (d, m, y) -> Triple(y.toInt(), m.toInt(), d.toInt()) }
                ?: return null
        if (!CivilCalendar.isDate(year, month, day)) return null
        return (ActualDates.dayNumber(CivilCalendar.dateInt(year, month, day)) - SERIAL_ZERO).toDouble()
    }
}
