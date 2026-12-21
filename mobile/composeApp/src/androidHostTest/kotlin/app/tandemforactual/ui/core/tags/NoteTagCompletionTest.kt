package app.tandemforactual.ui.core.tags

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteTagCompletionTest {
    private fun at(
        text: String,
        cursor: Int = text.length,
    ) = TextFieldValue(text, TextRange(cursor))

    @Test
    fun findsTheTagBeingTypedLikeActual() {
        assertEquals(NoteTagWord(6, 9, "fo"), noteTagWordAt(at("Lunch #fo")))
        assertEquals(NoteTagWord(0, 1, ""), noteTagWordAt(at("#")))
        assertEquals(NoteTagWord(0, 5, "food"), noteTagWordAt(at("#food rest", 2)))
        assertNull(noteTagWordAt(at("Lunch ##fo")))
        assertNull(noteTagWordAt(at("Lunch fo")))
        assertNull(noteTagWordAt(at("#a#b")))
        assertNull(noteTagWordAt(at("Lunch ")))
        assertEquals(NoteTagWord(6, 9, "fo"), noteTagWordAt(at("Lunch\uFEFF#fo")))
        assertEquals(NoteTagWord(0, 3, "fo"), noteTagWordAt(at("#fo\uFEFFrest", 2)))
        assertNull(noteTagWordAt(at("Lunch\u0085#fo")))
        assertNull(noteTagWordAt(TextFieldValue("#food", TextRange(0, 3))))
    }

    @Test
    fun completesTheWordAndMovesTheCursorPastIt() {
        val value = at("Lunch #fo with team", 9)
        val done = completeNoteTag(value, noteTagWordAt(value)!!, "food")
        assertEquals("Lunch #food with team", done.text)
        assertEquals(TextRange(12), done.selection)
        val end = at("Lunch #fo")
        assertEquals("Lunch #food ", completeNoteTag(end, noteTagWordAt(end)!!, "food").text)
    }

    @Test
    fun readsStoredTagColors() {
        assertEquals(Color(0x69, 0x0C, 0xB0), tagColor("#690CB0"))
        assertEquals(Color(0xFF, 0xAA, 0x00), tagColor(" #fa0 "))
        assertNull(tagColor(null))
        assertNull(tagColor("red"))
        assertNull(tagColor("#12345"))
    }
}
