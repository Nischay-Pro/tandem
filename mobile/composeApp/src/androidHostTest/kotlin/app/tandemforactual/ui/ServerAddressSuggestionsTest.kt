package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.feature.onboarding.abandonedServerAddressFix
import app.tandemforactual.ui.feature.onboarding.completeServerAddress
import app.tandemforactual.ui.feature.onboarding.hasOwnBudget
import app.tandemforactual.ui.feature.onboarding.recentServerAddresses
import app.tandemforactual.ui.feature.onboarding.rememberRecentServerAddress
import app.tandemforactual.ui.feature.onboarding.serverAddressLooksWrong
import app.tandemforactual.ui.feature.onboarding.serverAddressSuggestions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerAddressSuggestionsTest {
    @Test
    fun addressesWithoutASchemeUseHttpsOrHttpForHomeNetworks() {
        assertEquals("https://budget.example.com", completeServerAddress(" budget.example.com/ "))
        assertEquals("http://192.168.1.10:5006", completeServerAddress("192.168.1.10:5006"))
        assertEquals("http://localhost:5006", completeServerAddress("localhost:5006"))
        assertEquals("http://budget.example.com", completeServerAddress("http://budget.example.com"))
        assertEquals("", completeServerAddress("  "))
    }

    @Test
    fun recentServersAreRememberedNewestFirstWithoutDuplicates() {
        var saved = ""
        listOf("https://a.example.com", "https://b.example.com/", "https://A.example.com").forEach {
            saved = rememberRecentServerAddress(saved, it)
        }

        assertEquals(listOf("https://A.example.com", "https://b.example.com"), recentServerAddresses(saved))
    }

    @Test
    fun suggestionsMatchRecentServersAndOfferTheCompletedAddress() {
        val recent = listOf("https://budget.example.com", "http://192.168.1.10:5006")

        assertEquals(recent, serverAddressSuggestions("", recent).map { it.address })
        assertEquals(
            listOf("https://budget.example.com", "https://budget"),
            serverAddressSuggestions("budget", recent).map { it.address },
        )
        assertEquals(listOf("https://budget.example.com"), serverAddressSuggestions("budget.example.com", recent).map { it.address })
        assertEquals(emptyList(), serverAddressSuggestions("https://budget.example.com", recent))
    }

    @Test
    fun leavingAServerChangeWithoutSigningInPutsTheConnectedAddressBack() {
        val connected = "https://budget.example.org"
        assertEquals(connected, abandonedServerAddressFix(AppRoute.SETTINGS, "https://other.example.com", connected))
        assertNull(abandonedServerAddressFix(AppRoute.SERVER_ADDRESS, "https://other.example.com", connected))
        assertNull(abandonedServerAddressFix(AppRoute.SIGN_IN, "https://other.example.com", connected))
        assertNull(abandonedServerAddressFix(AppRoute.SETTINGS, "https://budget.example.org/", connected))
        assertNull(abandonedServerAddressFix(AppRoute.SETTINGS, "https://other.example.com", null))
    }

    @Test
    fun onlyATypedAddressThatCannotWorkExplainsTheDisabledContinue() {
        assertFalse(serverAddressLooksWrong(""))
        assertFalse(serverAddressLooksWrong("budget.example.com"))
        assertFalse(serverAddressLooksWrong("192.168.1.20:5006"))
        assertTrue(serverAddressLooksWrong("budget example"))
        assertTrue(serverAddressLooksWrong("budget.example.com:99999"))
    }

    @Test
    fun signInWelcomesBackOnlyThoseWhoOpenedTheirOwnBudget() {
        assertFalse(hasOwnBudget(AppState()))
        assertFalse(hasOwnBudget(AppState().apply { selectedBudgetId = "demo-envelope" }))
        assertTrue(hasOwnBudget(AppState().apply { selectedBudgetId = "budget-1" }))
    }
}
