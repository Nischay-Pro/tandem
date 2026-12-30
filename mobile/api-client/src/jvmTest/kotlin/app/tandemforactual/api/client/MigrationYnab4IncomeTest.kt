package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.actual.setBudgetAmount
import app.tandemforactual.data.actual.setBudgetCarryover
import app.tandemforactual.data.actual.setBudgetType
import app.tandemforactual.data.actual.setBuffer
import app.tandemforactual.data.migration.MigrationSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlinx.coroutines.runBlocking

class MigrationYnab4IncomeTest {
    private val server = FakeActualServer()
    private val files = TempBudgetFiles()

    private fun archive(yfull: String) = ZipArchive.write(linkedMapOf("Budget.yfull" to yfull.encodeToByteArray()))

    private fun row(
        id: String,
        account: String,
        amount: String,
        category: String? = null,
        payee: String? = null,
        transfer: Pair<String, String>? = null,
    ): String =
        listOfNotNull(
            """"entityId":"$id","accountId":"$account","date":"2026-11-10","amount":$amount,"cleared":"Cleared"""",
            category?.let { """"categoryId":"$it"""" },
            payee?.let { """"payeeId":"$it"""" },
            transfer?.let { """"transferTransactionId":"${it.first}","targetAccountId":"${it.second}"""" },
        ).joinToString(",", "{", "}")

    private fun household(): ByteArray {
        val immediate = "Category/__ImmediateIncome__"
        val transactions =
            listOf(
                row("open", "chk", "1000.00", immediate, "start"),
                row("open-401k", "ret", "20000.00", payee = "start"),
                row("pay", "chk", "3000.00", immediate, "work"),
                row("bonus", "chk", "150.00", "Category/__DeferredIncome__", "work"),
                row("rent", "chk", "-1000.00", "rent", "landlord"),
                row("food", "chk", "-85.40", "food", "market"),
                row("refund", "chk", "12.40", "food", "market"),
                row("to-sav", "chk", "-500.00", transfer = "from-chk" to "sav"),
                row("from-chk", "sav", "500.00", transfer = "to-sav" to "chk"),
                row("to-401k", "chk", "-200.00", "retire", transfer = "into-401k" to "ret"),
                row("into-401k", "ret", "200.00", transfer = "to-401k" to "chk"),
            )
        return archive(
            """
            {
              "accounts": [
                {"entityId":"chk","accountName":"Checking","onBudget":true},
                {"entityId":"sav","accountName":"Savings","onBudget":true},
                {"entityId":"ret","accountName":"Retirement 401k","onBudget":false}
              ],
              "masterCategories": [{"entityId":"m1","name":"Home","type":"OUTFLOW","subCategories":[
                {"entityId":"rent","name":"Rent"},{"entityId":"food","name":"Groceries"},{"entityId":"retire","name":"Retirement"}
              ]}],
              "payees": [
                {"entityId":"start","name":"Starting Balance"},{"entityId":"work","name":"Northwind Payroll"},
                {"entityId":"landlord","name":"Landlord"},{"entityId":"market","name":"Corner Market"}
              ],
              "transactions": [${transactions.joinToString(",")}],
              "monthlyBudgets": []
            }
            """.trimIndent(),
        )
    }

    @Test
    fun ynab4IncomeTransfersAndStartingBalancesMatchActual(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val zip = household()
            val result = client.importIntoNewBudget(MigrationSource.YNAB4, zip)
            val budget = client.imported(result.budgetId!!)

            assertEquals(mapOf("Income" to 315_000L), budget.income())
            assertEquals(315_000L, budget.flows.incomeMinor)
            assertEquals(mapOf("Rent" to 100_000L, "Groceries" to 7_300L, "Retirement" to 20_000L), budget.spending())
            assertEquals(237_700L, budget.balance("Checking"))
            assertEquals(50_000L, budget.balance("Savings"))
            assertEquals(2_020_000L, budget.balance("Retirement 401k"))
            assertEquals(4, budget.count("SELECT id FROM v_transactions WHERE transfer_id IS NOT NULL"))
            assertEquals(
                1,
                budget.count(
                    "SELECT t.id FROM v_transactions t JOIN categories c ON c.id = t.category " +
                        "WHERE c.name = 'Income' AND t.amount = 100000",
                ),
            )

            val again = client.importMigrationToBudget(result.budgetId, null, MigrationSource.YNAB4, zip)
            assertEquals(0, again.transactionsImported)
            assertEquals(0, again.categoriesCreated)
            assertEquals(315_000L, client.imported(result.budgetId).flows.incomeMinor)
        }

    private fun budgeted(): ByteArray =
        archive(
            """
            {
              "accounts": [{"entityId":"chk","accountName":"Checking","onBudget":true}],
              "masterCategories": [
                {"entityId":"m1","name":"Home","type":"OUTFLOW","subCategories":[{"entityId":"rent","name":"Rent"}]},
                {"entityId":"m2","name":"Earnings","type":"INFLOW","subCategories":[{"entityId":"pay","name":"Salary"}]}
              ],
              "payees": [],
              "transactions": [${row("t1", "chk", "3000.00", "pay")}],
              "monthlyBudgets": [{"month":"2026-11-01","monthlySubCategoryBudgets":[
                {"categoryId":"rent","budgeted":1000.00},{"categoryId":"pay","budgeted":3000.00}
              ]}]
            }
            """.trimIndent(),
        )

    @Test
    fun incomeCategoriesAreBudgetedOnlyInATrackingBudget(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val envelope = client.importIntoNewBudget(MigrationSource.YNAB4, budgeted())
            assertEquals(1, envelope.monthlyAllocationsImported)
            val imported = client.imported(envelope.budgetId!!)
            assertEquals(mapOf("Salary" to 300_000L), imported.income())
            assertEquals(0, imported.count("SELECT id FROM zero_budgets WHERE amount = 300000"))

            client.budget("group", null).edit("2026-11-21", once = null) { it.setBudgetType("tracking") }
            val tracking = client.importMigrationToBudget("group", null, MigrationSource.YNAB4, budgeted())
            assertEquals(2, tracking.monthlyAllocationsImported)
            assertEquals(1, client.imported("group").count("SELECT id FROM reflect_budgets WHERE amount = 300000"))
        }

    @Test
    fun aMissingOrHiddenIncomeGroupStillImports(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val budget = client.budget("group", null)
            val csv =
                "Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID\n" +
                    "2026-11-02,Northwind Payroll,Paychecks,Joint Checking,PAYROLL,,3200.00,,h-1\n"
            budget.db.execute("UPDATE category_groups SET hidden = 1 WHERE is_income = 1")
            val hidden = client.importMigrationToBudget("group", null, MigrationSource.MONARCH, csv.encodeToByteArray())
            assertEquals(1, hidden.transactionsImported)
            assertEquals(1, hidden.categoriesCreated)

            budget.db.execute("UPDATE category_groups SET tombstone = 1 WHERE is_income = 1")
            assertEquals(1, budget.db.query("SELECT id FROM category_groups WHERE is_income = 1 AND hidden = 1").size)
            val missing =
                client.importMigrationToBudget(
                    "group",
                    null,
                    MigrationSource.MONARCH,
                    csv.replace("h-1", "h-2").encodeToByteArray(),
                )
            assertEquals(1, missing.categoriesCreated)
            assertEquals(
                1,
                budget.db.query("SELECT id FROM category_groups WHERE name = 'Income' AND is_income = 1 AND tombstone = 0").size,
            )
        }

    private fun actualFigures(): ByteArray {
        fun month(
            month: String,
            handling: String?,
        ) = """{"month":"$month-01","monthlySubCategoryBudgets":[{"categoryId":"rent","budgeted":0""" +
            handling?.let { ""","overspendingHandling":"$it"""" }.orEmpty() + "}]}"
        val split =
            """
            {"entityId":"split","accountId":"chk","date":"2026-10-05","amount":-300,"subTransactions":[
              {"entityId":"leg-rent","categoryId":"rent","amount":-100},
              {"entityId":"leg-save","amount":-200,"transferTransactionId":"saved","targetAccountId":"old"}
            ]}
            """.trimIndent()
        val saved = row("saved", "old", "200.00", transfer = "leg-save" to "chk")
        val later = row("later", "chk", "150.00", "Category/__DeferredIncome__")
        return archive(
            """
            {
              "accounts": [
                {"entityId":"chk","accountName":"Checking","onBudget":true},
                {"entityId":"old","accountName":"Old Savings","onBudget":true,"hidden":true}
              ],
              "masterCategories": [{"entityId":"m1","name":"Home","type":"OUTFLOW","subCategories":[{"entityId":"rent","name":"Rent"}]}],
              "payees": [],
              "transactions": [$split, $saved, $later],
              "monthlyBudgets": [${month("2026-12", null)}, ${month("2026-10", "Confined")}, ${month("2026-11", "AffectsBuffer")}]
            }
            """.trimIndent(),
        )
    }

    @Test
    fun ynab4SplitsHoldsRolloverAndClosedAccountsMatchActual(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val result = client.importIntoNewBudget(MigrationSource.YNAB4, actualFigures())
            val budget = client.imported(result.budgetId!!)

            assertEquals(2, budget.count(LINKED_ROWS))
            assertEquals(mapOf("Rent" to 10_000L), budget.spending())
            assertEquals(1, budget.count("SELECT id FROM accounts WHERE name = 'Old Savings' AND closed = 1"))
            assertEquals(1, budget.count("SELECT id FROM zero_budget_months WHERE id = '2026-11' AND buffered = 15000"))
            assertEquals(1, budget.count("SELECT id FROM zero_budgets WHERE month = 202610 AND carryover = 1"))
            assertEquals(0, budget.count("SELECT id FROM zero_budgets WHERE month >= 202611 AND carryover = 1"))
            assertEquals(3, result.monthlyAllocationsImported)
        }

    private fun budgetedTwice(): ByteArray {
        fun month(
            month: String,
            amount: String,
        ) = """{"month":"$month-01","monthlySubCategoryBudgets":[""" +
            """{"categoryId":"rent","budgeted":$amount,"overspendingHandling":"Confined"}]}"""
        return archive(
            """
            {
              "accounts": [
                {"entityId":"chk","accountName":"Checking","onBudget":true},
                {"entityId":"old","accountName":"Checking","onBudget":true,"hidden":true}
              ],
              "masterCategories": [{"entityId":"m1","name":"Home","type":"OUTFLOW","subCategories":[{"entityId":"rent","name":"Rent"}]}],
              "payees": [],
              "transactions": [
                ${row("t1", "chk", "150.00", "Category/__DeferredIncome__")},
                ${row("t2", "old", "-1.00", "rent")}
              ],
              "monthlyBudgets": [${month("2026-10", "0")}, ${month("2026-11", "1000.00")}]
            }
            """.trimIndent(),
        )
    }

    @Test
    fun whatTheUserBudgetedAndHeldSurvivesAnotherImport(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val result = client.importIntoNewBudget(MigrationSource.YNAB4, budgetedTwice())
            val budgetId = result.budgetId!!
            val budget = client.budget(budgetId, null)
            assertEquals(1, budget.db.query("SELECT id FROM accounts WHERE name = 'Checking' AND closed = 0").size)
            val rent = budget.db.first("SELECT id FROM categories WHERE name = 'Rent'")!!["id"] as String
            budget.edit("2026-11-21", once = null) {
                it.setBudgetCarryover(rent, "2026-11", enabled = false)
                it.setBudgetAmount(rent, "2026-10", 30_000L)
                it.setBudgetAmount(rent, "2026-11", 0L)
                it.setBuffer("2026-11", 0L)
            }

            fun state() =
                budget.db.query("SELECT month, category, amount, carryover FROM zero_budgets ORDER BY month, category") +
                    budget.db.query("SELECT id, buffered FROM zero_budget_months ORDER BY id")
            val before = state()

            val again = client.importMigrationToBudget(budgetId, null, MigrationSource.YNAB4, budgetedTwice())

            assertEquals(0, again.monthlyAllocationsImported)
            assertEquals(2, again.monthlyAllocationsKept)
            assertEquals(before, state())
        }

    /** Forty categories over fifteen months: more than one edit's worth. Rollover is turned on in the first. */
    private fun manyMonths(): ByteArray {
        val months = (8..12).map { "2026-$it" } + (1..10).map { "2027-$it" }
        val categories = (1..40).map { """{"entityId":"c$it","name":"Trip $it"}""" }
        val budgets =
            months.map { month ->
                val (year, number) = month.split("-")
                val rollover = if (month == months.first()) ""","overspendingHandling":"Confined"""" else ""
                val amounts = (1..40).joinToString(",") { """{"categoryId":"c$it","budgeted":1.00$rollover}""" }
                """{"month":"$year-${number.padStart(2, '0')}-01","monthlySubCategoryBudgets":[$amounts]}"""
            }
        return archive(
            """
            {
              "accounts": [{"entityId":"chk","accountName":"Checking","onBudget":true}],
              "masterCategories": [{"entityId":"m1","name":"Trips","type":"OUTFLOW","subCategories":[${categories.joinToString(",")}]}],
              "payees": [],
              "transactions": [${row("t1", "chk", "-1.00")}],
              "monthlyBudgets": [${budgets.joinToString(",")}]
            }
            """.trimIndent(),
        )
    }

    @Test
    fun anImportStoppedInTheBudgetsBringsEverythingWhenRunAgain(): Unit =
        runBlocking {
            val client = migrationClient(server, files)
            val budget = client.budget("group", null)
            budget.db.execute(
                "CREATE TRIGGER stop BEFORE UPDATE OF amount ON zero_budgets WHEN NEW.month = 202710 " +
                    "AND NEW.category = (SELECT id FROM categories WHERE name = 'Trip 40') BEGIN SELECT RAISE(ABORT, 'stop'); END",
            )
            assertFails { client.importMigrationToBudget("group", null, MigrationSource.YNAB4, manyMonths()) }
            budget.db.execute("DROP TRIGGER stop")

            client.importMigrationToBudget("group", null, MigrationSource.YNAB4, manyMonths())

            val trips =
                "SELECT b.month FROM zero_budgets b JOIN categories c ON c.id = b.category " +
                    "WHERE c.name LIKE 'Trip %' AND b.month BETWEEN 202608 AND 202710"
            assertEquals(600, budget.db.query("$trips AND b.amount = 100").size)
            assertEquals(600, budget.db.query("$trips AND b.carryover = 1").size)
        }
}
