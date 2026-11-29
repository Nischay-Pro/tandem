package app.tandemforactual.ui

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.ui.feature.banking.linkedAccountForProviderAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BankProviderAccountLinkTest {
    private fun linkedAccount(source: String) =
        LinkedAccount(
            id = "budget-account",
            name = "Checking",
            source = source,
            providerAccountId = "provider-account-1",
            bankId = "bank-1",
            bankName = "Example Bank",
            startDate = "2026-01-01",
        )

    @Test
    fun providerAccountIdsAreScopedToTheirProvider() {
        val link = linkedAccount("simplefin")

        assertNull(linkedAccountForProviderAccount("gocardless", "provider-account-1", listOf(link)))
        assertEquals(link, linkedAccountForProviderAccount("simplefin", "provider-account-1", listOf(link)))
    }
}
