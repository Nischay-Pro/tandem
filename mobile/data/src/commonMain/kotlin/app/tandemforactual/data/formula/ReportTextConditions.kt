package app.tandemforactual.data.formula

import app.tandemforactual.data.actual.ACCOUNT_GROUP_FIELD
import app.tandemforactual.data.actual.HAS_NONE_OF_TAGS
import app.tandemforactual.data.actual.extractTagsForFilter
import app.tandemforactual.data.actual.tagFilterPattern
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object ReportTextConditions {
    private val NEEDS_TEXT = setOf("contains", "matches", "doesNotContain", "hasTags", "hasAnyTag", HAS_NONE_OF_TAGS)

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
            ACCOUNT_GROUP_FIELD -> t.accountGroup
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
        val inherited: (ReportTransaction) -> String? = { t -> t.parentNotes.takeIf { field == "notes" } }
        return if (text == null || (op in NEEDS_TEXT && text.isEmpty())) null else stringTest(op, text, raw, inherited)
    }

    /** [inherited] is the split's note: a part matches when it or its split does, and lacks only what neither has. */
    private fun stringTest(
        op: String,
        text: String,
        raw: (ReportTransaction) -> String?,
        inherited: (ReportTransaction) -> String?,
    ): ReportMatch {
        if (op.startsWith("has")) return tags(op, text, raw, inherited)
        val test = valueTest(op, text.lowercase())
        val own: ReportMatch = { t -> test(raw(t)?.lowercase()) }
        val split: (ReportTransaction) -> Boolean? = { t -> inherited(t)?.let { test(it.lowercase()) } }
        return when {
            op == "doesNotContain" -> { t -> own(t) && split(t) != false }
            op == "isNot" || text.isEmpty() -> own
            else -> { t -> own(t) || split(t) == true }
        }
    }

    private fun valueTest(
        op: String,
        v: String,
    ): (String?) -> Boolean =
        when (op) {
            "is" -> if (v.isEmpty()) { note -> note.isNullOrEmpty() } else { note -> note == v }
            "isNot" -> { note -> note != v }
            "contains" -> { note -> ReportConditions.like(note, v) }
            "doesNotContain" -> { note -> note == null || !ReportConditions.like(note, v) }
            else -> { note -> ReportConditions.regexp(v, note) }
        }

    private fun tags(
        op: String,
        text: String,
        raw: (ReportTransaction) -> String?,
        inherited: (ReportTransaction) -> String?,
    ): ReportMatch {
        val patterns = extractTagsForFilter(text).map(::tagFilterPattern)

        fun found(
            pattern: String,
            t: ReportTransaction,
        ) = ReportConditions.regexp(pattern, raw(t)) || ReportConditions.regexp(pattern, inherited(t))
        // As Actual, "has none of tags" never takes a split itself, whose own note can lack what every part has.
        return when {
            patterns.isEmpty() -> { _ -> false }
            op == "hasTags" -> { t -> patterns.all { found(it, t) } }
            op == HAS_NONE_OF_TAGS -> { t -> !t.parent && patterns.none { found(it, t) } }
            else -> { t -> patterns.any { found(it, t) } }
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
