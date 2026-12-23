package app.tandemforactual.data.actual

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Resolves a deleted category to the one it was deleted into, as Actual's category mapping does on every read. */
internal class MovedCategories(
    private val db: ActualDatabase,
) {
    /**
     * [patch] with each category, on the transaction and on its split lines, that was deleted into another one named by
     * the one it went to, along any chain of deletes. A category deleted without one stays as it is.
     */
    fun resolve(patch: JsonObject): JsonObject {
        val lines = patch["subtransactions"] as? JsonArray
        val moved = if (lines == null) patch else JsonObject(patch + ("subtransactions" to JsonArray(lines.map(::line))))
        return line(moved) as JsonObject
    }

    private fun line(element: JsonElement): JsonElement {
        val fields = element as? JsonObject ?: return element
        val id = (fields["category"] as? JsonPrimitive)?.contentOrNull ?: return element
        return JsonObject(fields + ("category" to JsonPrimitive(moved(id))))
    }

    private fun moved(id: String): String {
        val seen = mutableSetOf<String>()
        var current: String? = id
        while (current != null && seen.add(current) && !live(current)) {
            current = db.first("SELECT transferId FROM category_mapping WHERE id = ?", current)?.get("transferId") as String?
        }
        return if (current != null && live(current)) current else id
    }

    private fun live(id: String) = db.first("SELECT id FROM categories WHERE id = ? AND tombstone = 0", id) != null
}
