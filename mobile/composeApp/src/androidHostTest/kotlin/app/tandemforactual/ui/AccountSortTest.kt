package app.tandemforactual.ui

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.AccountSort
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.feature.accounts.activeAccountSort
import app.tandemforactual.ui.feature.accounts.actualAccountOrder
import app.tandemforactual.ui.feature.accounts.orderAccountsForList
import app.tandemforactual.ui.feature.accounts.savedAccountOrder
import app.tandemforactual.ui.feature.accounts.sortAccountsForBudget
import app.tandemforactual.ui.feature.accounts.sortAccountsForList
import kotlin.test.Test
import kotlin.test.assertEquals

class AccountSortTest {
    private fun account(
        name: String,
        balance: Long?,
        kind: AccountKind,
    ) = LiveAccountSummary(name, name, balance, kind, offBudget = false)

    private val accounts =
        listOf(
            account("Zeta checking", 500, AccountKind.BANK),
            account("Alpha checking", 100, AccountKind.BANK),
            account("Visa", -2_000, AccountKind.CREDIT_CARD),
            account("Amex", -50, AccountKind.CREDIT_CARD),
            account("Unknown", null, AccountKind.BANK),
        )

    private fun names(sort: AccountSort) = sortAccountsForBudget(accounts, sort).map { it.name }

    @Test
    fun sortsAcrossTheWholeSection() {
        assertEquals(listOf("Alpha checking", "Amex", "Unknown", "Visa", "Zeta checking"), names(AccountSort.NAME_ASCENDING))
        assertEquals(listOf("Zeta checking", "Visa", "Unknown", "Amex", "Alpha checking"), names(AccountSort.NAME_DESCENDING))
        assertEquals(listOf("Visa", "Amex", "Alpha checking", "Zeta checking", "Unknown"), names(AccountSort.BALANCE_ASCENDING))
        assertEquals(listOf("Zeta checking", "Alpha checking", "Amex", "Visa", "Unknown"), names(AccountSort.BALANCE_DESCENDING))
        assertEquals(listOf(true, false, true, false), AccountSort.entries.map { it.ascending })
    }

    @Test
    fun ticksTheSortTheAccountsAreInAndCustomOnceRearranged() {
        val sorted = sortAccountsForBudget(accounts, AccountSort.NAME_DESCENDING)
        assertEquals(AccountSort.NAME_DESCENDING, activeAccountSort(sorted))
        assertEquals(null, activeAccountSort(listOf(sorted[1], sorted[0]) + sorted.drop(2)))
        assertEquals(null, activeAccountSort(accounts.take(1)))
    }

    @Test
    fun typeGroupsFollowASavedSortButKeepTypeOrderWhenArrangedByHand() {
        val budget =
            listOf(
                account("Checking", 100, AccountKind.BANK),
                account("Savings", 900, AccountKind.SAVINGS),
                account("Card", 500, AccountKind.CREDIT_CARD),
                account("Brokerage", 9_000, AccountKind.INVESTMENT).copy(offBudget = true),
                account("Old", 0, AccountKind.BANK).copy(closed = true),
            )
        val byBalance = sortAccountsForBudget(budget, AccountSort.BALANCE_DESCENDING).map { it.id }
        assertEquals(
            listOf("Savings", "Card", "Checking", "Brokerage", "Old"),
            orderAccountsForList(budget, byBalance).map { it.name },
        )
        assertEquals(AccountSort.BALANCE_DESCENDING, activeAccountSort(savedAccountOrder(budget, byBalance)))
        val byHand = listOf("Card", "Savings", "Checking", "Brokerage", "Old")
        assertEquals(null, activeAccountSort(savedAccountOrder(budget, byHand)))
        assertEquals(
            listOf("Checking", "Savings", "Card", "Brokerage", "Old"),
            orderAccountsForList(budget, byHand).map { it.name },
        )
    }

    @Test
    fun savesAnOrderSortedAcrossActualsSectionsNotTandemsTypeGroups() {
        val budget =
            listOf(
                account("Zeta checking", 500, AccountKind.BANK),
                account("Amex", -50, AccountKind.CREDIT_CARD),
                account("Brokerage", 9_000, AccountKind.INVESTMENT).copy(offBudget = true),
                account("Alpha savings", 100, AccountKind.SAVINGS),
                account("Old card", 0, AccountKind.CREDIT_CARD).copy(closed = true),
            )
        val saved = sortAccountsForBudget(budget, AccountSort.NAME_ASCENDING)
        assertEquals(listOf("Alpha savings", "Amex", "Zeta checking", "Brokerage", "Old card"), saved.map { it.name })
        assertEquals(AccountSort.NAME_ASCENDING, activeAccountSort(saved))
    }

    @Test
    fun sortsFromActualsOwnOrderNotTheGroupedList() {
        val budget =
            listOf(
                account("Visa", 0, AccountKind.CREDIT_CARD).copy(sortOrder = 1.0),
                account("Checking", 0, AccountKind.BANK).copy(sortOrder = 2.0),
                account("Amex", 0, AccountKind.CREDIT_CARD).copy(sortOrder = 3.0),
                account("Brokerage", 0, AccountKind.INVESTMENT).copy(sortOrder = 2.0),
                account("New", 0, AccountKind.SAVINGS),
            )
        assertEquals(listOf("Visa", "Brokerage", "Checking", "Amex", "New"), actualAccountOrder(budget))
    }

    @Test
    fun listsEachActualSectionTogetherSoASavedSortReadsSorted() {
        val saved =
            listOf(
                account("Amex Cash", 0, AccountKind.OTHER).copy(sortOrder = 1.0),
                account("Brokerage", 0, AccountKind.OTHER).copy(sortOrder = 2.0, offBudget = true),
                account("Amex Plus", 0, AccountKind.OTHER).copy(sortOrder = 3.0),
                account("Honda loan", 0, AccountKind.OTHER).copy(sortOrder = 4.0, offBudget = true),
                account("Amex Rewards", 0, AccountKind.OTHER).copy(sortOrder = 5.0),
            )
        val listed = sortAccountsForList(saved)
        assertEquals(listOf("Amex Cash", "Amex Plus", "Amex Rewards", "Brokerage", "Honda loan"), listed.map { it.name })
        assertEquals(AccountSort.NAME_ASCENDING, activeAccountSort(savedAccountOrder(saved, saved.map { it.id })))
        assertEquals(listed.map { it.name }, orderAccountsForList(saved, saved.map { it.id }).map { it.name })
    }
}
