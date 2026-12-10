package app.tandemforactual.data.formula

import kotlin.math.pow

/** What a formula's query functions read from the budget; the names are the card's named queries. */
interface FormulaData {
    fun querySum(name: String): Double

    fun queryCount(name: String): Double

    fun queryCategories(name: String): List<String>

    fun queryStart(name: String): String

    fun queryEnd(name: String): String

    fun balanceOf(account: String): Double

    /** Throws [IllegalArgumentException] for a dimension Actual doesn't know. */
    fun budget(
        dimension: String,
        categories: List<String>,
        start: String,
        end: String,
    ): Double
}

/** The budget's number settings, which FORMATNUMBER and FORMATCURRENCY use when a formula leaves them out. */
data class FormulaNumberFormat(
    val decimals: Int,
    val thousandsSeparator: String,
    val decimalSeparator: String,
    val currencySymbol: String,
    val currencyDecimals: Int,
    val symbolAfter: Boolean,
    val spaceBetween: Boolean,
)

/** How a formula came out: a value to show, an error Actual would show, or a function Tandem can't calculate. */
sealed interface FormulaOutcome {
    data class Value(
        val value: FormulaValue,
    ) : FormulaOutcome

    /** [error] is null when the text doesn't start with `=`. */
    data class Failed(
        val error: FormulaErrorType?,
    ) : FormulaOutcome

    data class Unsupported(
        val function: String,
    ) : FormulaOutcome
}

/** Evaluates formula cards with the semantics of the spreadsheet engine Actual runs them in. */
class FormulaEvaluator(
    internal val data: FormulaData,
    internal val format: FormulaNumberFormat,
    private val names: (String) -> FormulaValue?,
) {
    private var depth = 0

    fun evaluate(formula: String): FormulaOutcome {
        if (!formula.startsWith("=")) return FormulaOutcome.Failed(null)
        depth = 0
        val node =
            try {
                FormulaParser.parse(formula)
            } catch (_: FormulaSyntaxException) {
                return FormulaOutcome.Failed(FormulaErrorType.ERROR)
            }
        val value =
            try {
                eval(node)
            } catch (unsupported: UnsupportedFormulaException) {
                return FormulaOutcome.Unsupported(unsupported.function)
            } catch (_: FormulaSyntaxException) {
                return FormulaOutcome.Failed(FormulaErrorType.ERROR)
            }
        val single = (value as? FormulaValue.Range)?.values?.firstOrNull() ?: value
        val result = if (single is FormulaValue.Number) FormulaCoercion.finite(FormulaCoercion.rounded(single.value)) else single
        return if (result is FormulaValue.Error) FormulaOutcome.Failed(result.type) else FormulaOutcome.Value(result)
    }

    internal fun eval(node: FormulaNode): FormulaValue {
        if (++depth > MAX_FORMULA_DEPTH * 4) throw FormulaSyntaxException()
        return evalNode(node).also { depth-- }
    }

    private fun evalNode(node: FormulaNode): FormulaValue =
        when (node) {
            is FormulaNode.Literal -> node.value
            is FormulaNode.Name -> names(node.name) ?: FormulaValue.Error(FormulaErrorType.NAME)
            is FormulaNode.CellReference, is FormulaNode.EmptyArgument -> FormulaValue.Empty
            is FormulaNode.Call -> call(node.name, node.args.map(::eval))
            is FormulaNode.Unary -> unary(node.op, eval(node.operand))
            is FormulaNode.Binary -> binary(node.op, eval(node.left), eval(node.right))
        }

    private fun unary(
        op: Char,
        operand: FormulaValue,
    ): FormulaValue {
        if (op == '+') return operand
        val number = FormulaCoercion.number(operand) as? FormulaValue.Number ?: return FormulaCoercion.number(operand)
        return FormulaValue.Number(if (op == '-') -number.value else number.value / 100)
    }

    private fun binary(
        op: String,
        rawLeft: FormulaValue,
        rawRight: FormulaValue,
    ): FormulaValue {
        val left = FormulaCoercion.scalar(rawLeft)
        val right = FormulaCoercion.scalar(rawRight)
        FormulaCoercion.error(left)?.let { return it }
        FormulaCoercion.error(right)?.let { return it }
        if (op == "&") {
            return FormulaValue.Text(
                (FormulaCoercion.text(left) as FormulaValue.Text).value + (FormulaCoercion.text(right) as FormulaValue.Text).value,
            )
        }
        COMPARISONS[op]?.let { test -> return FormulaValue.Bool(test(FormulaCoercion.compare(left, right))) }
        val l = FormulaCoercion.number(left)
        val r = FormulaCoercion.number(right)
        if (l !is FormulaValue.Number) return l
        if (r !is FormulaValue.Number) return r
        return when (op) {
            "+" -> FormulaCoercion.finite(FormulaCoercion.add(l.value, r.value))
            "-" -> FormulaCoercion.finite(FormulaCoercion.add(l.value, -r.value))
            "*" -> FormulaCoercion.finite(l.value * r.value)
            "/" -> if (r.value == 0.0) FormulaValue.Error(FormulaErrorType.DIV_BY_ZERO) else FormulaCoercion.finite(l.value / r.value)
            else -> FormulaCoercion.finite(l.value.pow(r.value))
        }
    }

    private fun call(
        name: String,
        args: List<FormulaValue>,
    ): FormulaValue {
        val function = FormulaFunctions.BUILT_IN[name] ?: FormulaActualFunctions.ALL[name]
        if (function == null) {
            if (name in ACTUAL_ONLY) throw UnsupportedFormulaException(name)
            return FormulaValue.Error(FormulaErrorType.NAME)
        }
        if (args.size < function.minArgs || args.size > function.maxArgs) return FormulaValue.Error(FormulaErrorType.NA)
        return function.body(this, args)
    }
}

private val COMPARISONS: Map<String, (Int) -> Boolean> =
    mapOf(
        "=" to { it == 0 },
        "<>" to { it != 0 },
        "<" to { it < 0 },
        ">" to { it > 0 },
        "<=" to { it <= 0 },
        ">=" to { it >= 0 },
    )

/** Functions Actual's formula cards offer that Tandem doesn't calculate yet. */
private val ACTUAL_ONLY =
    (
        "FLOOR CEILING SIN COS TAN LN LOG LOG10 EXP IFS XOR IFNA SWITCH PROPER MID SUBSTITUTE REPLACE FIND SEARCH TEXT " +
            "REPT CHAR CODE EXACT DATE TODAY NOW YEAR MONTH DAY WEEKDAY EDATE EOMONTH DAYS DATEDIF NETWORKDAYS WEEKNUM " +
            "CHOOSE ISBLANK ISERROR ISNA ISNUMBER ISTEXT ISLOGICAL ISREF PMT FV PV NPV IRR RATE IPMT PPMT NPER CUMIPMT " +
            "CUMPRINC MIRR XNPV FVSCHEDULE CLEAN SPLIT DATEVALUE ISOWEEKNUM ISEVEN ISODD VALUE T N"
    ).split(' ').toSet()

/** One function a formula can call: how many arguments it takes and what it returns for them. */
internal class FormulaFunction(
    val minArgs: Int,
    val maxArgs: Int,
    val body: FormulaEvaluator.(List<FormulaValue>) -> FormulaValue,
)
