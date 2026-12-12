package app.tandemforactual.ui

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.bank.BankProviders
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.feature.banking.bankRegionList
import app.tandemforactual.ui.feature.banking.homeBankRegions
import app.tandemforactual.ui.feature.banking.splitBankProviders
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.session_list_comma
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BankRegionsTest {
    @Test
    fun showsTheBudgetCountrysProvidersAndTucksTheRestAway() {
        val (nearby, elsewhere) = splitBankProviders(BankProviders.all, homeBankRegions("usd"), emptySet())
        assertEquals(listOf("SimpleFIN"), nearby.map { it.displayName })
        assertTrue(elsewhere.none { Region.US in it.regions })
        assertEquals(BankProviders.all.size, nearby.size + elsewhere.size)
    }

    @Test
    fun euCurrenciesOutsideTheEuroShowTheEuProvidersFirst() {
        listOf("CZK", "DKK", "HUF", "PLN", "RON", "SEK").forEach { code ->
            assertEquals(setOf(Region.EU, Region.GLOBAL), homeBankRegions(code.lowercase()))
            val nearby = splitBankProviders(BankProviders.all, homeBankRegions(code), emptySet()).first
            assertEquals(setOf("goCardless", "enableBanking"), nearby.map { it.source }.toSet())
        }
    }

    @Test
    fun keepsLinkedProvidersAndShowsEverythingWhenTheCountryIsUnknown() {
        val linked = splitBankProviders(BankProviders.all, homeBankRegions("CAD"), setOf("goCardless")).first
        assertEquals(setOf("simpleFin", "goCardless"), linked.map { it.source }.toSet())
        assertEquals(emptySet(), homeBankRegions("JPY"))
        assertEquals(emptySet(), homeBankRegions(null))
        assertEquals(BankProviders.all, splitBankProviders(BankProviders.all, emptySet(), emptySet()).first)
    }

    @Test
    fun regionHeadingsJoinWithTheTranslatedAndInsteadOfAnAmpersand() {
        val us = "United States".asUiText()
        val canada = "Canada".asUiText()
        val uk = "United Kingdom".asUiText()
        assertEquals(us, bankRegionList(listOf("United States")))
        assertEquals(uiText(Res.string.session_list_and, us, canada), bankRegionList(listOf("United States", "Canada")))
        assertEquals(
            uiText(Res.string.session_list_and, uiText(Res.string.session_list_comma, us, canada), uk),
            bankRegionList(listOf("United States", "Canada", "United Kingdom")),
        )
    }
}
