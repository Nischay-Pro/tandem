package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnreviewedTagTest {
    @Test
    fun matchesOnlyTheWholeUnescapedTag() {
        assertTrue(isUnreviewed("#unreviewed"))
        assertTrue(isUnreviewed("lunch #unreviewed#food"))
        assertTrue(isUnreviewed("Coffee #unreviewed"))
        assertFalse(isUnreviewed("##unreviewed"))
        assertFalse(isUnreviewed("#unreviewedx"))
        assertTrue(isUnreviewed("#unreviewed\uFEFFlunch"))
        assertFalse(isUnreviewed("#unreviewed\u0085"))
        assertFalse(isUnreviewed("#Unreviewed"))
        assertFalse(isUnreviewed("#Unreviewed"))
        assertFalse(isUnreviewed("Coffee"))
        assertFalse(isUnreviewed(null))
    }

    @Test
    fun markingUnreviewedAppendsTheTagOnce() {
        assertEquals("lunch #unreviewed", markUnreviewed("lunch "))
        assertEquals("#unreviewed", markUnreviewed(null))
        assertEquals("#unreviewed", markUnreviewed(""))
        assertEquals("a #unreviewed b", markUnreviewed("a #unreviewed b"))
        assertEquals("Coffee #unreviewed", markUnreviewed("Coffee"))
    }

    @Test
    fun markingReviewedRemovesTheTagAndTidiesTheSpacing() {
        assertEquals("lunch with Sam", markReviewed("lunch #unreviewed with Sam"))
        assertEquals("#food", markReviewed("#unreviewed #food"))
        assertEquals("", markReviewed("#unreviewed"))
        assertEquals("", markReviewed(null))
        assertEquals("", markReviewed(""))
        assertEquals("##unreviewed #unreviewedx", markReviewed("##unreviewed #unreviewedx"))
        assertEquals("Coffee", markReviewed("Coffee"))
    }

    @Test
    fun markingReviewedLeavesTheRestOfTheNotesUntouched() {
        assertEquals("a  b", markReviewed("a  b #unreviewed"))
        assertEquals("  indented", markReviewed("  indented #unreviewed"))
        assertEquals("a\nb", markReviewed("a #unreviewed\nb"))
        assertEquals("lunch #food", markReviewed("lunch #unreviewed#food"))
        assertEquals("receipt with Sam", markReviewed("receipt#unreviewed with Sam"))
        assertEquals("receipt#food", markReviewed("receipt#unreviewed#food"))
        assertEquals("a\nb", markReviewed("a\n#unreviewed b"))
        assertEquals("b", markReviewed("#unreviewed b"))
        assertEquals("", markReviewed("  #unreviewed  "))
        assertEquals("a b", markReviewed("a #unreviewed #unreviewed b"))
        assertEquals("", markReviewed("#unreviewed\t#unreviewed"))
        val notes = "a  b\tc"
        assertEquals(notes, markReviewed(markUnreviewed(notes)))
    }
}
