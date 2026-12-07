package app.tandemforactual.ui.core.platform

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class StringTablesTest {
    @Test
    fun aRegionalLanguageFallsBackToItsLanguageThenTheDefaultTable() {
        assertEquals(listOf("values-pt-rBR", "values-pt", "values"), tableFolders(Locale.forLanguageTag("pt-BR")))
        assertEquals(listOf("values-te", "values"), tableFolders(Locale.forLanguageTag("te")))
    }
}
