package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ACCOUNT_GROUP_FIELD
import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.actual.HAS_NONE_OF_TAGS
import app.tandemforactual.data.actual.normalisedText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One transaction as a report query sees it, with the names its conditions can match on. */
internal data class ReportTransaction(
    val account: String?,
    val amount: Long,
    val date: String,
    val payee: String?,
    val category: String?,
    val categoryGroup: String?,
    val notes: String?,
    val importedPayee: String?,
    val cleared: Boolean,
    val reconciled: Boolean,
    val transfer: Boolean,
    val parent: Boolean,
    val accountOffBudget: Boolean?,
    val names: Map<String, String?>,
    val id: String? = null,
    val transferId: String? = null,
    val sortOrder: Double = 0.0,
    val startingBalance: Boolean = false,
    /** The split's own note, on a part whose filters read it too. */
    val parentNotes: String? = null,
    val accountGroup: String? = null,
)

internal typealias ReportMatch = (ReportTransaction) -> Boolean

/** Actual's report filters (`conditionsToAQL`): a saved filter's conditions as a test on each transaction. */
internal object ReportConditions {
    private val TAG_OPS = setOf("hasTags", "hasAnyTag", HAS_NONE_OF_TAGS)
    private val FIELD_TYPES =
        mapOf(
            "imported_payee" to "string",
            "payee" to "id",
            "date" to "date",
            "notes" to "string",
            "amount" to "number",
            "category" to "id",
            "category_group" to "id",
            "account" to "id",
            ACCOUNT_GROUP_FIELD to "id",
            "cleared" to "boolean",
            "reconciled" to "boolean",
            "transfer" to "boolean",
            "parent" to "boolean",
        )
    private val TYPE_OPS =
        mapOf(
            "date" to setOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte"),
            "number" to setOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte"),
            "id" to setOf("is", "contains", "matches", "oneOf", "isNot", "doesNotContain", "notOneOf", "onBudget", "offBudget"),
            "string" to setOf("is", "contains", "matches", "oneOf", "isNot", "doesNotContain", "notOneOf") + TAG_OPS,
            "boolean" to setOf("is"),
        )
    private val DISALLOWED =
        mapOf(
            "imported_payee" to TAG_OPS,
            "payee" to setOf("onBudget", "offBudget"),
            "notes" to setOf("oneOf", "notOneOf"),
            "category" to setOf("onBudget", "offBudget"),
            "category_group" to setOf("onBudget", "offBudget"),
            ACCOUNT_GROUP_FIELD to setOf("onBudget", "offBudget"),
        )
    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")
    private val CONTAINS_OPS = setOf("contains", "doesNotContain")
    private val LIKE_MARKS = Regex("""[\\%?]""")

    /**
     * Every condition joined by [op]. As in Actual, one whose value it rejects is left out, and so is an unfinished
     * "Saved filters" choice, which its filter menu can save. A condition Tandem doesn't know fails instead, since
     * leaving it out would count what the filter excludes.
     */
    fun matcher(
        conditions: JsonArray?,
        op: String?,
        release: ActualRelease,
    ): ReportMatch {
        val used = conditions.orEmpty().filterNot { (it as? JsonObject)?.field("field") == "saved" }
        requireSupported(used)
        val tests = used.mapNotNull { condition(it.jsonObject, release) }
        return when {
            tests.isEmpty() -> { _ -> true }
            op == "or" -> { t -> tests.any { it(t) } }
            else -> { t -> tests.all { it(t) } }
        }
    }

    /** Fails when any of [conditions] has a field or operator Tandem doesn't know, such as one a newer Actual added. */
    fun requireSupported(conditions: List<JsonElement>) {
        if (!conditions.all { it is JsonObject && supported(it) }) throw UnsupportedFilterException()
    }

    private fun supported(json: JsonObject): Boolean {
        val field = json.field("field")
        val op = json.field("op")
        return op in TYPE_OPS[FIELD_TYPES[field]].orEmpty() && op !in DISALLOWED[field].orEmpty()
    }

    private fun condition(
        json: JsonObject,
        release: ActualRelease,
    ): ReportMatch? {
        val (field, op) = listOf("field", "op").map { json.getValue(it).jsonPrimitive.content }
        val saved = json["value"] ?: JsonNull
        val value = if (release.literalWildcards && op in CONTAINS_OPS) literal(saved) else saved
        val options = json["options"] as? JsonObject
        return when (FIELD_TYPES[field]) {
            "id" -> ReportTextConditions.id(field, op, value)
            "string" -> ReportTextConditions.string(field, op, value)
            "number" -> ReportValueConditions.number(op, value, options)
            "date" -> ReportValueConditions.date(op, value)
            else -> ReportValueConditions.boolean(field, value)
        }
    }

    /** [value]'s text with `like`'s own characters marked to stand for themselves. */
    private fun literal(value: JsonElement): JsonElement {
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return value
        return JsonPrimitive(literalText(text))
    }

    fun literalText(text: String): String = text.replace(LIKE_MARKS) { "\\" + it.value }

    /** Actual's `UNICODE_LIKE` on `getNormalisedString` text: `%` matches anything and `?` one character, anywhere in the value. */
    fun like(
        value: String?,
        search: String,
    ): Boolean {
        val pattern = normalisedText("%$search%")
        val regex = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val char = pattern[i]
            if (char == '\\' && i + 1 < pattern.length && pattern[i + 1] in "%?\\") {
                regex.append(Regex.escape(pattern[i + 1].toString()))
                i += 2
                continue
            }
            regex.append(
                when (char) {
                    '%' -> ".*"
                    '?' -> "."
                    else -> Regex.escape(char.toString())
                },
            )
            i++
        }
        return Regex(regex.toString(), RegexOption.IGNORE_CASE).containsMatchIn(normalisedText(value.orEmpty()))
    }

    /** Actual's `REGEXP`: an invalid pattern matches nothing. */
    fun regexp(
        pattern: String,
        value: String?,
    ): Boolean = runCatching { Regex(pattern) }.getOrNull()?.containsMatchIn(value.orEmpty()) == true

    fun isDate(text: String): Boolean = DAY.matches(text) && ActualDates.addDays(text, 0) == text
}
