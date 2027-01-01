package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals

internal object FakeFormulaData : FormulaData {
    var lastBudget: List<Any> = emptyList()

    override fun querySum(name: String) = if (name == "spend") -123.45 else 0.0

    override fun queryCount(name: String) = if (name == "spend") 3.0 else 0.0

    override fun queryCategories(name: String) =
        when (name) {
            "q" -> listOf("c1", "c2")
            "one" -> listOf("c1")
            else -> emptyList()
        }

    override fun queryStart(name: String) = "2026-01"

    override fun queryEnd(name: String) = "2026-03"

    override fun balanceOf(account: String) = if (account == "Checking") 500.0 else 0.0

    override fun budget(
        dimension: String,
        categories: List<String>,
        start: String,
        end: String,
    ): Double {
        require(dimension != "bad")
        lastBudget = listOf(dimension, categories, start, end)
        return categories.size.toDouble()
    }
}

internal val TEST_FORMAT = FormulaNumberFormat(2, ",", ".", "$", 2, symbolAfter = false, spaceBetween = false)

internal fun evaluate(
    formula: String,
    format: FormulaNumberFormat = TEST_FORMAT,
): FormulaOutcome {
    val names = mapOf("RESULT" to FormulaValue.Number(12.5))
    return FormulaEvaluator(FakeFormulaData, format) { names[it.uppercase()] }.evaluate(formula)
}

internal fun value(formula: String): FormulaValue = (evaluate(formula) as FormulaOutcome.Value).value

internal fun number(formula: String): Double = (value(formula) as FormulaValue.Number).value

internal fun text(formula: String): String = (value(formula) as FormulaValue.Text).value

internal fun bool(formula: String): Boolean = (value(formula) as FormulaValue.Bool).value

internal fun error(formula: String): FormulaErrorType? = (evaluate(formula) as FormulaOutcome.Failed).error

class FormulaEvaluatorTest {
    @Test
    fun arithmeticFollowsTheEnginesPrecedenceAndRounding() {
        assertEquals(3.0, number("=1+2"))
        assertEquals(0.3, number("=0.1+0.2"))
        assertEquals(0.0, number("=0.3-0.1-0.2"))
        assertEquals(-0.3, number("=-0.1-0.2"))
        assertEquals(4.0, number("=-2^2"))
        assertEquals(64.0, number("=2^3^2"))
        assertEquals(0.05, number("=5%"))
        assertEquals(-6.0, number("= 2 * -3"))
        assertEquals(2.0, number("=8/4"))
        assertEquals(1000.0, number("=1e3"))
        assertEquals(0.5, number("=.5"))
        assertEquals(25.0, number("=RESULT*2"))
        assertEquals(12.5, number("=result"))
        assertEquals(3.1415926536, number("=PI()"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=1/0"))
        assertEquals(FormulaErrorType.NUM, error("=(-8)^(1/3)"))
        assertEquals(FormulaErrorType.NUM, error("=1e200*1e200"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=(1/0)+1"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=1+(1/0)"))
    }

    @Test
    fun resultsAreNeverInfiniteOrNaN() {
        assertEquals(1000.0, number("=1E3"))
        assertEquals(0.02, number("=2E-2"))
        assertEquals(1e-320, number("=1e-320"))
        assertEquals(FormulaErrorType.NUM, error("=1e999"))
        assertEquals(FormulaErrorType.NUM, error("=1e308+1e308"))
        assertEquals(FormulaErrorType.NUM, error("=-1e308-1e308"))
    }

    @Test
    fun deeplyNestedFormulasFailInsteadOfOverflowing() {
        val depth = MAX_FORMULA_DEPTH + 1
        assertEquals(FormulaErrorType.ERROR, error("=" + "(".repeat(depth) + "1" + ")".repeat(depth)))
        assertEquals(FormulaErrorType.ERROR, error("=" + "-".repeat(depth) + "1"))
        assertEquals(FormulaErrorType.ERROR, error("=" + "+".repeat(depth) + "1"))
        assertEquals(FormulaErrorType.ERROR, error("=1" + "+1".repeat(MAX_FORMULA_DEPTH * 4)))
        assertEquals(2.0, number("=" + "(".repeat(MAX_FORMULA_DEPTH - 1) + "2" + ")".repeat(MAX_FORMULA_DEPTH - 1)))
        assertEquals(10.0, number("=1" + "+1".repeat(9)))
    }

    @Test
    fun textAndOtherValuesTurnIntoNumbersAsTheEngineTurnsThem() {
        assertEquals(12.0, number("""="3"*"4""""))
        assertEquals(1.0, number("=\"50%\"*2"))
        assertEquals(6.0, number("=\"$5\"+1"))
        assertEquals(6.0, number("=\"5$\"+1"))
        assertEquals(1.0, number("=\" \"+1"))
        assertEquals(2.0, number("=TRUE()+1"))
        assertEquals(1.0, number("""="2024-01-02"-"2024-01-01""""))
        assertEquals(45658.0, number("=\"01/01/2025\"+0"))
        assertEquals(1.0, number("""="2024-02-29"-"2024-02-28""""))
        assertEquals(0.03, number("=\"3\"%"))
        assertEquals(1.0, number("=A1+1"))
        listOf("=1+\"x\"", "=\"abc%\"+1", "=\"2023-02-29\"+0", "=\"2024-04-31\"+0", "=\"2024-13-01\"+0", "=-\"x\"").forEach {
            assertEquals(FormulaErrorType.VALUE, error(it), it)
        }
        assertEquals(FormulaErrorType.VALUE, error("""=QUERY_EXTRACT_CATEGORIES("q")&"""""))
        assertEquals(FormulaErrorType.VALUE, error("=QUERY_EXTRACT_CATEGORIES(\"one\")+1"))
        assertEquals("c1", text("""=QUERY_EXTRACT_CATEGORIES("one")&"""""))
    }

    @Test
    fun textJoinsAndComparesWithoutCaseOrAccents() {
        assertEquals("a1.5TRUE", text("=\"a\"&1.5&TRUE()"))
        assertEquals("xFALSE", text("=A1&\"x\"&FALSE()"))
        assertEquals("x", text("=+\"x\""))
        assertEquals("", text("=\"\""))
        assertEquals(true, bool("""="A"="a""""))
        assertEquals(true, bool("""="é"="E""""))
        assertEquals(true, bool("""="b">"A""""))
        assertEquals(true, bool("""="abc"<"abd""""))
        assertEquals(true, bool("""="02/01/2024"="2024-01-02""""))
        assertEquals(true, bool("=1<\"a\""))
        assertEquals(true, bool("=TRUE()>\"z\""))
        assertEquals(true, bool("=TRUE()>FALSE()"))
        assertEquals(true, bool("=0.1+0.2=0.3"))
        assertEquals(true, bool("=-0.1-0.2=-0.3"))
        assertEquals(true, bool("=1<>2"))
        assertEquals(true, bool("=2>=2"))
        assertEquals(false, bool("=1<=0"))
        assertEquals(false, bool("=1>2"))
        assertEquals(true, bool("=2>1"))
        assertEquals(true, bool("=A1=0"))
        assertEquals(true, bool("=0=A1"))
        assertEquals(true, bool("=A1=\"\""))
        assertEquals(true, bool("=A1=FALSE()"))
        assertEquals(true, bool("=A1=A1"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=1/0=1"))
    }

    @Test
    fun resultsAndFailuresComeBackAsActualShowsThem() {
        assertEquals(FormulaOutcome.Failed(null), evaluate("1+2"))
        assertEquals(FormulaOutcome.Value(FormulaValue.Empty), evaluate("=A1"))
        assertEquals(FormulaOutcome.Value(FormulaValue.Empty), evaluate("=IF(1,,2)"))
        assertEquals("c1", text("=QUERY_EXTRACT_CATEGORIES(\"q\")"))
        listOf("=(1", "=1+", "=SUM (1)", "=\"open").forEach { assertEquals(FormulaErrorType.ERROR, error(it), it) }
        assertEquals(FormulaErrorType.NAME, error("=FOO(1)"))
        assertEquals(FormulaErrorType.NAME, error("=missing+1"))
        assertEquals(FormulaErrorType.NA, error("=SUM()"))
        assertEquals(FormulaOutcome.Unsupported("TODAY"), evaluate("=TODAY()+1"))
        assertEquals(FormulaErrorType.NAME, error("=VLOOKUP(1)"))
        assertEquals(true, bool("=\tTRUE( )"))
    }

    @Test
    fun anUnsupportedPatternIsNotAnErrorIfErrorCanSwallow() {
        val calls =
            mapOf(
                "REGEXEXTRACT" to "REGEXEXTRACT(\"Rent\",\"(?<=R)e\")",
                "REGEXMATCH" to "REGEXMATCH(\"Rent\",\"(?<=R)e\")",
                "REGEXREPLACE" to "REGEXREPLACE(\"Rent\",\"(?<=R)e\",\"a\")",
            )
        for ((name, call) in calls) {
            assertEquals(FormulaOutcome.Unsupported(name), evaluate("=$call"))
            assertEquals(FormulaOutcome.Unsupported(name), evaluate("=IFERROR(IF($call,100,0),0)"))
        }
    }
}
