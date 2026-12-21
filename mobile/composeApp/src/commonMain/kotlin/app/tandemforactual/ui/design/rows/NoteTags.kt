package app.tandemforactual.ui.design.rows

import androidx.compose.ui.graphics.Color
import app.tandemforactual.data.actual.isJsWhitespace
import app.tandemforactual.data.actual.noteTagMatches
import app.tandemforactual.data.actual.shownNoteText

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

/**
 * [text] split the way Actual reads tags in notes: a tag starts at `#` and ends at a space or the next `#`, and a
 * doubled `##` shows one `#` with no tag after it. A tag that touches other text gets a space beside it.
 */
internal fun notePieces(text: String): List<NotePiece> {
    val pieces = mutableListOf<NotePiece>()
    var next = 0
    noteTagMatches(text).forEach { match ->
        pieces.addPlain(text.substring(next, match.range.first))
        pieces += NotePiece.Tag(match.groupValues[1])
        next = match.range.last + 1
    }
    pieces.addPlain(text.substring(next))
    val merged = mutableListOf<NotePiece>()
    pieces.forEachIndexed { index, piece ->
        val previous = pieces.getOrNull(index - 1)
        val touching = previous != null && !startsWithSpace(piece) && !endsWithSpace(previous)
        if (touching) merged.appendPiece(NotePiece.Plain(" "))
        merged.appendPiece(piece)
    }
    return merged
}

private fun MutableList<NotePiece>.addPlain(text: String) {
    if (text.isNotEmpty()) add(NotePiece.Plain(shownNoteText(text)))
}

private fun MutableList<NotePiece>.appendPiece(piece: NotePiece) {
    val last = lastOrNull()
    if (piece is NotePiece.Plain && last is NotePiece.Plain) {
        this[lastIndex] = NotePiece.Plain(last.text + piece.text)
    } else {
        add(piece)
    }
}

private fun startsWithSpace(piece: NotePiece): Boolean = piece is NotePiece.Plain && piece.text.first().isJsWhitespace()

private fun endsWithSpace(piece: NotePiece): Boolean = piece is NotePiece.Plain && piece.text.last().isJsWhitespace()

/** The inline content id a note uses for the chip of tag [name]. */
internal fun noteTagContentId(name: String): String = "note-tag:$name"
