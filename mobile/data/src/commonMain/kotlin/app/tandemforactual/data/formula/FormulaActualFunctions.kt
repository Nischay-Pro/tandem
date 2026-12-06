package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.expandExponent
import app.tandemforactual.data.actual.formatNumber
import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.abs
import kotlin.math.pow

/** The functions Actual adds to its formula cards: budget queries and its number formatting. */
internal object FormulaActualFunctions {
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
                ) { (value, places) -> fixed(value, places)?.let(FormulaValue::Text) ?: outOfRange() },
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
        return grouped(value.value, decimals, thousands, separator)?.let(FormulaValue::Text) ?: outOfRange()
    }

    private fun FormulaEvaluator.formatCurrencyCall(args: List<FormulaValue>): FormulaValue {
        firstError(args, "nsnsssb")?.let { return it }
        val value = FormulaCoercion.number(args[0]) as FormulaValue.Number
        val symbol = optionalText(args, 1) ?: format.currencySymbol
        val decimals = optionalNumber(args, 2) ?: format.currencyDecimals.toDouble()
        val thousands = optionalText(args, 3) ?: format.thousandsSeparator
        val separator = optionalText(args, 4) ?: format.decimalSeparator
        val after = optionalText(args, 5)?.let { if (it == "before" || it == "after") it == "after" else null } ?: format.symbolAfter
        val space = (args.getOrNull(6)?.let(FormulaCoercion::bool) as FormulaValue.Bool?)?.value ?: format.spaceBetween
        val amount = grouped(abs(value.value), decimals, thousands, separator) ?: return outOfRange()
        val gap = if (space) " " else ""
        val text = if (after) "$amount$gap$symbol" else "$symbol$gap$amount"
        return FormulaValue.Text(if (value.value < 0) "-$text" else text)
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
        if (digits !in 0..100) return null
        if (abs(value) >= 1e21) return jsExponential(value)
        val rounded = jsMathRound(abs(value) * 10.0.pow(digits))
        val scaled = (if (rounded >= 1e21) expandExponent(rounded.toString()) else formatNumber(rounded)).padStart(digits + 1, '0')
        val text = if (digits == 0) scaled else scaled.dropLast(digits) + "." + scaled.takeLast(digits)
        return if (value < 0) "-$text" else text
    }

    /** JavaScript's `String(value)` for a magnitude of at least 1e21, such as `1.5e+22`. */
    private fun jsExponential(value: Double): String = value.toString().replace(".0E", "E").replace("E", "e+")

    private fun outOfRange() = FormulaValue.Error(FormulaErrorType.VALUE)
}
