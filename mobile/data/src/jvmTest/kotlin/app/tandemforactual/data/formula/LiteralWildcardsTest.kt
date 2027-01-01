package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject

/** `%` and `?` in "contains" filters, which match anything up to Actual 26.12 and only themselves from 27.1. */
class LiteralWildcardsTest {
    private val rows =
        listOf(
            """{"id":"a","amount":-1,"notes":"100% cotton","imported_payee":"WHY? CAFE"}""",
            """{"id":"b","amount":-20,"notes":"100 cotton","imported_payee":"WHYX CAFE"}""",
            """{"id":"c","amount":-300,"notes":"a\\b"}""",
        ).map { Json.parseToJsonElement(it).jsonObject }

    private fun check(
        field: String,
        op: String,
        value: String,
        before: Long,
        after: Long,
    ) {
        for (release in ActualRelease.entries) {
            val budget =
                FormulaBudget(rows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "2026-03-20", release = release)
            val json = Json.parseToJsonElement("""[{"field":"$field","op":"$op","value":"$value"}]""") as JsonArray
            val match = ReportConditions.matcher(json, null, budget.release)
            val expected = if (release == ActualRelease.ACTUAL_27_1) after else before
            assertEquals(expected, -budget.transactions.filter(match).sumOf { it.amount }, "$release $field $op $value")
        }
    }

    @Test
    fun percentAndQuestionMarkStandForThemselvesFrom271() {
        check("notes", "contains", "0%", 21, 1)
        check("notes", "doesNotContain", "0%", 300, 320)
        check("imported_payee", "contains", "y?", 21, 1)
    }

    @Test
    fun aBackslashBeforeThemStaysTheTextItIs() {
        check("notes", "contains", """a\\b""", 300, 300)
    }
}
