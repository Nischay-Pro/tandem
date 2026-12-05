package app.tandemforactual.data.actual

/** The swatches Actual's tag color picker offers first, stored in the tags table as written here. */
val ACTUAL_TAG_COLORS =
    listOf(
        "#690CB0",
        "#D32F2F",
        "#C2185B",
        "#7B1FA2",
        "#512DA8",
        "#303F9F",
        "#1976D2",
        "#0288D1",
        "#0097A7",
        "#00796B",
        "#388E3C",
        "#689F38",
        "#AFB42B",
        "#FBC02D",
        "#FFA000",
        "#F57C00",
        "#E64A19",
        "#5D4037",
        "#616161",
        "#455A64",
    )

private const val JS_SPACE = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
private val validTagName = Regex("^[^#$JS_SPACE]+$")
private val hexColor = Regex("^#[0-9A-Fa-f]{6}$")
private val noteTag = Regex("(?<!#)#([^#$JS_SPACE]+)")

internal fun hasTagsTable(db: ActualDatabase) = db.first("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'tags'") != null

/** Actual's `renameTagInNotes`: every `#old` not escaped by another `#` and ending at a space, `#` or the end. */
fun renameTagInNotes(
    notes: String,
    oldTag: String,
    newTag: String,
): String = Regex("(?<!#)#${Regex.escape(oldTag)}(?=[#$JS_SPACE]|$)").replace(notes) { "#$newTag" }

/** Actual's `extractTagsFromText`: each tag once, in the order the notes first use it. */
fun extractTagsFromText(notes: String): List<String> =
    noteTag
        .findAll(notes)
        .map { it.groupValues[1] }
        .distinct()
        .toList()

private fun ActualBudgetEdits.tagsTable() {
    if (!hasTagsTable(db)) fail("Open this budget in Actual once to start using tags")
}

private fun ActualBudgetEdits.tagName(name: String): String {
    val clean = name.trim()
    if (!validTagName.matches(clean)) fail("Tag names can't be empty or contain spaces or #")
    return clean
}

private fun ActualBudgetEdits.tagColor(color: String?): String? {
    if (color != null && !hexColor.matches(color)) fail("Choose a tag color")
    return color?.uppercase()
}

private fun ActualBudgetEdits.liveTag(id: String) =
    db.first("SELECT id, tag FROM tags WHERE id = ? AND tombstone = 0", id) ?: fail("Choose a tag in this budget")

/** `tags-create`: a deleted tag with the same name comes back with the new details instead of a second row. */
fun ActualBudgetEdits.createTag(
    tag: String,
    color: String? = null,
    description: String? = null,
): String =
    writer.batch {
        tagsTable()
        val name = tagName(tag)
        val details = linkedMapOf("tag" to name, "color" to tagColor(color), "description" to description?.trim()?.ifEmpty { null })
        val existing = db.first("SELECT id, tombstone FROM tags WHERE tag = ?", name)
        when {
            existing == null -> writer.insert("tags", details)
            truthy(existing["tombstone"]) -> (existing["id"] as String).also { writer.update("tags", it, details + ("tombstone" to 0L)) }
            else -> fail("A tag with that name already exists")
        }
    }

/** `tags-update` for a tag's color, description and whether it is hidden. */
fun ActualBudgetEdits.updateTag(
    id: String,
    color: String?,
    description: String?,
    hidden: Boolean,
) = writer.batch {
    tagsTable()
    liveTag(id)
    writer.update(
        "tags",
        id,
        linkedMapOf("color" to tagColor(color), "description" to description?.trim()?.ifEmpty { null }, "hidden" to if (hidden) 1L else 0L),
    )
}

/** `tags-rename`: renames the tag and rewrites it in every transaction's notes, as one change. */
fun ActualBudgetEdits.renameTag(
    id: String,
    tag: String,
) = writer.batch {
    tagsTable()
    val name = tagName(tag)
    val old = liveTag(id)["tag"] as String
    if (old == name) return@batch
    if (db.first("SELECT id FROM tags WHERE tag = ? AND id != ?", name, id) != null) fail("A tag with that name already exists")
    writer.update("tags", id, mapOf("tag" to name))
    db.query("SELECT id, notes FROM transactions WHERE tombstone = 0 AND notes LIKE ?", "%#%").forEach { row ->
        val notes = row["notes"] as String
        val renamed = renameTagInNotes(notes, old, name)
        if (renamed != notes) writer.update("transactions", row["id"] as String, mapOf("notes" to renamed))
    }
}

/** `tags-delete`: only the saved tag goes; transactions keep the `#tag` in their notes. */
fun ActualBudgetEdits.deleteTag(id: String) =
    writer.batch {
        tagsTable()
        liveTag(id)
        writer.delete("tags", id)
    }

/** `tags-discover`: saves every tag used in notes that isn't saved yet, and returns how many were added. */
fun ActualBudgetEdits.discoverTags(): Int =
    writer.batch {
        tagsTable()
        val saved = db.query("SELECT tag FROM tags WHERE tombstone = 0").mapTo(HashSet()) { it["tag"] as String }
        val found =
            db
                .query("SELECT notes FROM transactions WHERE tombstone = 0 AND notes LIKE ?", "%#%")
                .flatMap { extractTagsFromText(it["notes"] as String) }
                .distinct()
                .filter { it !in saved }
        found.forEach { createTag(it) }
        found.size
    }

/** Actual's tag page saving a tag: the rename, when the name changed, then its other details, as one change. */
fun ActualBudgetEdits.saveTag(
    id: String,
    tag: String,
    color: String?,
    description: String?,
    hidden: Boolean,
) = writer.batch {
    renameTag(id, tag)
    updateTag(id, color, description, hidden)
}
