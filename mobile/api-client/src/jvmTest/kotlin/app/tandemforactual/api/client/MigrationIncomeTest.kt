package app.tandemforactual.api.client

import app.tandemforactual.data.migration.MigrationSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

private const val TRANSFER_ROWS = "SELECT id FROM v_transactions WHERE transfer_id IS NOT NULL"
private const val INCOME_GROUPS = "SELECT id FROM category_groups WHERE is_income = 1 AND tombstone = 0"

class MigrationIncomeTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    @Test
    fun ynabRegisterInflowsAreIncomeAndTransfersAreLinked(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                """
                Account,Flag,Date,Payee,Category Group/Category,Category Group,Category,Memo,Outflow,Inflow,Cleared
                Checking,,11/01/2026,Starting Balance,Inflow: Ready to Assign,Inflow,Ready to Assign,,$0.00,$1000.00,Reconciled
                Savings,,11/01/2026,Starting Balance,Inflow: Ready to Assign,Inflow,Ready to Assign,,$0.00,$2000.00,Reconciled
                Brokerage,,11/01/2026,Starting Balance,,,,,$0.00,$5000.00,Reconciled
                Checking,,11/02/2026,Northwind Payroll,Inflow: Ready to Assign,Inflow,Ready to Assign,,$0.00,$3000.00,Cleared
                Checking,,11/03/2026,Tax Office,Inflow: To be Budgeted,Inflow,To be Budgeted,,$0.00,$100.00,Cleared
                Checking,,11/04/2026,Landlord,Home: Rent,Home,Rent,,$1000.00,$0.00,Cleared
                Checking,,11/05/2026,Corner Market,Everyday: Groceries,Everyday,Groceries,,$80.00,$0.00,Cleared
                Checking,,11/06/2026,Corner Market,Everyday: Groceries,Everyday,Groceries,,$0.00,$20.00,Cleared
                Checking,,11/07/2026,Transfer : Savings,,,,,$500.00,$0.00,Cleared
                Savings,,11/07/2026,Transfer : Checking,,,,,$0.00,$500.00,Cleared
                Checking,,11/08/2026,Transfer : Brokerage,Goals: Retirement,Goals,Retirement,,$200.00,$0.00,Cleared
                Brokerage,,11/08/2026,Transfer : Checking,,,,,$0.00,$200.00,Cleared
                Brokerage,,11/09/2026,Market Adjustment,,,,,$0.00,$50.00,Cleared
                """.trimIndent()
            val result = client.importIntoNewBudget(MigrationSource.YNAB, csv.encodeToByteArray())
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Income" to 310_000L), budget.income())
            assertEquals(310_000L, budget.flows.incomeMinor)
            assertEquals(mapOf("Rent" to 100_000L, "Groceries" to 6_000L, "Retirement" to 20_000L), budget.spending())
            assertEquals(234_000L, budget.balance("Checking"))
            assertEquals(250_000L, budget.balance("Savings"))
            assertEquals(525_000L, budget.balance("Brokerage"))
            assertEquals(4, budget.count(TRANSFER_ROWS))
            assertEquals(1, budget.count(INCOME_GROUPS))
            assertEquals(1, budget.count("SELECT id FROM accounts WHERE name = 'Brokerage' AND offbudget = 1"))

            val again = client.importMigrationToBudget(result.budgetId, null, MigrationSource.YNAB, csv.encodeToByteArray())
            assertEquals(0, again.transactionsImported)
            assertEquals(0, again.accountsCreated)
            assertEquals(0, again.categoriesCreated)
            assertEquals(4, client.imported(result.budgetId).count(TRANSFER_ROWS))
        }

    @Test
    fun mintIncomeCategoriesAreIncomeAndRefundsStaySpending(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                """
                Date,Description,Original Description,Amount,Transaction Type,Category,Account Name,Labels,Notes
                11/02/2026,Northwind Payroll,NORTHWIND PAYROLL,2500.00,credit,Paycheck,Checking,,
                11/03/2026,Credit Union,DIVIDEND,3.10,credit,Interest Income,Checking,,
                11/04/2026,Landlord,CHECK 104,1000.00,debit,Rent,Checking,,
                11/05/2026,Corner Market,CORNER MARKET,50.00,debit,Groceries,Checking,,
                11/06/2026,Corner Market,CORNER MARKET,8.00,credit,Groceries,Checking,,
                """.trimIndent()
            val result = client.importIntoNewBudget(MigrationSource.MINT, csv.encodeToByteArray())
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Paycheck" to 250_000L, "Interest Income" to 310L), budget.income())
            assertEquals(mapOf("Rent" to 100_000L, "Groceries" to 4_200L), budget.spending())
            assertEquals(146_110L, budget.balance("Checking"))
            assertEquals(1, budget.count(INCOME_GROUPS))
        }

    @Test
    fun monarchIncomeCategoriesUseTheBudgetsIncomeGroup(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                """
                Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID
                2026-11-02,Northwind Payroll,Paychecks,Joint Checking,PAYROLL,,3200.00,,m-1
                2026-11-03,Credit Union,Interest,Joint Checking,DIVIDEND,,4.20,,m-2
                2026-11-04,Landlord,Rent,Joint Checking,CHECK 104,,-1400.00,,m-3
                2026-11-05,Home Depot,Shopping,Joint Checking,HOME DEPOT,,-100.00,,m-4
                2026-11-06,Home Depot,Shopping,Joint Checking,HOME DEPOT,,42.10,,m-5
                """.trimIndent()
            val result = client.importIntoNewBudget(MigrationSource.MONARCH, csv.encodeToByteArray())
            val budget = client.imported(result.budgetId!!)

            assertEquals(5, result.transactionsImported)
            assertEquals(mapOf("Paychecks" to 320_000L, "Interest" to 420L), budget.income())
            assertEquals(mapOf("Rent" to 140_000L, "Shopping" to 5_790L), budget.spending())
            assertEquals(1, budget.count(INCOME_GROUPS))
            assertEquals(
                2,
                budget.count(
                    "SELECT c.id FROM categories c JOIN category_groups g ON g.id = c.cat_group " +
                        "WHERE c.name IN ('Paychecks', 'Interest') AND c.is_income = 1 AND g.is_income = 1",
                ),
            )
        }

    @Test
    fun simplifiIncomeGoesToTheIncomeCategory(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                """
                Date,Account,Payee,Category,Amount,State,Tags,Notes
                2026-11-02,Checking,Northwind Payroll,Income,3000.00,Cleared,,
                2026-11-03,Checking,Target,Shopping,-65.00,Cleared,,
                2026-11-04,Checking,Target,Shopping,15.00,Cleared,,
                """.trimIndent()
            val result = client.importIntoNewBudget(MigrationSource.SIMPLIFI, csv.encodeToByteArray())
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Income" to 300_000L), budget.income())
            assertEquals(mapOf("Shopping" to 5_000L), budget.spending())
            assertEquals(1, result.categoriesCreated)
        }

    @Test
    fun fireflyDepositsOpeningBalancesAndTransfersKeepTheirMeaning(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val csv =
                """
                journal_id,type,amount,currency_code,foreign_amount,description,date,source_name,source_type,destination_name,destination_type,category
                1,Opening balance,1000.00,USD,,Opening,2026-11-01,Initial balance for Checking,Initial balance account,Checking,Asset account,
                2,Opening balance,-300.00,USD,,Opening,2026-11-01,Credit Card,Asset account,Initial balance for Credit Card,Initial balance account,
                3,Deposit,2500.00,USD,,Salary,2026-11-02,Northwind,Revenue account,Checking,Asset account,Salary
                4,Withdrawal,-900.00,USD,,Rent,2026-11-03,Checking,Asset account,Landlord,Expense account,Rent
                5,Transfer,400.00,USD,,Monthly saving,2026-11-04,Checking,Asset account,Savings,Asset account,
                6,Reconciliation,5.00,USD,,Correction,2026-11-05,Checking,Asset account,Checking reconciliation,Reconciliation account,
                7,Deposit,10.00,USD,,Found cash,2026-11-06,Cash,Revenue account,Checking,Asset account,
                """.trimIndent()
            val result = client.importIntoNewBudget(MigrationSource.FIREFLY, csv.encodeToByteArray())
            val budget = client.imported(result.budgetId!!)

            assertEquals(3, result.accountsCreated)
            assertEquals(mapOf("Salary" to 250_000L), budget.income())
            assertEquals(251_000L, budget.flows.incomeMinor)
            assertEquals(mapOf("Rent" to 90_000L), budget.spending())
            assertEquals(500L, budget.flows.uncategorizedOutflow.amountMinor)
            assertEquals(220_500L, budget.balance("Checking"))
            assertEquals(40_000L, budget.balance("Savings"))
            assertEquals(-30_000L, budget.balance("Credit Card"))
            assertEquals(2, budget.count(TRANSFER_ROWS))
        }
}
