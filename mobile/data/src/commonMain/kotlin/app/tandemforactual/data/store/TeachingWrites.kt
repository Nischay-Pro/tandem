package app.tandemforactual.data.store

import app.tandemforactual.data.actual.TEACHES_CATEGORIES
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** Marks a write as a save from the entry form, so Actual learns a payee's category from it once it is sent. */
fun LocalWriteRequest.teachingCategories(): LocalWriteRequest =
    copy(patchJson = JsonObject(Json.parseToJsonElement(patchJson).jsonObject + (TEACHES_CATEGORIES to JsonPrimitive(true))).toString())

/** This patch with the learning mark of [original], which the fields a create is sent with leave out. */
internal fun JsonObject.retainingTeachMarkOf(original: String): JsonObject =
    if (original.teachesCategories()) JsonObject(this + (TEACHES_CATEGORIES to JsonPrimitive(true))) else this

/** Whether a write's patch carries the mark that makes Actual learn from its save. */
fun String.teachesCategories(): Boolean =
    runCatching { Json.parseToJsonElement(this).jsonObject.containsKey(TEACHES_CATEGORIES) }.getOrDefault(false)

/** A write's fields without the mark that only tells Actual to learn from the save. */
fun JsonObject.withoutTeachMark(): JsonObject = JsonObject(this - TEACHES_CATEGORIES)
