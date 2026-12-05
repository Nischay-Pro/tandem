package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** A tag saved on Actual's Tags page; [color] is the stored `#RRGGBB`, or null for the theme's color. */
data class BudgetTag(
    val id: String,
    val name: String,
    val color: String?,
    val description: String?,
    val hidden: Boolean,
)

/** The saved tags in [records], sorted by name the way Actual lists them. */
fun budgetTags(records: List<BudgetRecordEntity>): List<BudgetTag> =
    records
        .filter { it.recordType == "tag" && !it.localDeleted && !it.remoteDeleted }
        .mapNotNull { record -> record.body()?.let(::budgetTag) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, BudgetTag::name).thenBy(BudgetTag::id))

private fun budgetTag(body: JsonObject): BudgetTag? {
    val id = body.text("id") ?: return null
    val name = body.text("tag") ?: return null
    return BudgetTag(id, name, body.text("color"), body.text("description"), (body["hidden"] as? JsonPrimitive)?.booleanOrNull == true)
}

/** The saved tag named [name], matched exactly as Actual matches tag colors. */
fun List<BudgetTag>.tagNamed(name: String): BudgetTag? = firstOrNull { it.name == name }

/** Saved tags matching [query] without its `#`, best first: names starting with it, then names containing it. */
fun List<BudgetTag>.tagsMatching(query: String): List<BudgetTag> {
    val text = query.removePrefix("#")
    if (text.isEmpty()) return this
    val starts = filter { it.name.startsWith(text, ignoreCase = true) }
    val contains = filter { it !in starts && it.name.contains(text, ignoreCase = true) }
    return starts.sortedBy { it.name.length } + contains
}

/** How many transactions in [notes] use each tag, as Actual reads tags. */
fun tagUsage(notes: List<String?>): Map<String, Int> =
    notes
        .flatMap { noteTags(it).distinct() }
        .groupingBy { it }
        .eachCount()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
