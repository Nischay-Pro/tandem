package app.tandemforactual.ui.design.rows

import androidx.compose.ui.graphics.Color

/** How a saved tag looks inside a note: its own [color], or null for the theme's, and faded when [hidden]. */
internal data class NoteTagLook(
    val color: Color?,
    val hidden: Boolean,
)

/** A stretch of a note: plain text, or a `#tag` drawn as a chip. */
internal sealed interface NotePiece {
    data class Plain(
        val text: String,
    ) : NotePiece

    data class Tag(
        val name: String,
    ) : NotePiece
}

private val wordOrSpace = Regex("""\s+|\S+""")

/**
 * [text] split the way Actual reads tags in notes: a tag starts at `#` and ends at a space or the next `#`, and a
 * doubled `##` shows one `#` with no tag after it. A tag that touches other text gets a space beside it.
 */
internal fun notePieces(text: String): List<NotePiece> {
    val pieces =
        wordOrSpace
            .findAll(text)
            .flatMap { match ->
                val word = match.value
                if (word.length > 1 && '#' in word && !word[0].isWhitespace()) tagsInWord(word) else listOf(NotePiece.Plain(word))
            }.toList()
    val merged = mutableListOf<NotePiece>()
    pieces.forEachIndexed { index, piece ->
        val previous = pieces.getOrNull(index - 1)
        val touching = previous != null && !startsWithSpace(piece) && !endsWithSpace(previous)
        if (touching && (piece is NotePiece.Tag || previous is NotePiece.Tag)) merged.appendPiece(NotePiece.Plain(" "))
        merged.appendPiece(piece)
    }
    return merged
}

private fun MutableList<NotePiece>.appendPiece(piece: NotePiece) {
    val last = lastOrNull()
    if (piece is NotePiece.Plain && last is NotePiece.Plain) {
        this[lastIndex] = NotePiece.Plain(last.text + piece.text)
    } else {
        add(piece)
    }
}

private fun startsWithSpace(piece: NotePiece): Boolean = piece is NotePiece.Plain && piece.text.first().isWhitespace()

private fun endsWithSpace(piece: NotePiece?): Boolean = piece is NotePiece.Plain && piece.text.last().isWhitespace()

private fun tagsInWord(word: String): List<NotePiece> {
    val pieces = mutableListOf<NotePiece>()
    var lastEmpty = -1
    word.split('#').forEachIndexed { index, part ->
        when {
            index == 0 -> {
                if (part.isNotEmpty()) pieces += NotePiece.Plain(part)
            }

            part.isEmpty() -> {
                lastEmpty = index
                pieces += NotePiece.Plain("#")
            }

            lastEmpty == index - 1 -> {
                pieces += NotePiece.Plain(part)
            }

            else -> {
                pieces += NotePiece.Tag(part)
            }
        }
    }
    return pieces
}

/** The inline content id a note uses for the chip of tag [name]. */
internal fun noteTagContentId(name: String): String = "note-tag:$name"
