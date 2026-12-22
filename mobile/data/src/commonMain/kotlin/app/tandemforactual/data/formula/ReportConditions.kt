package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.normalisedText
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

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
)

internal typealias ReportMatch = (ReportTransaction) -> Boolean

/** Actual's report filters (`conditionsToAQL`): a saved filter's conditions as a test on each transaction. */
internal object ReportConditions {
    private val FIELD_TYPES =
        mapOf(
            "imported_payee" to "string",
            "payee" to "id",
            "payee_name" to "string",
            "date" to "date",
            "notes" to "string",
            "amount" to "number",
            "category" to "id",
            "category_group" to "id",
            "account" to "id",
            "cleared" to "boolean",
            "reconciled" to "boolean",
            "saved" to "saved",
            "transfer" to "boolean",
            "parent" to "boolean",
        )
    private val TYPE_OPS =
        mapOf(
            "date" to setOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte"),
            "number" to setOf("is", "isapprox", "isbetween", "gt", "gte", "lt", "lte"),
            "id" to setOf("is", "contains", "matches", "oneOf", "isNot", "doesNotContain", "notOneOf", "onBudget", "offBudget"),
            "string" to setOf("is", "contains", "matches", "oneOf", "isNot", "doesNotContain", "notOneOf", "hasTags", "hasAnyTag"),
            "boolean" to setOf("is"),
        )
    private val DISALLOWED =
        mapOf(
            "imported_payee" to setOf("hasTags", "hasAnyTag"),
            "payee" to setOf("onBudget", "offBudget"),
            "notes" to setOf("oneOf", "notOneOf"),
            "category" to setOf("onBudget", "offBudget"),
            "category_group" to setOf("onBudget", "offBudget"),
        )
    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    /** Every condition joined by [op]; conditions Actual would reject are left out, as it leaves them out. */
    fun matcher(
        conditions: JsonArray?,
        op: String?,
    ): ReportMatch {
        val tests = conditions.orEmpty().mapNotNull { (it as? JsonObject)?.let(::condition) }
        return when {
            tests.isEmpty() -> { _ -> true }
            op == "or" -> { t -> tests.any { it(t) } }
            else -> { t -> tests.all { it(t) } }
        }
    }

    private fun condition(json: JsonObject): ReportMatch? {
        val field = json.field("field") ?: return null
        val op = json.field("op") ?: return null
        val type = FIELD_TYPES[field] ?: return null
        if (field == "payee_name") throw UnsupportedFormulaException("payee_name")
        if (op !in TYPE_OPS[type].orEmpty() || op in DISALLOWED[field].orEmpty()) return null
        val value = json["value"] ?: JsonNull
        val options = json["options"] as? JsonObject
        return when (type) {
            "id" -> ReportTextConditions.id(field, op, value)
            "string" -> ReportTextConditions.string(field, op, value)
            "number" -> ReportValueConditions.number(op, value, options)
            "date" -> ReportValueConditions.date(op, value)
            else -> ReportValueConditions.boolean(field, value)
        }
    }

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
