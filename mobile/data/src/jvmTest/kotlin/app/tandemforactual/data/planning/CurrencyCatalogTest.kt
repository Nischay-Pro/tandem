package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CurrencyCatalogTest {
    private val countries = mapOf("DE" to "Germany", "JP" to "Japan", "CH" to "Switzerland")
    private val names: (CurrencyInfo) -> List<String> = { info -> info.countryCodes.mapNotNull(countries::get) }

    @Test
    fun knowsCurrenciesByCodeAndKeepsUnknownOnes() {
        assertEquals(CurrencyInfo("JPY", "¥", "Japanese Yen", "JP"), currencyInfo("JPY"))
        assertEquals(listOf("JP"), currencyInfo("JPY").countryCodes)
        assertTrue("DE" in currencyInfo("EUR").countryCodes)
        assertEquals(CurrencyInfo("XYZ", "", "XYZ", ""), currencyInfo("XYZ"))
        assertEquals(emptyList(), currencyInfo("XYZ").countryCodes)
        assertEquals(CURRENCY_CATALOG.sortedBy { it.code }, CURRENCY_CATALOG)
        assertEquals(CURRENCY_CATALOG.size, CURRENCY_CATALOG.distinctBy { it.code }.size)
    }

    @Test
    fun putsTheAccountCurrencyFirstThenRecentOnesThenTheRest() {
        val choices = currencyChoices("USD", listOf("JPY", "USD", "", "EUR", "JPY"), "", names)

        assertEquals("USD", choices.account?.code)
        assertEquals(listOf("JPY", "EUR"), choices.recent.map { it.code })
        val others = choices.others.map { it.code }
        assertEquals(CURRENCY_CATALOG.size - 3, others.size)
        assertEquals(others.sorted(), others)
        assertTrue("GBP" in others)
    }

    @Test
    fun searchesByCodeNameSymbolAndCountry() {
        assertEquals(listOf("EUR"), currencyChoices("USD", emptyList(), " eur ", names).others.map { it.code }.filter { it == "EUR" })
        assertEquals("EUR", currencyChoices("USD", emptyList(), "euro", names).others.first().code)
        assertEquals(listOf("EUR"), currencyChoices("USD", emptyList(), "Germany", names).others.map { it.code })
        assertEquals(listOf("JPY"), currencyChoices("USD", listOf("JPY"), "yen", names).recent.map { it.code })
        assertEquals(listOf("GBP"), currencyChoices("USD", emptyList(), "£", names).others.map { it.code })

        val named = currencyChoices("USD", emptyList(), "sao tome") { info -> listOf("São Tomé").filter { info.code == "STN" } }
        assertEquals(listOf("STN"), named.others.map { it.code })

        val swiss = currencyChoices("CHF", listOf("EUR"), "switz", names)
        assertEquals("CHF", swiss.account?.code)
        assertEquals(emptyList(), swiss.recent)
        assertEquals(emptyList(), swiss.others)

        val none = currencyChoices("USD", listOf("EUR"), "zzzz", names)
        assertNull(none.account)
        assertEquals(emptyList(), none.recent + none.others)
    }
}
