package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The one tag parser every surface uses, checked against Actual's `extractTagsFromText` and `parseNotes`. */
class ActualTagsTest {
    @Test
    fun tagsEndAtJavaScriptWhitespaceOrAnotherHash() {
        assertEquals(listOf("trip.day"), extractTagsFromText("#trip.day"))
        assertEquals(listOf("a", "b"), extractTagsFromText("#a#b"))
        assertEquals(listOf("trip"), extractTagsFromText("#trip\uFEFFlunch"))
        assertEquals(listOf("trip\u0085x"), extractTagsFromText("#trip\u0085x"))
        assertEquals(emptyList(), extractTagsFromText("##trip ### #"))
        assertEquals(listOf("b"), extractTagsFromText("##a#b"))
        assertEquals(listOf("Food", "food"), extractTagsFromText("#Food #food #Food"))
    }

    @Test
    fun matchesSayWhereEachTagSits() {
        val matches = noteTagMatches("x #a ##b #c").toList()
        assertEquals(listOf(2..3, 9..10), matches.map { it.range })
        assertEquals(listOf("a", "c"), matches.map { it.groupValues[1] })
    }

    @Test
    fun javaScriptWhitespaceIsTheSetActualSplitsOn() {
        listOf('\t', '\n', '\u000B', '\u000C', '\r', ' ', '\u00A0', '\u1680', '\u2000', '\u200A', '\u2028', '\u202F', '\u3000', '\uFEFF')
            .forEach { assertTrue(it.isJsWhitespace(), "U+${it.code.toString(16)}") }
        listOf('\u0085', '\u001C', '\u200B', 'a', '#').forEach { assertFalse(it.isJsWhitespace(), "U+${it.code.toString(16)}") }
    }

    @Test
    fun removingATagMatchesCaseByCaseAndKeepsLongerTags() {
        assertEquals("x #Food #food.day ##food", removeTagFromNotes("x #food #Food #food.day ##food", "food"))
        assertEquals("a\uFEFFb", removeTagFromNotes("a#food\uFEFFb", "food"))
        assertEquals("#food\u0085", removeTagFromNotes("#food\u0085", "food"))
    }

    @Test
    fun removingATagTidiesOnlyAroundItAsActualDoes() {
        assertEquals("  a  b\t ", removeTagFromNotes("  a  b\t ", "food"))
        assertEquals("a  b", removeTagFromNotes("a  b #food", "food"))
        assertEquals("a  b c", removeTagFromNotes("#food a  b #food\t c", "food"))
        assertEquals("line\nnext", removeTagFromNotes("line #food \nnext", "food"))
        assertEquals("line\r\nnext", removeTagFromNotes("line\t#food\r\nnext", "food"))
        assertEquals("a\n\nb", removeTagFromNotes("a\n#food #food\nb", "food"))
        assertEquals("a x", removeTagFromNotes("a#food x", "food"))
        assertEquals("", removeTagFromNotes("#food#food", "food"))
    }

    @Test
    fun anEscapedTagShowsOneHash() {
        assertEquals("Item #1 ## #", shownNoteText("Item ##1 ## #"))
        assertEquals("##1 a#b", shownNoteText("###1 a##b"))
    }

    @Test
    fun tagFiltersReadWordsAndMatchCaseByCaseAsActual() {
        assertEquals(listOf("#food", "#Food", "#trip.day"), extractTagsForFilter("food ##Food #trip.day #food"))
        assertEquals(listOf("#a", "#b"), extractTagsForFilter("a\uFEFFb"))
        assertEquals(tagFilterPattern("#food"), tagFilterPattern("food"))
        val pattern = Regex(tagFilterPattern("food"))
        assertTrue(pattern.containsMatchIn("lunch #food"))
        assertTrue(pattern.containsMatchIn("#food\uFEFFx"))
        assertFalse(pattern.containsMatchIn("#Food"))
        assertFalse(pattern.containsMatchIn("##food"))
        assertFalse(pattern.containsMatchIn("#food.day"))
        assertFalse(pattern.containsMatchIn("#food\u0085"))
    }

    @Test
    fun tagQueriesUseSmartCase() {
        assertTrue(tagQueryIgnoresCase("food"))
        assertTrue(tagQueryIgnoresCase("trip.2026"))
        assertFalse(tagQueryIgnoresCase("Food"))
    }
}
