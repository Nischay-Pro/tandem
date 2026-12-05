package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.actual.jsMathRound
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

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
)

private typealias Match = (ReportTransaction) -> Boolean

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
    private val COMPARE: Map<String, (Int) -> Boolean> =
        mapOf("is" to { it == 0 }, "gt" to { it > 0 }, "gte" to { it >= 0 }, "lt" to { it < 0 }, "lte" to { it <= 0 })

    /** Every condition joined by [op]; conditions Actual would reject are left out, as it leaves them out. */
    fun matcher(
        conditions: JsonArray?,
        op: String?,
    ): Match {
        val tests = conditions.orEmpty().mapNotNull { (it as? JsonObject)?.let(::condition) }
        return when {
            tests.isEmpty() -> { _ -> true }
            op == "or" -> { t -> tests.any { it(t) } }
            else -> { t -> tests.all { it(t) } }
        }
    }

    private fun condition(json: JsonObject): Match? {
        val field = json.text("field") ?: return null
        val op = json.text("op") ?: return null
        val type = FIELD_TYPES[field] ?: return null
        if (field == "payee_name") throw UnsupportedFormulaException("payee_name")
        if (op !in TYPE_OPS[type].orEmpty() || op in DISALLOWED[field].orEmpty()) return null
        val value = json["value"] ?: JsonNull
        val options = json["options"] as? JsonObject
        return when (type) {
            "id" -> idCondition(field, op, value)
            "string" -> stringCondition(field, op, value)
            "number" -> numberCondition(op, value, options)
            "date" -> dateCondition(op, value)
            else -> booleanCondition(field, value)
        }
    }

    private fun idCondition(
        field: String,
        op: String,
        value: JsonElement,
    ): Match? {
        val id = (value as? JsonPrimitive)?.contentOrNull
        val key: (ReportTransaction) -> String? = { t -> idOf(t, field) }
        val name: (ReportTransaction) -> String? = { t -> t.names[field] }
        if (field == "category" && value is JsonNull && op == "is") return { t -> t.category == null && !t.transfer && !t.parent }
        if (field == "category" && value is JsonNull && op == "isNot") return { t -> t.category != null && !t.parent }
        return when (op) {
            "is" -> {
                { t -> key(t) == id }
            }

            "isNot" -> {
                { t -> key(t) != id }
            }

            "oneOf", "notOneOf" -> {
                listCondition(
                    op,
                    (value as? JsonArray ?: return null).mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                    key,
                )
            }

            "contains" -> {
                { t -> like(name(t), id.orEmpty()) }
            }

            "doesNotContain" -> {
                { t -> name(t) == null || !like(name(t), id.orEmpty()) }
            }

            "matches" -> {
                { t -> regexp(id.orEmpty(), name(t)) }
            }

            else -> {
                { t -> t.accountOffBudget == (op == "offBudget") }
            }
        }
    }

    private fun stringCondition(
        field: String,
        op: String,
        value: JsonElement,
    ): Match? {
        val raw: (ReportTransaction) -> String? = { t -> if (field == "notes") t.notes else t.importedPayee }
        val lower: (ReportTransaction) -> String? = { t -> raw(t)?.lowercase() }
        if (op == "oneOf" || op == "notOneOf") {
            val values =
                (value as? JsonArray ?: return null).mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)?.lowercase()
                }
            return listCondition(op, values, lower)
        }
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        if (op in setOf("contains", "matches", "doesNotContain", "hasTags", "hasAnyTag") && text.isEmpty()) return null
        val v = text.lowercase()
        return when (op) {
            "is" -> if (v.isEmpty()) { t -> lower(t).isNullOrEmpty() } else { t -> lower(t) == v }
            "isNot" -> { t -> lower(t) != v }
            "contains" -> { t -> like(lower(t), v) }
            "doesNotContain" -> { t -> lower(t) == null || !like(lower(t), v) }
            "matches" -> { t -> regexp(v, lower(t)) }
            else -> tagCondition(op, text, raw)
        }
    }

    private fun tagCondition(
        op: String,
        text: String,
        raw: (ReportTransaction) -> String?,
    ): Match {
        val patterns =
            Regex("#*([^#\\s]+)")
                .findAll(text)
                .map { "#" + it.groupValues[1] }
                .distinct()
                .map { tag ->
                    "(^|[^#])" + Regex.escape(tag) + "([\\s#]|$)"
                }.toList()
        return when {
            patterns.isEmpty() -> { _ -> false }
            op == "hasTags" -> { t -> patterns.all { regexp(it, raw(t)) } }
            else -> { t -> patterns.any { regexp(it, raw(t)) } }
        }
    }

    private fun listCondition(
        op: String,
        values: List<String>,
        key: (ReportTransaction) -> String?,
    ): Match =
        when {
            values.isEmpty() -> { _ -> false }
            op == "oneOf" -> { t -> key(t) in values }
            else -> { t -> key(t).let { it == null || it !in values } }
        }

    private fun numberCondition(
        op: String,
        value: JsonElement,
        options: JsonObject?,
    ): Match? {
        val outflow = (options?.get("outflow") as? JsonPrimitive)?.booleanOrNull == true
        val inflow = !outflow && (options?.get("inflow") as? JsonPrimitive)?.booleanOrNull == true
        if (op == "isbetween") {
            val range = value as? JsonObject ?: return null
            val (low, high) = listOf(range.number("num1") ?: return null, range.number("num2") ?: return null).sorted()
            return when {
                outflow -> { t -> t.amount <= 0 && -t.amount >= low && -t.amount <= high }
                inflow -> { t -> t.amount >= 0 && t.amount >= low && t.amount <= high }
                else -> { t -> t.amount >= low && t.amount <= high }
            }
        }
        val number = (value as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: return null
        val amountTest: ((Double) -> Boolean) -> Match =
            { test ->
                when {
                    outflow -> { t -> t.amount < 0 && test(-t.amount.toDouble()) }
                    inflow -> { t -> t.amount > 0 && test(t.amount.toDouble()) }
                    else -> { t -> test(t.amount.toDouble()) }
                }
            }
        if (op == "isapprox") {
            val threshold = jsMathRound(abs(number) * 0.075)
            return amountTest { it >= number - threshold && it <= number + threshold }
        }
        val compare = COMPARE.getValue(op)
        return amountTest { compare(it.compareTo(number)) }
    }

    private fun dateCondition(
        op: String,
        value: JsonElement,
    ): Match? {
        if (op == "isbetween") {
            val range = value as? JsonObject ?: return null
            val (low, high) = listOf(range.text("num1"), range.text("num2")).map { it?.takeIf(::isDate) ?: return null }.sorted()
            return { t -> t.date >= low && t.date <= high }
        }
        if (value is JsonObject && (op == "is" || op == "isapprox") &&
            value["frequency"] != null
        ) {
            throw UnsupportedFormulaException("recurring dates")
        }
        val text = (value as? JsonPrimitive)?.contentOrNull ?: return null
        val kind =
            when {
                text.length == 10 && isDate(text) -> "date"
                text.length == 7 && isDate("$text-01") -> "month"
                text.length == 4 && isDate("$text-01-01") -> "year"
                else -> return null
            }
        if (op != "is" && kind != "date") return null
        return when (op) {
            "is" -> if (kind == "date") ({ t -> t.date == text }) else ({ t -> t.date.startsWith("$text-") })
            "isapprox" -> { t -> t.date >= ActualDates.addDays(text, -2) && t.date <= ActualDates.addDays(text, 2) }
            else -> { t -> COMPARE.getValue(op)(t.date.compareTo(text)) }
        }
    }

    private fun booleanCondition(
        field: String,
        value: JsonElement,
    ): Match? {
        val wanted = (value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null
        return { t ->
            wanted ==
                when (field) {
                    "cleared" -> t.cleared
                    "reconciled" -> t.reconciled
                    "transfer" -> t.transfer
                    else -> t.parent
                }
        }
    }

    private fun idOf(
        t: ReportTransaction,
        field: String,
    ): String? =
        when (field) {
            "account" -> t.account
            "payee" -> t.payee
            "category" -> t.category
            else -> t.categoryGroup
        }

    /** Actual's `UNICODE_LIKE` on normalised text: `%` matches anything and `?` one character, anywhere in the value. */
    fun like(
        value: String?,
        search: String,
    ): Boolean {
        val pattern = FormulaCoercion.collationKey("%$search%")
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
        return Regex(regex.toString(), RegexOption.IGNORE_CASE).containsMatchIn(FormulaCoercion.collationKey(value.orEmpty()))
    }

    /** Actual's `REGEXP`: an invalid pattern matches nothing. */
    fun regexp(
        pattern: String,
        value: String?,
    ): Boolean = runCatching { Regex(pattern) }.getOrNull()?.containsMatchIn(value.orEmpty()) == true

    private fun isDate(text: String): Boolean = DAY.matches(text) && ActualDates.addDays(text, 0) == text

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.number(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}
