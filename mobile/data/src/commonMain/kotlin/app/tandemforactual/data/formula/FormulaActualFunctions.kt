package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.expandExponent
import app.tandemforactual.data.actual.formatNumber
import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.abs
import kotlin.math.pow

/** The functions Actual adds to its formula cards: budget queries and its number formatting. */
internal object FormulaActualFunctions {
    /** JavaScript's toFixed takes at most this many decimal places. */
    private const val MAX_FIXED_DIGITS = 100

    /** From this magnitude on JavaScript writes numbers with an exponent. */
    private const val EXPONENT_FROM = 1e21
    private const val CURRENCY_SYMBOL_ARG = 1
    private const val CURRENCY_DECIMALS_ARG = 2
    private const val CURRENCY_THOUSANDS_ARG = 3
    private const val CURRENCY_SEPARATOR_ARG = 4
    private const val CURRENCY_PLACEMENT_ARG = 5
    private const val CURRENCY_SPACE_ARG = 6
    private val OUT_OF_RANGE = FormulaValue.Error(FormulaErrorType.VALUE)

    val ALL: Map<String, FormulaFunction> =
        mapOf(
            "QUERY" to named { data, name -> FormulaValue.Number(data.querySum(name)) },
            "QUERY_COUNT" to named { data, name -> FormulaValue.Number(data.queryCount(name)) },
            "BALANCE_OF" to named { data, name -> FormulaValue.Number(data.balanceOf(name)) },
            "QUERY_EXTRACT_TIMEFRAME_START" to named { data, name -> FormulaValue.Text(data.queryStart(name)) },
            "QUERY_EXTRACT_TIMEFRAME_END" to named { data, name -> FormulaValue.Text(data.queryEnd(name)) },
            "QUERY_EXTRACT_CATEGORIES" to
                named { data, name ->
                    FormulaValue.Range(data.queryCategories(name).ifEmpty { listOf("") }.map(FormulaValue::Text))
                },
            "BUDGET_QUERY" to FormulaFunction(4, 4) { args -> budgetQuery(args) },
            "INTEGER_TO_AMOUNT" to FormulaFunctions.numeric(1, 2.0) { (amount, places) -> FormulaValue.Number(amount / 10.0.pow(places)) },
            "FIXED" to
                FormulaFunctions.numeric(
                    1,
                    0.0,
                ) { (value, places) -> fixed(value, places)?.let(FormulaValue::Text) ?: OUT_OF_RANGE },
            "FORMATNUMBER" to FormulaFunction(1, 4) { args -> formatNumberCall(args) },
            "FORMATCURRENCY" to FormulaFunction(1, 7) { args -> formatCurrencyCall(args) },
        )

    private fun named(body: (FormulaData, String) -> FormulaValue) =
        FormulaFunction(1, 1) { args ->
            val name = FormulaCoercion.text(args[0])
            if (name is FormulaValue.Text) body(data, name.value) else name
        }

    private fun FormulaEvaluator.budgetQuery(args: List<FormulaValue>): FormulaValue {
        val texts = listOf(args[0], args[2], args[3]).map(FormulaCoercion::text)
        texts.firstOrNull { it !is FormulaValue.Text }?.let { return it }
        val (dimension, start, end) = texts.map { (it as FormulaValue.Text).value }
        val categories =
            ((args[1] as? FormulaValue.Range)?.values ?: listOf(args[1]))
                .mapNotNull { (it as? FormulaValue.Text)?.value ?: (it as? FormulaValue.Number)?.value?.let(::formatNumber) }
                .flatMap { it.split(',') }
                .map(String::trim)
                .filter(String::isNotEmpty)
        return try {
            FormulaValue.Number(data.budget(dimension.lowercase(), categories, start, end))
        } catch (_: IllegalArgumentException) {
            FormulaValue.Error(FormulaErrorType.VALUE)
        }
    }

    private fun FormulaEvaluator.formatNumberCall(args: List<FormulaValue>): FormulaValue {
        firstError(args, "nnss")?.let { return it }
        val value = FormulaCoercion.number(args[0]) as FormulaValue.Number
        val decimals = optionalNumber(args, 1) ?: format.decimals.toDouble()
        val thousands = optionalText(args, 2) ?: format.thousandsSeparator
        val separator = optionalText(args, 3) ?: format.decimalSeparator
        return grouped(value.value, decimals, thousands, separator)?.let(FormulaValue::Text) ?: OUT_OF_RANGE
    }

    private fun FormulaEvaluator.formatCurrencyCall(args: List<FormulaValue>): FormulaValue {
        firstError(args, "nsnsssb")?.let { return it }
        val value = (FormulaCoercion.number(args[0]) as FormulaValue.Number).value
        val style = currencyStyle(args)
        val amount = grouped(abs(value), style.decimals, style.thousands, style.separator)
        return amount?.let { FormulaValue.Text(style.place(it, value < 0)) } ?: OUT_OF_RANGE
    }

    private fun FormulaEvaluator.currencyStyle(args: List<FormulaValue>) =
        CurrencyStyle(
            symbol = optionalText(args, CURRENCY_SYMBOL_ARG) ?: format.currencySymbol,
            decimals = optionalNumber(args, CURRENCY_DECIMALS_ARG) ?: format.currencyDecimals.toDouble(),
            thousands = optionalText(args, CURRENCY_THOUSANDS_ARG) ?: format.thousandsSeparator,
            separator = optionalText(args, CURRENCY_SEPARATOR_ARG) ?: format.decimalSeparator,
            after =
                optionalText(args, CURRENCY_PLACEMENT_ARG)?.let { if (it == "before" || it == "after") it == "after" else null }
                    ?: format.symbolAfter,
            space = (args.getOrNull(CURRENCY_SPACE_ARG)?.let(FormulaCoercion::bool) as FormulaValue.Bool?)?.value ?: format.spaceBetween,
        )

    /** How FORMATCURRENCY writes an amount: its symbol, decimals, separators and where the symbol goes. */
    private class CurrencyStyle(
        val symbol: String,
        val decimals: Double,
        val thousands: String,
        val separator: String,
        val after: Boolean,
        val space: Boolean,
    ) {
        fun place(
            amount: String,
            negative: Boolean,
        ): String {
            val gap = if (space) " " else ""
            val text = if (after) "$amount$gap$symbol" else "$symbol$gap$amount"
            return if (negative) "-$text" else text
        }
    }

    /** The first argument that can't be read as its kind: `n` a number, `s` text or `b` a truth value. */
    private fun firstError(
        args: List<FormulaValue>,
        kinds: String,
    ): FormulaValue.Error? =
        args.zip(kinds.toList()).firstNotNullOfOrNull { (arg, kind) ->
            when (kind) {
                'n' -> FormulaCoercion.number(arg)
                's' -> FormulaCoercion.text(arg)
                else -> FormulaCoercion.bool(arg)
            } as? FormulaValue.Error
        }

    private fun optionalNumber(
        args: List<FormulaValue>,
        index: Int,
    ): Double? = (args.getOrNull(index)?.let(FormulaCoercion::number) as FormulaValue.Number?)?.value

    private fun optionalText(
        args: List<FormulaValue>,
        index: Int,
    ): String? = (args.getOrNull(index)?.let(FormulaCoercion::text) as FormulaValue.Text?)?.value

    private fun grouped(
        value: Double,
        decimals: Double,
        thousands: String,
        separator: String,
    ): String? {
        val fixed = fixed(value, decimals) ?: return null
        val integer = fixed.substringBefore('.')
        val digits = integer.trimStart('-')
        val groupedDigits =
            digits
                .reversed()
                .chunked(3)
                .joinToString(thousands.reversed())
                .reversed()
        val whole = integer.dropLast(digits.length) + groupedDigits
        return if ('.' in fixed) whole + separator + fixed.substringAfter('.') else whole
    }

    /** JavaScript's `toFixed`, or null for the place counts it rejects. */
    internal fun fixed(
        value: Double,
        places: Double,
    ): String? {
        val digits = places.toInt()
        if (digits !in 0..MAX_FIXED_DIGITS) return null
        if (abs(value) >= EXPONENT_FROM) return jsExponential(value)
        val rounded = jsMathRound(abs(value) * 10.0.pow(digits))
        val scaled = (if (rounded >= EXPONENT_FROM) expandExponent(rounded.toString()) else formatNumber(rounded)).padStart(digits + 1, '0')
        val text = if (digits == 0) scaled else scaled.dropLast(digits) + "." + scaled.takeLast(digits)
        return if (value < 0) "-$text" else text
    }

    /** JavaScript's `String(value)` for a magnitude of at least 1e21, such as `1.5e+22`. */
    private fun jsExponential(value: Double): String = value.toString().replace(".0E", "E").replace("E", "e+")
}
