package app.tandemforactual.ui.core.tags

/** The `#word` the cursor is in, from its `#` to the end of the word. */
internal data class NoteTagWord(
    val start: Int,
    val end: Int,
    val query: String,
)
