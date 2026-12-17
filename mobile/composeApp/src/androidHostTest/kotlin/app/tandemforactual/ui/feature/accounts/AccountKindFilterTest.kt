package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.planning.AccountKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountKindFilterTest {
    private fun item(
        name: String,
        kind: AccountKind,
    ) = AccountListItemUi(name, name, kind, "Last synced today", "$1.00", offBudget = false)

    private val accounts =
        listOf(
            item("Everyday checking", AccountKind.BANK),
            item("Savings", AccountKind.SAVINGS),
            item("Wallet", AccountKind.CASH),
            item("Credit card", AccountKind.CREDIT_CARD),
            item("Car", AccountKind.LOAN),
            item("House", AccountKind.MORTGAGE),
            item("Brokerage", AccountKind.INVESTMENT),
            item("IRA", AccountKind.RETIREMENT),
            item("Coins", AccountKind.CRYPTO),
            item("Joint", AccountKind.OTHER),
        )

    private fun shown(filter: String) = accounts.filter { accountMatchesFilter(it, "", filter, "") }.map { it.name }

    @Test
    fun eachFilterShowsItsKindsAndEveryKindHasAFilter() {
        assertEquals(accounts.map { it.name }, shown("All"))
        assertEquals(listOf("Everyday checking", "Savings", "Wallet"), shown("Bank"))
        assertEquals(listOf("Credit card"), shown("Credit"))
        assertEquals(listOf("Car", "House"), shown("Loans"))
        assertEquals(listOf("Brokerage", "IRA", "Coins", "Joint"), shown("Other"))
        assertEquals(accounts.size, ACCOUNT_FILTERS.drop(1).sumOf { shown(it).size })
    }

    @Test
    fun searchMatchesTheKindLabel() {
        assertTrue(accountMatchesFilter(item("Joint", AccountKind.MORTGAGE), "", "All", "mortgage"))
        assertFalse(accountMatchesFilter(item("Joint", AccountKind.MORTGAGE), "", "All", "credit"))
        assertTrue(accountMatchesFilter(item("Joint", AccountKind.MORTGAGE), "Mortgages", "Loans", "mort"))
    }

    @Test
    fun searchIgnoresAccidentalOuterWhitespace() {
        assertTrue(accountMatchesFilter(item("Joint", AccountKind.MORTGAGE), "", "All", "  mortgage  "))
    }

    @Test
    fun anUnmatchedSearchOrFilterShowsItsEmptyStateWhenClosedAccountsExist() {
        val searchActive = accountFilterIsActive(searchQuery = "missing", selectedFilter = "All")
        val typeFilterActive = accountFilterIsActive(searchQuery = "", selectedFilter = "Credit")
        assertTrue(searchActive)
        assertTrue(typeFilterActive)
        assertFalse(accountFilterIsActive(searchQuery = "", selectedFilter = "All"))
        assertTrue(
            shouldShowAccountFilterEmptyState(
                visibleGroupCount = 0,
                closedAccountCount = 2,
                hasActiveFilter = searchActive,
            ),
        )
        assertTrue(
            shouldShowAccountFilterEmptyState(
                visibleGroupCount = 0,
                closedAccountCount = 2,
                hasActiveFilter = typeFilterActive,
            ),
        )
        assertFalse(
            shouldShowAccountFilterEmptyState(
                visibleGroupCount = 0,
                closedAccountCount = 2,
                hasActiveFilter = false,
            ),
        )
        assertTrue(
            shouldShowAccountFilterEmptyState(
                visibleGroupCount = 0,
                closedAccountCount = 0,
                hasActiveFilter = false,
            ),
        )
        assertFalse(
            shouldShowAccountFilterEmptyState(
                visibleGroupCount = 1,
                closedAccountCount = 2,
                hasActiveFilter = true,
            ),
        )
    }

    @Test
    fun pickerMarksGuessesAndAsksWhenThereIsNone() {
        assertNull(
            accountKindPickerHint(
                AccountKind.CREDIT_CARD,
                suggested = false,
                chooseWhatThisAccountIs = "Choose account type",
                suggestedFromName = "Suggested from the name",
            ),
        )
        assertEquals(
            "Suggested from the name",
            accountKindPickerHint(
                AccountKind.CREDIT_CARD,
                suggested = true,
                chooseWhatThisAccountIs = "Choose account type",
                suggestedFromName = "Suggested from the name",
            ),
        )
        assertEquals(
            "Choose account type",
            accountKindPickerHint(
                AccountKind.OTHER,
                suggested = true,
                chooseWhatThisAccountIs = "Choose account type",
                suggestedFromName = "Suggested from the name",
            ),
        )
    }
}
