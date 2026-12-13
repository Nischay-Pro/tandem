package app.tandemforactual.data.formula

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Report filter conditions on ids (account, payee, category, group) and on text (notes, imported payee). */
internal object ReportTextConditions {
    private val NEEDS_TEXT = setOf("contains", "matches", "doesNotContain", "hasTags", "hasAnyTag")

    fun id(
        field: String,
        op: String,
        value: JsonElement,
    ): ReportMatch? {
        val presence = if (field == "category" && value is JsonNull) categoryPresence(op) else null
        val key: (ReportTransaction) -> String? = { t -> idOf(t, field) }
        return presence ?: when (op) {
            "oneOf", "notOneOf" -> {
                (value as? JsonArray)?.let {
                    list(
                        op,
                        it.mapNotNull { item ->
                            (item as? JsonPrimitive)?.contentOrNull
                        },
                        key,
                    )
                }
            }

            else -> {
                idTest(field, op, (value as? JsonPrimitive)?.contentOrNull, key)
            }
        }
    }

    private fun categoryPresence(op: String): ReportMatch? =
        when (op) {
            "is" -> { t -> t.category == null && !t.transfer && !t.parent }
            "isNot" -> { t -> t.category != null && !t.parent }
            else -> null
        }

    private fun idTest(
        field: String,
        op: String,
        id: String?,
        key: (ReportTransaction) -> String?,
    ): ReportMatch {
        val name: (ReportTransaction) -> String? = { t -> t.names[field] }
        return when (op) {
            "is" -> { t -> key(t) == id }
            "isNot" -> { t -> key(t) != id }
            "contains" -> { t -> ReportConditions.like(name(t), id.orEmpty()) }
            "doesNotContain" -> { t -> name(t) == null || !ReportConditions.like(name(t), id.orEmpty()) }
            "matches" -> { t -> ReportConditions.regexp(id.orEmpty(), name(t)) }
            else -> { t -> t.accountOffBudget == (op == "offBudget") }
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

    fun string(
        field: String,
        op: String,
        value: JsonElement,
    ): ReportMatch? {
        val raw: (ReportTransaction) -> String? = { t -> if (field == "notes") t.notes else t.importedPayee }
        val lower: (ReportTransaction) -> String? = { t -> raw(t)?.lowercase() }
        if (op == "oneOf" || op == "notOneOf") {
            return (value as? JsonArray)?.let { values ->
                list(op, values.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)?.lowercase() }, lower)
            }
        }
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
        return if (text == null || (op in NEEDS_TEXT && text.isEmpty())) null else stringTest(op, text, raw, lower)
    }

    private fun stringTest(
        op: String,
        text: String,
        raw: (ReportTransaction) -> String?,
        lower: (ReportTransaction) -> String?,
    ): ReportMatch {
        val v = text.lowercase()
        return when (op) {
            "is" -> if (v.isEmpty()) { t -> lower(t).isNullOrEmpty() } else { t -> lower(t) == v }
            "isNot" -> { t -> lower(t) != v }
            "contains" -> { t -> ReportConditions.like(lower(t), v) }
            "doesNotContain" -> { t -> lower(t) == null || !ReportConditions.like(lower(t), v) }
            "matches" -> { t -> ReportConditions.regexp(v, lower(t)) }
            else -> tags(op, text, raw)
        }
    }

    private fun tags(
        op: String,
        text: String,
        raw: (ReportTransaction) -> String?,
    ): ReportMatch {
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
            op == "hasTags" -> { t -> patterns.all { ReportConditions.regexp(it, raw(t)) } }
            else -> { t -> patterns.any { ReportConditions.regexp(it, raw(t)) } }
        }
    }

    private fun list(
        op: String,
        values: List<String>,
        key: (ReportTransaction) -> String?,
    ): ReportMatch =
        when {
            values.isEmpty() -> { _ -> false }
            op == "oneOf" -> { t -> key(t) in values }
            else -> { t -> key(t).let { it == null || it !in values } }
        }
}
