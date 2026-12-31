package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualRelease
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** The account group field and "has none of tags", which only newer budgets write, so every release reads them. */
class AccountGroupFiltersTest {
    private fun rows(vararg texts: String): List<JsonObject> = texts.map { Json.parseToJsonElement(it).jsonObject }

    private val transactions =
        rows(
            """{"id":"a","account":"chk","amount":-1,"notes":"#trip"}""",
            """{"id":"b","account":"sav","amount":-20,"notes":"#home"}""",
            """{"id":"c","account":"cash","amount":-300}""",
            """{"id":"p","account":"chk","amount":-9000,"isParent":true,"notes":"weekend"}""",
            """{"id":"p1","account":"cash","amount":-4000,"notes":"#trip","parentId":"p"}""",
            """{"id":"p2","account":"cash","amount":-5000,"parentId":"p"}""",
        )

    private fun total(
        field: String,
        op: String,
        value: String,
        release: ActualRelease = ActualRelease.ACTUAL_26_12,
    ): Long {
        val budget =
            FormulaBudget(
                transactions,
                emptyList(),
                emptyList(),
                emptyList(),
                rows(
                    """{"id":"chk","name":"Joint checking","account_group_id":"daily"}""",
                    """{"id":"sav","name":"Savings","account_group_id":"long"}""",
                    """{"id":"cash","name":"Cash"}""",
                ),
                emptyList(),
                "2026-03-20",
                release = release,
                accountGroups = rows("""{"id":"daily","name":"Everyday"}""", """{"id":"long","name":"Long term"}"""),
            )
        val json = Json.parseToJsonElement("""[{"field":"$field","op":"$op","value":$value}]""") as JsonArray
        return -budget.transactions.filter(ReportConditions.matcher(json, null, budget.release)).sumOf { it.amount }
    }

    @Test
    fun accountGroupsMatchByIdAndByName() {
        for (release in ActualRelease.entries) {
            fun group(
                op: String,
                value: String,
            ) = total("account_group", op, value, release)
            assertEquals(1, group("is", "\"daily\""))
            assertEquals(9300, group("is", "null"))
            assertEquals(9320, group("isNot", "\"daily\""))
            assertEquals(21, group("oneOf", """["daily","long"]"""))
            assertEquals(9320, group("notOneOf", """["daily"]"""))
            assertEquals(1, group("contains", "\"every\""))
            assertEquals(9320, group("doesNotContain", "\"every\""))
            assertEquals(20, group("matches", "\"^Long\""))
        }
        assertFailsWith<UnsupportedFilterException> { total("account_group", "onBudget", "null") }
    }

    @Test
    fun hasNoneOfTagsLeavesOutEveryNamedTag() {
        assertEquals(5320, total("notes", "hasNoneOfTags", "\"#trip\""))
        assertEquals(5300, total("notes", "hasNoneOfTags", "\"#trip #home\""))
        assertEquals(5320, total("notes", "hasNoneOfTags", "\"trip\""))
        assertEquals(0, total("notes", "hasNoneOfTags", "\" \""))
        assertEquals(5320, total("notes", "hasNoneOfTags", "\"#trip\"", ActualRelease.ACTUAL_26_11))
        assertFailsWith<UnsupportedFilterException> { total("imported_payee", "hasNoneOfTags", "\"#trip\"") }
    }
}
