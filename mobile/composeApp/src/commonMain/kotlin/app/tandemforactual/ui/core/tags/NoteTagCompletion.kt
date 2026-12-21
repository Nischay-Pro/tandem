package app.tandemforactual.ui.core.tags

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.tandemforactual.data.actual.isJsWhitespace

/** The tag being typed at the cursor, as Actual completes it: one `#`, since `##` writes a literal `#`. */
internal fun noteTagWordAt(value: TextFieldValue): NoteTagWord? {
    if (!value.selection.collapsed) return null
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    var start = cursor
    while (start > 0 && !text[start - 1].isJsWhitespace()) start--
    var end = cursor
    while (end < text.length && !text[end].isJsWhitespace()) end++
    val word = text.substring(start, end)
    val query = word.drop(1)
    return if (word.startsWith("#") && !word.startsWith("##") && !query.contains('#')) NoteTagWord(start, end, query) else null
}

/** [value] with [word] replaced by `#tag ` and the cursor after the space. */
internal fun completeNoteTag(
    value: TextFieldValue,
    word: NoteTagWord,
    tag: String,
): TextFieldValue {
    val text = value.text
    val inserted = "#$tag "
    val rest = text.substring(word.end).let { if (it.startsWith(" ")) it.drop(1) else it }
    val cursor = word.start + inserted.length
    return TextFieldValue(text.substring(0, word.start) + inserted + rest, TextRange(cursor))
}
