package app.tandemforactual.ui.core.state

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.budget.queuedAccountRecords
import app.tandemforactual.ui.feature.home.homeAccountRows
import kotlin.test.Test
import kotlin.test.assertEquals

class QueuedAccountCountingTest {
    private fun move(
        kind: BudgetReorderKind,
        account: String,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget", "accounts", kind, account, null, emptyList(), null, payloadJson = payload)

    private fun row(
        account: String,
        amount: Long,
    ) = SearchableBudgetTransaction("t-$account", "2026-12-05", account, null, null, amount, null, null, null, null, null, false)

    @Test
    fun theHomeRowsAddUpToTheTotalWithQueuedAccountEdits() {
        val accounts =
            queuedAccountRecords(
                "budget",
                listOf(
                    record("account", "checking", "Checking", "{}"),
                    record("account", "savings", "Savings", "{}"),
                    record("account", "old", "Old", """{"closed":true}"""),
                ),
                listOf(
                    move(BudgetReorderKind.CLOSE_ACCOUNT, "savings"),
                    move(BudgetReorderKind.REOPEN_ACCOUNT, "old"),
                    move(BudgetReorderKind.CREATE_ACCOUNT, "cash", """{"name":"Cash","offbudget":false}"""),
                ),
            )
        val transactions = listOf(row("checking", 1_000), row("savings", 2_000), row("old", 300), row("cash", 50))
        val ledger = transactions.groupBy { it.accountId.orEmpty() }.mapValues { (_, rows) -> rows.sumOf { it.amountMinor ?: 0L } }
        val open = liveAccountSummaries(accounts, ledgerBalances = ledger).filterNot { it.closed }
        val balances =
            appCounting(
                transactions,
                CountingRecordSet(emptyList(), emptyList(), emptyList(), accounts),
                emptyMap(),
                "USD",
                emptyList(),
                MonthStart(1, previousWorkingDay = false),
            ).balances("2026-12-20")

        val (shown, total) = homeAccountRows(HomeModule.ACCOUNTS, open, balances)

        assertEquals(listOf("checking", "old", "cash"), shown.map { it.id })
        assertEquals(1_350L, total.totalMinor)
        assertEquals(shown.sumOf { it.balanceMinor ?: 0L }, total.totalMinor)
    }

    @Test
    fun aQueuedRenameChangesTheAccountsNameAndKind() {
        val accounts =
            queuedAccountRecords(
                "budget",
                listOf(record("account", "savings", "Savings", """{"name":"Savings"}"""), record("account", "bare", "Bare")),
                listOf(
                    move(BudgetReorderKind.RENAME_ACCOUNT, "savings", """{"name":"Roth IRA"}"""),
                    move(BudgetReorderKind.RENAME_ACCOUNT, "bare", """{"name":"Pension"}"""),
                    move(BudgetReorderKind.RENAME_ACCOUNT, "other", null),
                ),
            )

        assertEquals(listOf("Roth IRA", "Pension"), accounts.map { it.displayName })
        assertEquals("Roth IRA", accounts.first().recordBody()?.stringValue("name"))
        assertEquals(null, accounts.last().localJson)
        val classes = ACTUAL_COUNTING.accountClasses(accounts)
        assertEquals(mapOf("savings" to AccountClass.RETIREMENT, "bare" to AccountClass.RETIREMENT), classes)
    }
}
