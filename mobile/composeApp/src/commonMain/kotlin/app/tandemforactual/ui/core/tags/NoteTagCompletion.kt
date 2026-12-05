package app.tandemforactual.ui.core.tags

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** The `#word` the cursor is in, from its `#` to the end of the word. */
internal data class NoteTagWord(
    val start: Int,
    val end: Int,
    val query: String,
)

/** The tag being typed at the cursor, as Actual completes it: one `#`, since `##` writes a literal `#`. */
internal fun noteTagWordAt(value: TextFieldValue): NoteTagWord? {
    if (!value.selection.collapsed) return null
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    var start = cursor
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    var end = cursor
    while (end < text.length && !text[end].isWhitespace()) end++
    val word = text.substring(start, end)
    if (!word.startsWith("#") || word.startsWith("##")) return null
    val query = word.drop(1)
    if (query.contains('#')) return null
    return NoteTagWord(start, end, query)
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
