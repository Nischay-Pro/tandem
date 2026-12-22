package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Actual's `getNormalisedString` and fzf's accent table, checked against what Actual returns. */
class ActualTextFoldingTest {
    @Test
    fun normalisingLowersCaseAndTakesOffAccents() {
        assertEquals("cafe nero", normalisedText("Café Nero"))
        assertEquals("lodz orsted", normalisedText("ŁÓDŹ Ørsted"))
        assertEquals("strasse oeuvre", normalisedText("Straße Œuvre"))
        assertEquals("istanbul", normalisedText("İstanbul"))
        assertEquals("ελληνικα", normalisedText("Ελληνικά"))
        assertEquals("иогурт", normalisedText("Йогурт"))
        assertEquals("かっこう", normalisedText("がっこう"))
        assertEquals("abc", normalisedText("a^b`c"))
    }

    @Test
    fun textHoldsASearchWhateverItsAccents() {
        assertTrue("Café Ñandú".containsText(normalisedText("NANDU")))
        assertFalse("Café".containsText(normalisedText("tea")))
    }

    @Test
    fun normalisingDecomposesLikeActual() {
        assertEquals("\u1112\u1161\u11AB\u1100\u1161", normalisedText("한가"))
        assertEquals("\u0627\u0653\u0628", normalisedText("آب"))
        assertEquals("\uD83D\uDE00 \uFB01", normalisedText("\uD83D\uDE00 \uFB01"))
    }

    @Test
    fun fzfReadsAccentedLettersAsPlainOnes() {
        assertEquals('e', fzfPlainLetter('é'))
        assertEquals('O', fzfPlainLetter('Ø'))
        assertEquals('d', fzfPlainLetter('đ'))
        assertEquals('a', fzfPlainLetter('ấ'))
        assertEquals('€', fzfPlainLetter('€'))
    }
}
