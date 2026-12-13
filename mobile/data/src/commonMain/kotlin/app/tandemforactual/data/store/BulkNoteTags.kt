package app.tandemforactual.data.store

/** Appends `#tag` to [notes] unless it is already there. */
fun addNoteTag(
    notes: String?,
    tag: String,
): String? {
    val name = noteTagName(tag) ?: return notes
    if (noteTags(notes).any { it.equals(name, ignoreCase = true) }) return notes
    return listOfNotNull(notes?.trimEnd()?.ifEmpty { null }, "#$name").joinToString(" ")
}

/** Removes every `#tag` from [notes], leaving the rest of the text as it was. */
fun removeNoteTag(
    notes: String?,
    tag: String,
): String? {
    val name = noteTagName(tag)
    if (notes == null || name == null) return notes
    val pattern = Regex("(?<!#)#${Regex.escape(name)}(?=[\\s#]|$)", RegexOption.IGNORE_CASE)
    return notes
        .replace(pattern, "")
        .replace(Regex("[ \\t]{2,}"), " ")
        .trim()
        .ifEmpty { null }
}

/** A tag as typed, without its `#`, or null when it is empty or has spaces or another `#` in it. */
fun noteTagName(tag: String): String? =
    tag.trim().removePrefix("#").takeIf { name -> name.isNotEmpty() && name.none { it == '#' || it.isWhitespace() } }

/** The tags in [notes], as Actual reads them: `#` followed by anything but spaces and another `#`. */
fun noteTags(notes: String?): List<String> = Regex("(?<!#)#([^#\\s]+)").findAll(notes.orEmpty()).map { it.groupValues[1] }.toList()
