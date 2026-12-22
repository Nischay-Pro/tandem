package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ACCOUNT_RECONCILIATION_PAGE_SIZE
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountReconciliationTest {
    @Test
    fun olderPagesWidenTheWatchedWindowFromTheNewest() {
        assertEquals(ACCOUNT_RECONCILIATION_PAGE_SIZE, accountActivityLimit(0))
        assertEquals(3 * ACCOUNT_RECONCILIATION_PAGE_SIZE, accountActivityLimit(2 * ACCOUNT_RECONCILIATION_PAGE_SIZE))
    }

    @Test
    fun selectedTransactionsReplaceTheirPreviousClearedState() {
        val transactions =
            listOf(
                transaction("cleared", -1200, cleared = true),
                transaction("pending", -450),
                transaction("deposit", 900),
            )

        assertEquals(
            11_650L,
            reconciliationClearedBalanceMinor(10_000, transactions, setOf("pending", "deposit")),
        )
    }

    @Test
    fun emptySelectionUnclearsVisibleClearedTransactions() {
        val transactions = listOf(transaction("cleared", -1200, cleared = true))

        assertEquals(10_000L, reconciliationClearedBalanceMinor(8_800, transactions, emptySet()))
    }

    @Test
    fun reconcileStartsWithTheClearedTransactionsTicked() {
        val transactions =
            listOf(
                transaction("cleared", -1200, cleared = true),
                transaction("pending", -450),
            )

        val ticked = reconcileTickedIds(transactions, emptyMap())

        assertEquals(setOf("cleared"), ticked)
        assertEquals(8_800L, reconciliationClearedBalanceMinor(8_800, transactions, ticked))
    }

    @Test
    fun userTicksOverrideTheStartingClearedState() {
        val transactions =
            listOf(
                transaction("cleared", -1200, cleared = true),
                transaction("pending", -450),
            )

        val ticked = reconcileTickedIds(transactions, mapOf("cleared" to false, "pending" to true))

        assertEquals(setOf("pending"), ticked)
        assertEquals(9_550L, reconciliationClearedBalanceMinor(8_800, transactions, ticked))
    }

    @Test
    fun finishRequiresAnEnteredBalanceAndADifferenceOneTransactionCanHold() {
        assertEquals(false, canFinishReconciliation(null, null, busy = false))
        assertEquals(false, canFinishReconciliation(10_000, null, busy = false))
        assertEquals(true, canFinishReconciliation(10_000, 1, busy = false))
        assertEquals(true, canFinishReconciliation(0, -MAX_TRANSACTION_AMOUNT_MINOR_UNITS, busy = false))
        assertEquals(false, canFinishReconciliation(0, -MAX_TRANSACTION_AMOUNT_MINOR_UNITS - 1, busy = false))
        assertEquals(false, canFinishReconciliation(0, MAX_TRANSACTION_AMOUNT_MINOR_UNITS + 1, busy = false))
        assertEquals(false, canFinishReconciliation(10_000, 0, busy = true))
        assertEquals(true, canFinishReconciliation(10_000, 0, busy = false))
    }

    @Test
    fun differenceWaitsForBothBalances() {
        assertNull(reconciliationDifferenceMinor(null, 8_800))
        assertNull(reconciliationDifferenceMinor(10_000, null))
        assertEquals(1_200L, reconciliationDifferenceMinor(10_000, 8_800))
    }

    @Test
    fun statementBalanceReadsLikeOtherAmountsOnceTyped() {
        val state = AppState().apply { budgetDisplaySettings = US_DOLLARS }

        assertEquals("7,155.37", state.formattedStatementBalance("7155.37"))
        assertEquals("-1,200.00", state.formattedStatementBalance("-1200"))
        assertEquals("7,155.37", state.formattedStatementBalance("7,155.37"))
        assertEquals("", state.formattedStatementBalance(""))
        assertEquals("abc", state.formattedStatementBalance("abc"))
    }

    @Test
    fun aYenAccountWithAStoredFractionOpensWithNoDifference() {
        val yen = US_DOLLARS.copy(currencyCode = "JPY", currencySymbol = "¥", currencyFractionDigits = 0)
        val state = AppState().apply { budgetDisplaySettings = yen }
        val opened = state.formatAmount(9_950)

        assertEquals("99.50", opened)
        assertEquals(0L, reconciliationDifferenceMinor(state.parseAmountMinorUnits(opened), 9_950))
        assertEquals("99.50", state.formattedStatementBalance(opened))
    }

    @Test
    fun signToggleFlipsTheParsedStatementBalance() {
        listOf("12.50", "-12.50", "\u22124", "+7", "0.99").forEach { typed ->
            val toggled = toggleStatementBalanceSign(typed)

            assertEquals(!statementBalanceIsNegative(typed), statementBalanceIsNegative(toggled))
            assertEquals(-parse(typed)!!, parse(toggled))
            assertEquals(parse(typed), parse(toggleStatementBalanceSign(toggled)))
        }
    }

    @Test
    fun signToggleOnAnEmptyBalanceWaitsForDigits() {
        assertFalse(statementBalanceIsNegative(""))
        assertEquals("-", toggleStatementBalanceSign(""))
        assertTrue(statementBalanceIsNegative("-"))
        assertNull(parse("-"))
        assertEquals("", toggleStatementBalanceSign("-"))
    }

    private fun parse(typed: String) = parseAmountMinorUnits(typed, US_DOLLARS)

    private fun transaction(
        id: String,
        amountMinor: Long,
        cleared: Boolean = false,
    ) = TransactionItem(
        payee = "Payee",
        category = "Category",
        dateLabel = "Nov 1",
        amountMinorUnits = amountMinor,
        icon = "",
        recordId = id,
        cleared = cleared,
    )

    private companion object {
        val US_DOLLARS =
            BudgetDisplaySettings(
                currencyCode = "USD",
                currencySymbol = "$",
                currencyFractionDigits = 2,
                numberFormat = "comma-dot",
                hideFraction = false,
                currencySymbolPosition = null,
                currencySpaceBetweenAmountAndSymbol = false,
            )
    }
}
