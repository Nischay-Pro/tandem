package app.tandemforactual.data.store

import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.actual.isJsWhitespace
import app.tandemforactual.data.actual.removeTagFromNotes

/** Appends `#tag` to [notes] unless that exact tag is already there; tags match case by case, as in Actual. */
fun addNoteTag(
    notes: String?,
    tag: String,
): String? {
    val name = noteTagName(tag) ?: return notes
    if (name in extractTagsFromText(notes.orEmpty())) return notes
    return listOfNotNull(notes?.trimEnd(Char::isJsWhitespace)?.ifEmpty { null }, "#$name").joinToString(" ")
}

/** Removes every `#tag` from [notes], matched case by case, as [removeTagFromNotes] does; notes without it stay as they were. */
fun removeNoteTag(
    notes: String?,
    tag: String,
): String? {
    val name = noteTagName(tag)
    if (notes == null || name == null) return notes
    return removeTagFromNotes(notes, name).ifEmpty { null }
}

/** A tag as typed, without its `#`, or null when it is empty or has spaces or another `#` in it, as Actual checks names. */
fun noteTagName(tag: String): String? =
    tag
        .trim(Char::isJsWhitespace)
        .removePrefix("#")
        .takeIf { name -> name.isNotEmpty() && name.none { it == '#' || it.isJsWhitespace() } }
