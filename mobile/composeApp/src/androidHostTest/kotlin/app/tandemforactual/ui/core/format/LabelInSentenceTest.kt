package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals

class LabelInSentenceTest {
    @Test
    fun onlyAPlainFirstWordLosesItsCapital() {
        assertEquals("other password", labelInSentence("Other password", "en"))
        assertEquals("SimpleFIN token", labelInSentence("SimpleFIN token", "en"))
        assertEquals("API key", labelInSentence("API key", "en"))
        assertEquals("Passwort", labelInSentence("Passwort", "de"))
        assertEquals("", labelInSentence("", "en"))
    }
}
