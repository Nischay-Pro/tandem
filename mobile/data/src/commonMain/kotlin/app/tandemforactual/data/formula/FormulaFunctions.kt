package app.tandemforactual.data.formula

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** The spreadsheet functions Tandem calculates exactly as Actual's engine does. */
internal object FormulaFunctions {
    const val MANY = Int.MAX_VALUE

    private class Numbers(
        val values: List<Double>,
        val error: FormulaValue?,
    )

    val BUILT_IN: Map<String, FormulaFunction> =
        mapOf(
            "SUM" to aggregate { values -> FormulaValue.Number(values.fold(0.0, FormulaArithmetic::add)) },
            "PRODUCT" to aggregate { values -> FormulaCoercion.finite(values.fold(1.0) { a, b -> a * b }) },
            "MIN" to aggregate { values -> FormulaValue.Number(values.minOrNull() ?: 0.0) },
            "MAX" to aggregate { values -> FormulaValue.Number(values.maxOrNull() ?: 0.0) },
            "AVERAGE" to
                aggregate { values ->
                    if (values.isEmpty()) {
                        FormulaValue.Error(FormulaErrorType.DIV_BY_ZERO)
                    } else {
                        FormulaValue.Number(values.fold(0.0, FormulaArithmetic::add) / values.size)
                    }
                },
            "ABS" to numeric(1) { (x) -> FormulaValue.Number(abs(x)) },
            "SQRT" to numeric(1) { (x) -> FormulaCoercion.finite(sqrt(x)) },
            "POWER" to numeric(2) { (x, y) -> FormulaCoercion.finite(x.pow(y)) },
            "MOD" to numeric(2) { (x, y) -> modulo(x, y) },
            "SIGN" to numeric(1) { (x) -> FormulaValue.Number(sign(x)) },
            "INT" to numeric(1) { (x) -> FormulaValue.Number(if (x < 0) -floor(-x) else floor(x)) },
            "PI" to numeric(0) { FormulaValue.Number(kotlin.math.PI) },
            "ROUND" to numeric(1, 0.0) { (x, places) -> FormulaValue.Number(FormulaArithmetic.roundHalfAway(x, places)) },
            "ROUNDUP" to numeric(1, 0.0) { (x, places) -> FormulaValue.Number(awayFromZero(x, places, ::ceil)) },
            "ROUNDDOWN" to numeric(1, 0.0) { (x, places) -> FormulaValue.Number(awayFromZero(x, places, ::floor)) },
            "TRUNC" to numeric(1, 0.0) { (x, places) -> FormulaValue.Number(awayFromZero(x, places, ::floor)) },
            "IF" to FormulaFunction(2, 3) { args -> choose(args) },
            "IFERROR" to FormulaFunction(2, 2) { args -> if (FormulaCoercion.scalar(args[0]) is FormulaValue.Error) args[1] else args[0] },
            "AND" to logical { values -> values.all { it } },
            "OR" to logical { values -> values.any { it } },
            "NOT" to logical { values -> !values.single() }.let { FormulaFunction(1, 1, it.body) },
            "TRUE" to FormulaFunction(0, 0) { FormulaValue.Bool(true) },
            "FALSE" to FormulaFunction(0, 0) { FormulaValue.Bool(false) },
            "CONCATENATE" to text(1, MANY) { values -> values.joinToString("") },
            "LEN" to FormulaFunction(1, 1) { args -> mapText(args[0]) { FormulaValue.Number(it.length.toDouble()) } },
            "UPPER" to text(1, 1) { values -> values.single().uppercase() },
            "LOWER" to text(1, 1) { values -> values.single().lowercase() },
            "TRIM" to text(1, 1) { values -> values.single().trim(' ').replace(Regex(" +"), " ") },
            "LEFT" to FormulaFunction(1, 2) { args -> slice(args) { text, length -> text.take(length) } },
            "RIGHT" to FormulaFunction(1, 2) { args -> slice(args) { text, length -> text.takeLast(length) } },
        )

    private fun aggregate(body: (List<Double>) -> FormulaValue) =
        FormulaFunction(1, MANY) { args ->
            val numbers = numbers(args)
            numbers.error ?: body(numbers.values)
        }

    private fun numbers(args: List<FormulaValue>): Numbers {
        val values = mutableListOf<Double>()
        args
            .flatMap {
                when (it) {
                    is FormulaValue.Range -> it.values
                    is FormulaValue.Empty -> emptyList()
                    else -> listOf(FormulaCoercion.number(it))
                }
            }.forEach { value ->
                when (value) {
                    is FormulaValue.Number -> values += value.value
                    is FormulaValue.Error -> return Numbers(values, value)
                    else -> Unit
                }
            }
        return Numbers(values, null)
    }

    /** A function of [required] numbers and then optional ones, which take [defaults] when left out. */
    fun numeric(
        required: Int,
        vararg defaults: Double,
        body: (List<Double>) -> FormulaValue,
    ) = FormulaFunction(required, required + defaults.size) { args ->
        val values = args.map(FormulaCoercion::number)
        values.firstOrNull { it !is FormulaValue.Number }
            ?: body(values.map { (it as FormulaValue.Number).value } + defaults.drop(args.size - required))
    }

    private fun logical(body: (List<Boolean>) -> Boolean) =
        FormulaFunction(1, MANY) { args ->
            val values = args.map(FormulaCoercion::bool)
            values.firstOrNull { it !is FormulaValue.Bool } ?: FormulaValue.Bool(body(values.map { (it as FormulaValue.Bool).value }))
        }

    fun text(
        min: Int,
        max: Int,
        body: (List<String>) -> String,
    ) = FormulaFunction(min, max) { args ->
        val values = args.map(FormulaCoercion::text)
        values.firstOrNull { it !is FormulaValue.Text } ?: FormulaValue.Text(body(values.map { (it as FormulaValue.Text).value }))
    }

    private fun mapText(
        arg: FormulaValue,
        body: (String) -> FormulaValue,
    ): FormulaValue = (FormulaCoercion.text(arg) as? FormulaValue.Text)?.let { body(it.value) } ?: FormulaCoercion.text(arg)

    private fun choose(args: List<FormulaValue>): FormulaValue {
        val condition = FormulaCoercion.bool(args[0]) as? FormulaValue.Bool ?: return FormulaCoercion.bool(args[0])
        return FormulaCoercion.scalar(if (condition.value) args[1] else args.getOrElse(2) { FormulaValue.Bool(false) })
    }

    private fun slice(
        args: List<FormulaValue>,
        take: (String, Int) -> String,
    ): FormulaValue {
        val length = FormulaCoercion.number(args.getOrElse(1) { FormulaValue.Number(1.0) }) as? FormulaValue.Number
        return mapText(args[0]) { text ->
            when {
                length == null -> FormulaCoercion.number(args[1])
                length.value < 0 -> FormulaValue.Error(FormulaErrorType.VALUE)
                else -> FormulaValue.Text(take(text, minOf(length.value, text.length.toDouble()).toInt()))
            }
        }
    }

    private fun awayFromZero(
        x: Double,
        places: Double,
        step: (Double) -> Double,
    ): Double {
        val multiplier = 10.0.pow(places)
        return if (x < 0) -step(-x * multiplier) / multiplier else step(x * multiplier) / multiplier
    }

    private fun modulo(
        dividend: Double,
        divisor: Double,
    ): FormulaValue {
        if (divisor == 0.0) return FormulaValue.Error(FormulaErrorType.DIV_BY_ZERO)
        val remainder = dividend % divisor
        return FormulaValue.Number(if (remainder == 0.0 || (remainder < 0) == (divisor < 0)) remainder else remainder + divisor)
    }
}
