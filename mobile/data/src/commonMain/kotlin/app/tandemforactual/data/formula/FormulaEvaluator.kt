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

    /** False on a server whose Actual has no REGEX functions. */
    val regexFunctions: Boolean get() = true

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

/** How a formula came out: a value to show, an error Actual would show, or a function or filter Tandem can't calculate. */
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

    /** One of the card's queries has a filter Tandem can't apply. */
    data object UnsupportedFilter : FormulaOutcome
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
        return try {
            outcome(eval(FormulaParser.parse(formula)))
        } catch (unsupported: UnsupportedFormulaException) {
            FormulaOutcome.Unsupported(unsupported.function)
        } catch (_: UnsupportedFilterException) {
            FormulaOutcome.UnsupportedFilter
        } catch (_: FormulaSyntaxException) {
            FormulaOutcome.Failed(FormulaErrorType.ERROR)
        }
    }

    private fun outcome(value: FormulaValue): FormulaOutcome {
        // A list can't fill the card's one cell.
        if (value is FormulaValue.Matches) return FormulaOutcome.Failed(FormulaErrorType.VALUE)
        val single = (value as? FormulaValue.Range)?.values?.firstOrNull() ?: value
        val result = if (single is FormulaValue.Number) FormulaCoercion.finite(FormulaArithmetic.rounded(single.value)) else single
        return if (result is FormulaValue.Error) FormulaOutcome.Failed(result.type) else FormulaOutcome.Value(result)
    }

    internal fun eval(node: FormulaNode): FormulaValue {
        if (++depth > MAX_EVAL_DEPTH) throw FormulaSyntaxException()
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
        listUnread(operand)
        val number = FormulaCoercion.number(operand) as? FormulaValue.Number ?: return FormulaCoercion.number(operand)
        return FormulaValue.Number(if (op == '-') -number.value else number.value / PERCENT)
    }

    private fun binary(
        op: String,
        rawLeft: FormulaValue,
        rawRight: FormulaValue,
    ): FormulaValue {
        listUnread(rawLeft, rawRight)
        val left = FormulaCoercion.scalar(rawLeft)
        val right = FormulaCoercion.scalar(rawRight)
        val comparison = COMPARISONS[op]
        return FormulaCoercion.error(left) ?: FormulaCoercion.error(right) ?: when {
            op == "&" -> concatenate(left, right)
            comparison != null -> FormulaValue.Bool(comparison(FormulaComparison.compare(left, right)))
            else -> arithmetic(op, FormulaCoercion.number(left), FormulaCoercion.number(right))
        }
    }

    private fun concatenate(
        left: FormulaValue,
        right: FormulaValue,
    ): FormulaValue =
        FormulaValue.Text(
            (FormulaCoercion.text(left) as FormulaValue.Text).value + (FormulaCoercion.text(right) as FormulaValue.Text).value,
        )

    private fun arithmetic(
        op: String,
        left: FormulaValue,
        right: FormulaValue,
    ): FormulaValue {
        if (left !is FormulaValue.Number) return left
        if (right !is FormulaValue.Number) return right
        val l = left.value
        val r = right.value
        return when (op) {
            "+" -> FormulaCoercion.finite(FormulaArithmetic.add(l, r))
            "-" -> FormulaCoercion.finite(FormulaArithmetic.add(l, -r))
            "*" -> FormulaCoercion.finite(l * r)
            "/" -> if (r == 0.0) FormulaValue.Error(FormulaErrorType.DIV_BY_ZERO) else FormulaCoercion.finite(l / r)
            else -> FormulaCoercion.finite(l.pow(r))
        }
    }

    private fun call(
        name: String,
        args: List<FormulaValue>,
    ): FormulaValue {
        val regex = FormulaRegexFunctions.ALL[name].takeIf { data.regexFunctions }
        val function = FormulaFunctions.BUILT_IN[name] ?: FormulaActualFunctions.ALL[name] ?: regex
        if (function == null) {
            if (name in ACTUAL_ONLY) throw UnsupportedFormulaException(name)
            return FormulaValue.Error(FormulaErrorType.NAME)
        }
        if (args.size < function.minArgs || args.size > function.maxArgs) return FormulaValue.Error(FormulaErrorType.NA)
        if (name != "CONCATENATE") {
            listUnread(*args.toTypedArray())
            return function.body(this, args)
        }
        return function.body(this, args.flatMap { (it as? FormulaValue.Matches)?.values?.map(FormulaValue::Text) ?: listOf(it) })
    }

    private fun listUnread(vararg values: FormulaValue) {
        if (values.any { it is FormulaValue.Matches }) throw UnsupportedFormulaException(FormulaRegexFunctions.EXTRACT)
    }
}

/** How deep evaluation may go: every level the parser allows can take a few calls to evaluate. */
private const val MAX_EVAL_DEPTH = MAX_FORMULA_DEPTH * 4

private const val PERCENT = 100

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
