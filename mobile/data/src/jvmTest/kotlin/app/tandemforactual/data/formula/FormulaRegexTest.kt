package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val FORMAT = FormulaNumberFormat(2, ",", ".", "$", 2, symbolAfter = false, spaceBetween = false)

private object OlderServer : FormulaData by FakeFormulaData {
    override val regexFunctions = false
}

/**
 * The REGEX functions checked against what Actual 27.1's own plugin gives, and JavaScript's regular expressions against
 * generated patterns, both recorded by `scripts/actual-fixtures/generate-formula-regex.mjs`.
 */
class FormulaRegexTest {
    private val fixture =
        Json.parseToJsonElement(checkNotNull(javaClass.getResource("/actual/formula-regex/v27.1.0.json")).readText()).jsonObject

    @Test
    fun formulasComeOutAsInActual() {
        fixture.getValue("formulas").jsonArray.map { it.jsonObject }.forEach { case ->
            val formula = case.text("formula")
            val outcome = evaluate(formula)
            if ("error" in case) {
                assertEquals(FormulaOutcome.Failed(FormulaErrorType.valueOf(case.text("error"))), outcome, formula)
            } else {
                assertValue(case.getValue("value").jsonPrimitive, outcome, formula)
            }
        }
    }

    @Test
    fun patternsMatchAsJavaScriptMatchesThemOrAreLeftOut() {
        var compared = 0
        fixture.getValue("patterns").jsonArray.map { it.jsonObject }.forEach { case ->
            val pattern = case.text("pattern")
            val flags = case.text("flags")
            val label = "/$pattern/$flags on ${case["text"]}"
            try {
                if ("invalid" in case) {
                    FormulaRegex("", pattern, flags)
                    error("$label should be refused")
                }
                val text = case.text("text")
                val replacement = case.text("replacement")
                assertEquals(case.getValue("test").jsonPrimitive.boolean, FormulaRegex(text, pattern, flags).test(), label)
                val found = case.getValue("extract").jsonArray.map { it.jsonPrimitive.content }
                assertEquals(found, FormulaRegex(text, pattern, flags).extract(), label)
                val replaced = FormulaRegex(text, pattern, flags).replace(replacement)
                assertEquals(case.text("replaced"), replaced, "$label with $replacement")
                compared++
            } catch (_: RegexInvalidException) {
                assertTrue("invalid" in case, "$label is valid in JavaScript")
            } catch (_: RegexUnsupportedException) {
                // Left uncalculated, which is never wrong.
            }
        }
        assertTrue(compared >= 600, "only $compared patterns were compared")
    }

    @Test
    fun patternsThatCouldDifferAreNotCalculated() {
        listOf(
            """"a","\p{L}"""",
            """"a","\q"""",
            """"a","a{"""",
            """"a","(?<=a)b"""",
            """"a","(?i:a)"""",
            """"a","\1"""",
            """"a","\07"""",
            """"a","a","u"""",
            """"a","ω","i"""",
            """"a","(?=a)*"""",
            """"a","a{5000}"""",
        ).forEach { args ->
            assertEquals(FormulaOutcome.Unsupported("REGEXMATCH"), evaluate("=REGEXMATCH($args)"), args)
        }
    }

    @Test
    fun aPatternThatWouldRunForAgesIsGivenUp() {
        val text = "a".repeat(40) + "!"
        assertEquals(FormulaOutcome.Unsupported("REGEXMATCH"), evaluate("""=REGEXMATCH("$text","^(a+)+$")"""))
        assertEquals(FormulaOutcome.Unsupported("REGEXEXTRACT"), evaluate("""=REGEXEXTRACT("$text","(a|a)*b","g")"""))
        val long = "a".repeat(5000)
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("$long","^a*$")"""))
        assertEquals(FormulaOutcome.Unsupported("REGEXREPLACE"), evaluate("""=REGEXREPLACE("$long","a","aaaa")"""))
    }

    @Test
    fun aListIsOnlyReadByConcatenate() {
        val list = """REGEXEXTRACT("a1b2","\d","g")"""
        listOf("SUM($list)", "IF(1,$list)", "IFERROR($list,1)", "-$list", "$list&\"\"").forEach { formula ->
            assertEquals(FormulaOutcome.Unsupported("REGEXEXTRACT"), evaluate("=$formula"), formula)
        }
    }

    @Test
    fun anOlderServersActualHasNoSuchFunction() {
        val evaluator = FormulaEvaluator(OlderServer, FORMAT) { null }
        assertEquals(FormulaOutcome.Failed(FormulaErrorType.NAME), evaluator.evaluate("""=REGEXMATCH("a","a")"""))
        assertEquals(
            FormulaOutcome.Value(FormulaValue.Number(0.0)),
            evaluator.evaluate("""=IFERROR(REGEXMATCH("a","a"),0)"""),
        )
    }

    @Test
    fun controlEscapesAndCharacterClassEscapesMatchAsInJavaScript() {
        assertTrue(FormulaRegex("a\rb", """\r""", "").test())
        assertFalse(FormulaRegex("a\nb", """\r""", "").test())
        assertTrue(FormulaRegex("a\tb", """\t""", "").test())
        assertFalse(FormulaRegex("a b", """\t""", "").test())
        assertTrue(FormulaRegex("a\u000Cb", """\f""", "").test())
        assertFalse(FormulaRegex("a b", """\f""", "").test())
        assertTrue(FormulaRegex("a\u000Bb", """\v""", "").test())
        assertFalse(FormulaRegex("a b", """\v""", "").test())
        assertTrue(FormulaRegex("\b", """[\b]""", "").test())
        assertFalse(FormulaRegex("b", """[\b]""", "").test())
        assertTrue(FormulaRegex("\t", """[\b-\t]""", "").test())
        assertFalse(FormulaRegex("\n", """[\b-\t]""", "").test())
        assertTrue(FormulaRegex("a\tb", """[\r\t\f\v]""", "").test())
        assertFalse(FormulaRegex("ab", """[\r\t\f\v]""", "").test())
    }

    @Test
    fun namedAndCaseInsensitiveBackreferencesMatchOrAreLeftOut() {
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("aa","(?<w>a)\k<w>")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(false)), evaluate("""=REGEXMATCH("ab","(?<w>a)\k<w>")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("aA","(?<w>a)\k<w>","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Text("abc")), evaluate("""=REGEXEXTRACT("abcabc","(?<w>[a-c]+)\k<w>")"""))

        listOf(
            """"k","\k"""",
            """"kx","\kx"""",
            """"a","\k<w>"""",
            """"aa","\k<w>(?<w>a)"""",
            """"aa","(?<a>a)\k<b>"""",
            """"ωΩ","(.)\1","i"""",
            """"µM","(.)\1","i"""",
        ).forEach { args ->
            assertEquals(FormulaOutcome.Unsupported("REGEXMATCH"), evaluate("=REGEXMATCH($args)"), args)
        }

        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("Aa","(.)\1","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(false)), evaluate("""=REGEXMATCH("Ab","(.)\1","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("éÉ","(.)\1","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(false)), evaluate("""=REGEXMATCH("€$","(.)\1","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(false)), evaluate("""=REGEXMATCH("×÷","(.)\1","i")"""))
        assertEquals(FormulaOutcome.Value(FormulaValue.Bool(true)), evaluate("""=REGEXMATCH("ωω","(.)\1","i")"""))
        assertTrue(RegexCharSet.sameLetter('a', 'a'))
        assertTrue(RegexCharSet.sameLetter('a', 'A'))
        assertFalse(RegexCharSet.sameLetter('a', 'b'))
    }

    private fun evaluate(formula: String) = FormulaEvaluator(FakeFormulaData, FORMAT) { null }.evaluate(formula)

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun assertValue(
        expected: JsonPrimitive,
        outcome: FormulaOutcome,
        formula: String,
    ) {
        val value = (outcome as? FormulaOutcome.Value)?.value
        val bool = expected.booleanOrNull.takeIf { !expected.isString }
        when {
            expected.isString -> assertEquals(FormulaValue.Text(expected.content), value, formula)
            bool != null -> assertEquals(FormulaValue.Bool(bool), value, formula)
            else -> assertEquals(expected.double, (value as FormulaValue.Number).value, 1e-9, formula)
        }
    }
}
