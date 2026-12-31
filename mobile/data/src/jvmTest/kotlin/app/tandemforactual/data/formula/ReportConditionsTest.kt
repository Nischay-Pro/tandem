package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray

class ReportConditionsTest {
    private val lunch =
        ReportTransaction(
            account = "acc",
            amount = -500,
            date = "2026-03-15",
            payee = "p1",
            category = "c1",
            categoryGroup = "g1",
            notes = "Lunch #food",
            importedPayee = "CAFÉ ROMA",
            cleared = true,
            reconciled = false,
            transfer = false,
            parent = false,
            accountOffBudget = false,
            names = mapOf("account" to "Checking", "payee" to "Café Roma", "category" to "Food", "category_group" to "Everyday"),
        )
    private val blank =
        lunch.copy(
            account = null,
            payee = null,
            category = null,
            categoryGroup = null,
            notes = null,
            accountOffBudget = null,
            names = emptyMap(),
        )

    private fun matches(
        conditions: String,
        transaction: ReportTransaction = lunch,
        op: String? = null,
    ): Boolean = ReportConditions.matcher(Json.parseToJsonElement(conditions) as JsonArray, op, ActualRelease.newest)(transaction)

    private fun one(
        field: String,
        op: String,
        value: String,
        transaction: ReportTransaction = lunch,
        options: String = "null",
    ) = matches("""[{"field":"$field","op":"$op","value":$value,"options":$options}]""", transaction)

    @Test
    fun conditionsJoinWithAndOrOr() {
        assertTrue(ReportConditions.matcher(null, null, ActualRelease.newest)(lunch))
        val both = """[{"field":"payee","op":"is","value":"p1"},{"field":"payee","op":"is","value":"p2"}]"""
        assertFalse(matches(both))
        assertTrue(matches(both, op = "or"))
        assertFalse(matches(both, op = "and"))
    }

    @Test
    fun anUnfinishedSavedFilterChoiceIsLeftOutAsActualLeavesItOut() {
        for (saved in listOf("""{"field":"saved","value":null}""", """{"field":"saved","op":"is","value":"f1"}""")) {
            assertTrue(matches("[$saved]"), saved)
            assertTrue(matches("""[{"field":"payee","op":"is","value":"p1"},$saved]"""), saved)
            assertFalse(matches("""[{"field":"payee","op":"is","value":"p2"},$saved]""", op = "or"), saved)
        }
    }

    @Test
    fun aConditionTandemDoesNotKnowIsNeverLeftOut() {
        val unknown =
            listOf(
                """{"field":"account_type","op":"is","value":"g1"}""",
                """{"field":"payee_name","op":"is","value":"x"}""",
                """{"field":"payee","op":"soundsLike","value":"p1"}""",
                """{"field":"amount","op":"contains","value":1}""",
                """{"field":"payee","op":"onBudget"}""",
                """{"field":"imported_payee","op":"hasTags","value":"#x"}""",
                """{"op":"is"}""",
                """{"field":"notes"}""",
                "\"text\"",
            )
        for (condition in unknown) {
            assertFailsWith<UnsupportedFilterException>(condition) { matches("[$condition]") }
            val besideOneThatMatches = """[{"field":"payee","op":"is","value":"p1"},$condition]"""
            assertFailsWith<UnsupportedFilterException>(condition) { matches(besideOneThatMatches, op = "or") }
            assertFailsWith<UnsupportedFilterException>(condition) { matches(besideOneThatMatches, op = "and") }
        }
    }

    @Test
    fun idFieldsMatchIdsAndTheirNames() {
        assertTrue(one("category", "is", "null", blank))
        assertFalse(one("category", "is", "null", blank.copy(transfer = true)))
        assertTrue(one("category", "isNot", "null"))
        assertFalse(one("category", "isNot", "null", lunch.copy(parent = true)))
        assertTrue(one("category", "contains", "null"))
        assertFalse(one("category", "doesNotContain", "null"))
        assertTrue(one("payee", "is", "\"p1\""))
        assertTrue(one("payee", "is", "null", blank))
        assertTrue(one("payee", "isNot", "\"p2\""))
        assertTrue(one("payee", "isNot", "\"p1\"", blank))
        assertTrue(one("payee", "oneOf", """["p1","p2"]"""))
        assertFalse(one("payee", "oneOf", "[]"))
        assertTrue(one("payee", "oneOf", "\"p1\""))
        assertTrue(one("payee", "notOneOf", """["p2"]"""))
        assertTrue(one("payee", "notOneOf", """["p1"]""", blank))
        assertFalse(one("payee", "notOneOf", "[]"))
        assertTrue(one("payee", "contains", "\"cafe\""))
        assertTrue(one("payee", "contains", "\"caf? r%a\""))
        assertFalse(one("payee", "contains", "\"x\"", blank))
        assertTrue(one("payee", "doesNotContain", "\"zzz\""))
        assertTrue(one("payee", "doesNotContain", "\"zzz\"", blank))
        assertFalse(one("payee", "doesNotContain", "\"roma\""))
        assertFalse(one("category", "matches", "\"^fo\""))
        assertTrue(one("category", "matches", "\"^Fo\""))
        assertTrue(one("category", "is", "\"c1\""))
        assertTrue(one("category_group", "is", "\"g1\""))
        assertTrue(one("category_group", "contains", "\"every\""))
        assertTrue(one("account", "is", "\"acc\""))
        assertTrue(one("account", "onBudget", "null"))
        assertFalse(one("account", "offBudget", "null"))
        assertFalse(one("account", "onBudget", "null", blank))
    }

    @Test
    fun likeAndRegexpMatchAsActualsSqliteFunctionsDo() {
        assertTrue(ReportConditions.like("50% off", "50\\%"))
        assertFalse(ReportConditions.like("500 off", "50\\%"))
        assertTrue(ReportConditions.like("a\\b", "a\\\\b"))
        assertTrue(ReportConditions.like("a.b", "a.b"))
        assertFalse(ReportConditions.like("axb", "a.b"))
        assertFalse(ReportConditions.like(null, "a"))
        assertTrue(ReportConditions.like("Große Straße", "strasse"))
        assertTrue(ReportConditions.like("Łódź", "LODZ"))
        assertFalse(ReportConditions.regexp("(", "("))
        assertTrue(ReportConditions.regexp("^$", null))
    }

    @Test
    fun textFieldsCompareInLowerCase() {
        assertTrue(one("imported_payee", "oneOf", """["café roma",""]"""))
        assertTrue(one("imported_payee", "notOneOf", """["x"]"""))
        assertTrue(one("imported_payee", "oneOf", "\"x\""))
        assertTrue(one("notes", "is", "5"))
        assertTrue(one("notes", "contains", "\"\""))
        assertTrue(one("notes", "is", "\"\"", blank))
        assertFalse(one("notes", "is", "\"\""))
        assertTrue(one("notes", "is", "\"LUNCH #FOOD\""))
        assertTrue(one("notes", "isNot", "\"x\""))
        assertTrue(one("notes", "isNot", "\"x\"", blank))
        assertTrue(one("notes", "contains", "\"lunch\""))
        assertTrue(one("notes", "doesNotContain", "\"dinner\""))
        assertTrue(one("notes", "doesNotContain", "\"dinner\"", blank))
        assertFalse(one("notes", "doesNotContain", "\"lunch\""))
        assertTrue(one("notes", "matches", "\"^lunch\""))
        assertTrue(one("notes", "hasTags", "\"#food\""))
        assertFalse(one("notes", "hasTags", "\"food #drink\""))
        assertTrue(one("notes", "hasAnyTag", "\"#drink #food\""))
        assertFalse(one("notes", "hasTags", "\"###\""))
    }

    @Test
    fun amountsCompareInCentsWithInflowAndOutflow() {
        assertTrue(one("amount", "is", "-500"))
        assertTrue(one("amount", "gt", "-600"))
        assertTrue(one("amount", "gte", "-500"))
        assertFalse(one("amount", "lt", "-500"))
        assertFalse(one("amount", "lte", "-600"))
        assertTrue(one("amount", "is", "500", options = """{"outflow":true,"inflow":true}"""))
        assertFalse(one("amount", "is", "500", options = """{"inflow":true}"""))
        assertTrue(one("amount", "is", "500", lunch.copy(amount = 500), options = """{"inflow":true}"""))
        assertTrue(one("amount", "isapprox", "520", options = """{"outflow":true}"""))
        assertTrue(one("amount", "isapprox", "-520"))
        assertFalse(one("amount", "isapprox", "-600"))
        assertTrue(one("amount", "isbetween", """{"num1":-400,"num2":-600}"""))
        assertTrue(one("amount", "isbetween", """{"num1":400,"num2":600}""", options = """{"outflow":true}"""))
        assertFalse(one("amount", "isbetween", """{"num1":400,"num2":600}""", options = """{"inflow":true}"""))
        assertTrue(one("amount", "isbetween", """{"num1":400,"num2":600}""", lunch.copy(amount = 450), """{"inflow":true}"""))
        assertTrue(one("amount", "isbetween", "5"))
        assertTrue(one("amount", "isbetween", """{"num1":1}"""))
        assertTrue(one("amount", "is", "\"5\""))
    }

    @Test
    fun datesMatchDaysMonthsYearsAndRanges() {
        assertTrue(one("date", "is", "\"2026-03-15\""))
        assertTrue(one("date", "is", "\"2026-03\""))
        assertTrue(one("date", "is", "\"2026\""))
        assertFalse(one("date", "is", "\"2026-04\""))
        assertTrue(one("date", "is", "\"2026-02-30\""))
        assertTrue(one("date", "is", "\"20260\""))
        assertTrue(one("date", "is", "null"))
        assertTrue(one("date", "isapprox", "\"2026-03-13\""))
        assertFalse(one("date", "isapprox", "\"2026-03-12\""))
        assertTrue(one("date", "isapprox", "\"2026-03\""))
        assertTrue(one("date", "gt", "\"2026-03-01\""))
        assertFalse(one("date", "lt", "\"2026-03-01\""))
        assertTrue(one("date", "isbetween", """{"num1":"2026-03-31","num2":"2026-03-01"}"""))
        assertFalse(one("date", "isbetween", """{"num1":"2026-04-01","num2":"2026-04-30"}"""))
        assertTrue(one("date", "isbetween", """{"num1":"2026-03","num2":"2026-03-01"}"""))
        assertTrue(one("date", "isbetween", "\"2026-03-01\""))
        assertTrue(one("date", "gt", """{"frequency":"monthly"}"""))
        assertFailsWith<UnsupportedFilterException> { one("date", "is", """{"frequency":"monthly"}""") }
    }

    @Test
    fun flagsMatchTheirValue() {
        assertTrue(one("cleared", "is", "true"))
        assertFalse(one("reconciled", "is", "true"))
        assertTrue(one("transfer", "is", "false"))
        assertTrue(one("parent", "is", "false"))
        assertTrue(one("cleared", "is", "\"false\""))
        assertEquals(false, one("cleared", "is", "false"))
    }
}
