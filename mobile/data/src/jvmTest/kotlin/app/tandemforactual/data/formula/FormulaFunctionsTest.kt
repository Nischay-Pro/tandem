package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals

class FormulaFunctionsTest {
    @Test
    fun aggregatesCountNumbersAndCoerceTheirArguments() {
        assertEquals(4.0, number("=SUM(1,\"2\",TRUE())"))
        assertEquals(-5.0, number("=MAX(A1,-5)"))
        assertEquals(0.0, number("=MIN(A1)"))
        assertEquals(1.0, number("=MIN(3,1,2)"))
        assertEquals(6.0, number("=PRODUCT(2,3)"))
        assertEquals(1.5, number("=AVERAGE(1,2)"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=AVERAGE(QUERY_EXTRACT_CATEGORIES(\"none\"))"))
        assertEquals(FormulaErrorType.VALUE, error("=SUM(\"x\")"))
        assertEquals(FormulaErrorType.VALUE, error("=MAX(\"a\",1)"))
        assertEquals(FormulaErrorType.NUM, error("=PRODUCT(1e200,1e200)"))
    }

    @Test
    fun mathRoundsAndDividesAsTheEngineDoes() {
        assertEquals(3.0, number("=ABS(-3)"))
        assertEquals(FormulaErrorType.VALUE, error("=ABS(\"x\")"))
        assertEquals(3.0, number("=SQRT(9)"))
        assertEquals(FormulaErrorType.NUM, error("=SQRT(-1)"))
        assertEquals(8.0, number("=POWER(2,3)"))
        assertEquals(-1.0, number("=SIGN(-2)"))
        assertEquals(-2.0, number("=INT(-1.5)"))
        assertEquals(1.0, number("=IF(TRUE, 1, 2)"))
        assertEquals(2.0, number("=IF(false, 1, 2)"))
        assertEquals(1.0, number("=INT(1.5)"))
        assertEquals(1.0, number("=MOD(-3,2)"))
        assertEquals(-1.0, number("=MOD(3,-2)"))
        assertEquals(1.0, number("=MOD(3,2)"))
        assertEquals(0.0, number("=MOD(4,2)"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=MOD(1,0)"))
        assertEquals(3.0, number("=ROUND(2.5)"))
        assertEquals(-3.0, number("=ROUND(-2.5,0)"))
        assertEquals(1200.0, number("=ROUND(1234.5678,-2)"))
        assertEquals(-1.3, number("=ROUNDUP(-1.21,1)"))
        assertEquals(1.3, number("=ROUNDUP(1.21,1)"))
        assertEquals(1.2, number("=ROUNDDOWN(1.29,1)"))
        assertEquals(-1.0, number("=TRUNC(-1.5)"))
        assertEquals(FormulaErrorType.NA, error("=ROUND(1,2,3)"))
    }

    @Test
    fun logicPicksBranchesAndPassesErrorsOn() {
        assertEquals("y", text("=IF(1,\"y\")"))
        assertEquals(false, bool("=IF(0,\"y\")"))
        assertEquals(1.0, number("=IF(\"true\",1,2)"))
        assertEquals(2.0, number("=IF(\"\",1,2)"))
        assertEquals(2.0, number("=IF(A1,1,2)"))
        assertEquals(FormulaErrorType.VALUE, error("=IF(\"x\",1)"))
        assertEquals(FormulaErrorType.NA, error("=IF(1)"))
        assertEquals("bad", text("=IFERROR(1/0,\"bad\")"))
        assertEquals(2.0, number("=IFERROR(2,\"bad\")"))
        assertEquals(true, bool("=AND(1,TRUE())"))
        assertEquals(false, bool("=AND(1,0)"))
        assertEquals(false, bool("=OR(0,\"false\")"))
        assertEquals(true, bool("=OR(0,1)"))
        assertEquals(true, bool("=NOT(0)"))
        assertEquals(FormulaErrorType.NA, error("=AND()"))
        assertEquals(FormulaErrorType.VALUE, error("=AND(1,\"x\")"))
        assertEquals(FormulaErrorType.NA, error("=NOT(1,2)"))
        assertEquals(false, bool("=FALSE()"))
    }

    @Test
    fun textFunctionsWorkOnTheTextOfTheirArguments() {
        assertEquals("a1TRUE", text("=CONCATENATE(\"a\",1,TRUE())"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=CONCATENATE(\"a\",1/0)"))
        assertEquals(4.0, number("=LEN(12.30)"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=LEN(1/0)"))
        assertEquals("ÉA", text("=UPPER(\"éa\")"))
        assertEquals("ab", text("=LOWER(\"AB\")"))
        assertEquals("a b", text("=TRIM(\"  a   b \")"))
        assertEquals("he", text("=LEFT(\"hello\",2)"))
        assertEquals("h", text("=LEFT(\"hi\")"))
        assertEquals("llo", text("=RIGHT(\"hello\",3)"))
        assertEquals("hi", text("=RIGHT(\"hi\",9)"))
        assertEquals("", text("=RIGHT(\"hi\",0)"))
        assertEquals(FormulaErrorType.VALUE, error("=LEFT(\"hi\",-1)"))
        assertEquals(FormulaErrorType.VALUE, error("""=LEFT("hi","x")"""))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=LEFT(1/0)"))
    }

    @Test
    fun actualsQueryFunctionsReadTheCardsNamedQueries() {
        assertEquals(-123.45, number("=QUERY(\"spend\")"))
        assertEquals(0.0, number("=QUERY(\"other\")"))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("=QUERY(1/0)"))
        assertEquals(3.0, number("=QUERY_COUNT(\"spend\")"))
        assertEquals(500.0, number("=BALANCE_OF(\"Checking\")"))
        assertEquals("2026-01", text("=QUERY_EXTRACT_TIMEFRAME_START(\"q\")"))
        assertEquals("2026-03", text("=QUERY_EXTRACT_TIMEFRAME_END(\"q\")"))
        assertEquals(FormulaErrorType.NA, error("=QUERY()"))
        assertEquals(
            2.0,
            number("""=BUDGET_QUERY("Spent",QUERY_EXTRACT_CATEGORIES("q"),QUERY_EXTRACT_TIMEFRAME_START("q"),"2026-03")"""),
        )
        assertEquals(listOf("spent", listOf("c1", "c2"), "2026-01", "2026-03"), FakeFormulaData.lastBudget)
        assertEquals(3.0, number("""=BUDGET_QUERY("budgeted","a, b,,c","2026-01","2026-01")"""))
        assertEquals(1.0, number("""=BUDGET_QUERY("budgeted",5,"2026-01","2026-01")"""))
        assertEquals(listOf("budgeted", listOf("5"), "2026-01", "2026-01"), FakeFormulaData.lastBudget)
        assertEquals(0.0, number("""=BUDGET_QUERY("budgeted",A1,"2026-01","2026-01")"""))
        assertEquals(0.0, number("""=BUDGET_QUERY("budgeted",QUERY_EXTRACT_CATEGORIES("none"),"2026-01","2026-01")"""))
        assertEquals(FormulaErrorType.VALUE, error("""=BUDGET_QUERY("bad","a","x","y")"""))
        assertEquals(FormulaErrorType.DIV_BY_ZERO, error("""=BUDGET_QUERY(1/0,"a","x","y")"""))
        assertEquals(FormulaErrorType.NA, error("=BUDGET_QUERY(1)"))
    }

    @Test
    fun actualsNumberFormattingFollowsTheBudgetsSettings() {
        assertEquals(123.45, number("=INTEGER_TO_AMOUNT(12345)"))
        assertEquals(5.0, number("=INTEGER_TO_AMOUNT(5,0)"))
        assertEquals("3", text("=FIXED(2.5)"))
        assertEquals("-1.23", text("=FIXED(-1.234,2)"))
        assertEquals("0.050", text("=FIXED(0.05,3)"))
        assertEquals("150000000000000000000.00000", text("=FIXED(150000000000000000000,5)"))
        assertEquals("1e+21", text("=FIXED(1000000000000000000000,2)"))
        assertEquals("-1.5e+22", text("=FIXED(-15000000000000000000000,1)"))
        assertEquals(FormulaErrorType.VALUE, error("=FIXED(1,-1)"))
        assertEquals(FormulaErrorType.VALUE, error("=FIXED(\"x\")"))
        assertEquals("1,234,567.89", text("=FORMATNUMBER(1234567.891)"))
        assertEquals("-1,235", text("=FORMATNUMBER(-1234.5,0)"))
        assertEquals("1.234,5", text("""=FORMATNUMBER(1234.5,1,".",",")"""))
        assertEquals(FormulaErrorType.VALUE, error("=FORMATNUMBER(\"x\")"))
        assertEquals(FormulaErrorType.VALUE, error("=FORMATNUMBER(1,200)"))
        assertEquals("-$1,234.50", text("=FORMATCURRENCY(-1234.5)"))
        assertEquals("1.235 €", text("""=FORMATCURRENCY(1234.5,"€",0,".",",","after",TRUE())"""))
        assertEquals("£1.00", text("""=FORMATCURRENCY(1,"£",2,",",".","middle")"""))
        assertEquals("$5.00", text("""=FORMATCURRENCY(5,"$",2,",",".","before",FALSE())"""))
        assertEquals(FormulaErrorType.VALUE, error("""=FORMATCURRENCY(5,"$",2,",",".","before","x")"""))
        assertEquals(FormulaErrorType.VALUE, error("=FORMATCURRENCY(\"x\")"))
        assertEquals(FormulaErrorType.VALUE, error("=FORMATCURRENCY(1,\"$\",200)"))
        val after = FormulaNumberFormat(0, " ", ",", "kr", 2, symbolAfter = true, spaceBetween = true)
        assertEquals(FormulaOutcome.Value(FormulaValue.Text("1 235 kr")), evaluate("=FORMATCURRENCY(1234.5,\"kr\",0)", after))
        assertEquals(FormulaOutcome.Value(FormulaValue.Text("1 235")), evaluate("=FORMATNUMBER(1234.5)", after))
    }
}
