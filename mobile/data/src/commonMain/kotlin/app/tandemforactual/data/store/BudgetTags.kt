package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.actual.matches
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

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

/** Saved tags matching [query], best first, as Actual's notes field suggests them. */
fun List<BudgetTag>.tagsMatching(query: String): List<BudgetTag> = ActualPickerSearch.NOTE_TAGS.matches(this, query, BudgetTag::name)

/** How many transactions in [notes] use each tag, as Actual reads tags. */
fun tagUsage(notes: List<String?>): Map<String, Int> =
    notes
        .flatMap { extractTagsFromText(it.orEmpty()) }
        .groupingBy { it }
        .eachCount()

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
