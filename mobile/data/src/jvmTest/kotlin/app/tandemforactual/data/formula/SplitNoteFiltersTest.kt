package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Actual's `split-parent-note-filter` cases. */
class SplitNoteFiltersTest {
    private fun line(
        id: String,
        amount: Long,
        notes: String? = null,
        parent: String? = null,
        split: Boolean = false,
    ): JsonObject {
        val note = notes?.let { ""","notes":"$it"""" }.orEmpty()
        val of = parent?.let { ""","parentId":"$it"""" }.orEmpty()
        return Json
            .parseToJsonElement("""{"id":"$id","date":"2026-01-05","amount":$amount,"isParent":$split$note$of}""")
            .jsonObject
    }

    private val rows =
        listOf(
            line("single", -5000, "#trip"),
            line("hotel", -100000, "#trip", split = true),
            line("room", -75000, parent = "hotel"),
            line("meals", -25000, parent = "hotel"),
            line("store", -14073, "market", split = true),
            line("mine", -4073, "mine", parent = "store"),
            line("rest", -10000, parent = "store"),
        )

    private fun total(
        release: ActualRelease,
        vararg conditions: Pair<String, String>,
    ): Long {
        val budget =
            FormulaBudget(rows, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "2026-03-20", release = release)
        val json = conditions.joinToString(",", "[", "]") { (op, value) -> """{"field":"notes","op":"$op","value":"$value"}""" }
        val match = ReportConditions.matcher(Json.parseToJsonElement(json) as JsonArray, null, budget.release)
        return budget.transactions.filter(match).sumOf { it.amount }
    }

    private fun check(
        before: Long,
        after: Long,
        vararg conditions: Pair<String, String>,
    ) {
        assertEquals(before, total(ActualRelease.ACTUAL_26_11, *conditions), "26.11 ${conditions.toList()}")
        assertEquals(before, total(ActualRelease.ACTUAL_26_12, *conditions), "26.12 ${conditions.toList()}")
        assertEquals(after, total(ActualRelease.ACTUAL_27_1, *conditions), "27.1 ${conditions.toList()}")
    }

    @Test
    fun aPartMatchesItsSplitsNoteFrom271() {
        check(-5000, -105000, "contains" to "#trip")
        check(-5000, -105000, "hasTags" to "#trip")
        check(-5000, -105000, "hasAnyTag" to "#trip #home")
        check(-5000, -105000, "is" to "#trip")
        check(-5000, -105000, "matches" to "^#tr")
        check(0, -14073, "contains" to "market")
        check(-4073, -4073, "is" to "mine")
    }

    @Test
    fun aPartIsLeftOutWhenItOrItsSplitHasTheTextFrom271() {
        check(0, -10000, "contains" to "market", "doesNotContain" to "mine")
        check(-114073, -14073, "doesNotContain" to "#trip")
    }

    @Test
    fun emptyNotesAndOtherThanStayWithThePartsOwnNote() {
        check(-110000, -110000, "is" to "")
        check(-114073, -114073, "isNot" to "#trip")
    }
}
