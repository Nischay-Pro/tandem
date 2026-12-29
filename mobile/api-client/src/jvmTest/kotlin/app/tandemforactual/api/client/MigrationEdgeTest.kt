package app.tandemforactual.api.client

import app.tandemforactual.data.actual.createRule
import app.tandemforactual.data.migration.MigrationSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val FIREFLY_HEADER =
    "journal_id,type,amount,currency_code,foreign_currency_code,foreign_amount,date," +
        "source_name,source_type,destination_name,destination_type,category\n"

class MigrationEdgeTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    private fun firefly(vararg lines: String) = (FIREFLY_HEADER + lines.joinToString("\n")).encodeToByteArray()

    @Test
    fun uncategorizedOpeningBalancesStayUncategorized(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val result =
                client.importIntoNewBudget(
                    MigrationSource.YNAB,
                    register("Mortgage,11/01/2026,Starting Balance,,,300000.00,0"),
                )
            val budget = client.imported(result.budgetId!!)

            assertNull(budget.budget.db.first("SELECT category FROM v_transactions")!!["category"])
            assertEquals(0L, budget.flows.incomeMinor)
            assertEquals(0, budget.flows.uncategorizedOutflow.count)
            assertEquals(-30_000_000L, budget.balance("Mortgage"))
        }

    @Test
    fun aCategorizedTransferInProvesTheOtherAccountIsOffBudget(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val result =
                client.importIntoNewBudget(
                    MigrationSource.YNAB,
                    register(
                        "Checking,11/02/2026,Transfer : Brokerage,Inflow: Ready to Assign,,0,1000.00",
                        "Brokerage,11/02/2026,Transfer : Checking,,,1000.00,0",
                    ),
                )
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Income" to 100_000L), budget.income())
            assertEquals(1, budget.count("SELECT id FROM accounts WHERE name = 'Brokerage' AND offbudget = 1"))
        }

    @Test
    fun twoEqualTransfersOnOneDayArePairedOneToOne(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val sent = "Checking,11/07/2026,Transfer : Savings,,,50.00,0"
            val received = "Savings,11/07/2026,Transfer : Checking,,,0,50.00"
            val result = client.importIntoNewBudget(MigrationSource.YNAB, register(sent, sent, received, received))
            val budget = client.imported(result.budgetId!!)

            assertEquals(4, budget.count(LINKED_ROWS))
            assertEquals(4, budget.count("SELECT DISTINCT transfer_id FROM v_transactions"))
            assertEquals(-10_000L, budget.balance("Checking"))
        }

    @Test
    fun fireflyRefundsLoansAndRepeatedReferences(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                firefly(
                    "1,Withdrawal,-50.00,USD,,,2026-11-02,Checking,Asset account,Corner Market,Expense account,Groceries",
                    "2,Deposit,8.00,USD,,,2026-11-03,Corner Market,Revenue account,Checking,Asset account,Groceries",
                    "3,Deposit,9000.00,USD,,,2026-11-04,Car Loan,Loan,Checking,Asset account,Car",
                    "4,Withdrawal,-12.00,USD,,,2026-11-05,Checking,Asset account,Bakery,Expense account,Groceries",
                    "4,Withdrawal,-13.00,USD,,,2026-11-05,Checking,Asset account,Bakery,Expense account,Groceries",
                )
            val result = client.importIntoNewBudget(MigrationSource.FIREFLY, csv)
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Groceries" to 6_700L, "Car" to -900_000L), budget.spending())
            assertEquals(1, budget.count("SELECT id FROM accounts WHERE name = 'Car Loan' AND offbudget = 1"))
            assertEquals(0L, budget.flows.incomeMinor)
            assertEquals(893_300L, budget.balance("Checking"))
            assertEquals(-900_000L, budget.balance("Car Loan"))
            assertEquals(2, budget.count(LINKED_ROWS))

            val again = client.importMigrationToBudget(result.budgetId, null, MigrationSource.FIREFLY, csv)
            assertEquals(0, again.transactionsImported)
        }

    @Test
    fun aPaidOffFireflyLoanEndsAtNothing(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                firefly(
                    "1,Deposit,9000.00,USD,,,2026-11-02,Car Loan,Loan,Checking,Asset account,",
                    "2,Withdrawal,-9000.00,USD,,,2026-11-03,Checking,Asset account,Car Loan,Loan,Car payment",
                )
            val result = client.importIntoNewBudget(MigrationSource.FIREFLY, csv)
            val budget = client.imported(result.budgetId!!)

            assertEquals(0L, budget.balance("Car Loan"))
            assertEquals(0L, budget.balance("Checking"))
            assertEquals(mapOf("Loans" to -900_000L, "Car payment" to 900_000L), budget.spending())
            assertEquals(0L, budget.flows.incomeMinor)
            assertEquals(4, budget.count(LINKED_ROWS))
        }

    @Test
    fun exchangesBetweenCurrenciesAreNotLinkedOrCountedAsIncome(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv = firefly("1,Transfer,40.00,USD,EUR,35.00,2026-11-02,Checking,Asset account,Travel,Asset account,")
            val both = client.importIntoNewBudget(MigrationSource.FIREFLY, csv)
            val budget = client.imported(both.budgetId!!)
            assertEquals(0, budget.count(LINKED_ROWS))
            assertEquals(0, budget.count(HALF_LINKED_ROWS))
            assertEquals(0L, budget.flows.incomeMinor)
            assertEquals(3_500L, budget.balance("Travel"))

            val filtered =
                client.importMigrationAsNewBudget(
                    emptyDatabase = File("../composeApp/src/commonMain/composeResources/files/empty-budget.sqlite").readBytes(),
                    newBudgetName = "Dollars",
                    source = MigrationSource.FIREFLY,
                    bytes = csv,
                    expectedCurrency = "USD",
                )
            assertEquals(1, filtered.transactionsImported)
            assertEquals(1, filtered.skippedCount)
            assertNull(client.imported(filtered.budgetId!!).balance("Travel"))
        }

    @Test
    fun aDeletedStartingBalancesCategoryIsMadeAgain(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val db = client.budget("group", null).db
            db.execute("UPDATE categories SET tombstone = 1 WHERE name = 'Starting Balances'")
            val csv =
                firefly(
                    "1,Opening balance,100.00,USD,,,2026-11-01,Initial balance,Initial balance account,Jar,Asset account,",
                )
            val result = client.importMigrationToBudget("group", null, MigrationSource.FIREFLY, csv)

            assertEquals(1, result.categoriesCreated)
            assertEquals(1, db.query("SELECT id FROM categories WHERE name = 'Starting Balances' AND tombstone = 0").size)
        }

    @Test
    fun anExpenseGroupCalledIncomeDoesNotBlockTheIncomeGroup(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val db = client.budget("group", null).db
            db.execute("UPDATE category_groups SET tombstone = 1 WHERE is_income = 1")
            db.execute("UPDATE category_groups SET name = 'Income' WHERE name = 'Bills'")
            val csv =
                "Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID\n" +
                    "2026-11-02,Northwind Payroll,Paychecks,Joint Checking,PAYROLL,,3200.00,,x-1\n"
            client.importMigrationToBudget("group", null, MigrationSource.MONARCH, csv.encodeToByteArray())

            assertEquals(1, db.query("SELECT id FROM category_groups WHERE name = 'Income (Imported)' AND is_income = 1").size)
        }

    private fun rule(
        contains: String,
        field: String,
        value: String,
    ) = buildJsonObject {
        put("stage", "pre")
        put("conditionsOp", "and")
        val condition =
            buildJsonObject {
                put("field", "imported_payee")
                put("op", "contains")
                put("value", contains)
            }
        val action =
            buildJsonObject {
                put("field", field)
                put("op", "set")
                put("value", value)
            }
        put("conditions", JsonArray(listOf(condition)))
        put("actions", JsonArray(listOf(action)))
    }

    @Test
    fun rulesCannotHalfLinkARowOrCategorizeAnOffBudgetOne(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val budget = client.budget("group", null)
            val savings =
                budget.db.first(
                    "SELECT p.id FROM payees p JOIN accounts a ON a.id = p.transfer_acct WHERE a.name = 'Savings'",
                )!!["id"] as String
            val dining = budget.db.first("SELECT id FROM categories WHERE name = 'Dining'")!!["id"] as String
            budget.edit("2026-11-21", once = null) {
                it.createRule(rule("corner market", "payee", savings))
                it.createRule(rule("dividend", "category", dining))
            }
            val csv =
                """
                Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID
                2026-11-02,Corner Market,,Checking,CORNER MARKET,,-12.00,,r-1
                2026-11-03,Credit Union,,Brokerage,DIVIDEND,,5.00,,r-2
                """.trimIndent()
            client.importMigrationToBudget("group", null, MigrationSource.MONARCH, csv.encodeToByteArray(), runRules = true)

            assertEquals(0, budget.db.query(HALF_LINKED_ROWS + " AND t.imported_id LIKE 'monarch:%'").size)
            assertNull(budget.db.first("SELECT category FROM v_transactions WHERE imported_id = 'monarch:r-2'")!!["category"])
        }
}
