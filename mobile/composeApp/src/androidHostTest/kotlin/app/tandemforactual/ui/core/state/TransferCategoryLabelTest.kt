package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.ENGLISH_TRANSACTION_DATE_LABELS
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.ui.activityTransactionSubtitle
import kotlin.test.Test
import kotlin.test.assertEquals

class TransferCategoryLabelTest {
    private val accounts =
        listOf(
            record("account", "checking", "Checking", """{"offbudget":false}"""),
            record("account", "savings", "Savings", """{"offbudget":false}"""),
            record("account", "brokerage", "Brokerage", """{"offbudget":true}"""),
        )
    private val payees =
        listOf(
            record("payee", "to-checking", "Checking", """{"transfer_acct":"checking"}"""),
            record("payee", "to-savings", "Savings", """{"transfer_acct":"savings"}"""),
            record("payee", "to-brokerage", "Brokerage", """{"transfer_acct":"brokerage"}"""),
        )

    private fun transfer(
        accountId: String,
        payeeId: String,
        categoryId: String? = null,
    ) = record("transaction", "$accountId-$payeeId", json = "{}")
        .copy(accountId = accountId, payeeId = payeeId, categoryId = categoryId, amountMinor = -100, transfer = true)

    private fun item(transaction: BudgetRecordEntity) =
        buildLiveTransactionItems(
            listOf(transaction),
            accounts,
            payees,
            listOf(record("category", "investing", "Investing", "{}")),
            null,
            null,
            "2026-12-21",
            ENGLISH_TRANSACTION_DATE_LABELS,
            MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category"),
        ).single()

    private fun label(
        accountId: String,
        payeeId: String,
        categoryId: String? = null,
    ) = activityTransactionSubtitle(item(transfer(accountId, payeeId, categoryId)), showAccount = false, TRANSFER)

    @Test
    fun theUncategorizedListGoesByThePayeeWhetherOrNotTheTransferIsLinked() {
        val rows =
            listOf(
                transfer("checking", "to-savings").copy(transfer = false),
                transfer("checking", "to-brokerage").copy(transfer = false),
                transfer("checking", "to-savings").copy(recordId = "no payee", payeeId = null),
            ).map(::item)

        assertEquals(listOf("checking-to-brokerage", "no payee"), rows.uncategorized().map { it.recordId })
        assertEquals(listOf(true, true, true), rows.map { it.isTransfer })
        val split = item(transfer("checking", "to-savings").copy(transfer = false, isParent = true))
        assertEquals(false, split.isTransfer)
    }

    @Test
    fun onlyATransferThatLeavesTheBudgetShowsItNeedsACategory() {
        assertEquals("Uncategorized", label("checking", "to-brokerage"))
        assertEquals("Investing", label("checking", "to-brokerage", "investing"))
        assertEquals(TRANSFER, label("checking", "to-savings"))
        assertEquals(TRANSFER, label("brokerage", "to-checking"))
    }
}
