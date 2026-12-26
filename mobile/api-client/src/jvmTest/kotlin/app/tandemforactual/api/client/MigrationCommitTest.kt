@file:Suppress("LongMethod")

package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.migration.MigrationSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class MigrationCommitTest {
    private val date = "2026-11-21"

    private suspend fun signedIn(
        server: FakeActualServer,
        files: ActualBudgetFiles,
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { date }).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    @Test
    fun importsCsvEndToEndAndCreatesAccountsAndCategories(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            val csv =
                """
                Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID
                2026-11-20,Coffee Shop,Living: Dining,New Checking,COFFEE,Morning,-6.50,fun,mon-1
                2026-11-21,Transfer Out,Transfer,New Checking,XFER,Move,-500.00,,mon-2
                2026-11-21,Transfer In,Transfer,New Savings,XFER,Move,500.00,,mon-3
                """.trimIndent() + "\n"
            val progress = mutableListOf<Int>()

            val result =
                client.importMigrationToBudget(
                    budgetId = "group",
                    encryptionPassword = null,
                    source = MigrationSource.MONARCH,
                    bytes = csv.encodeToByteArray(),
                    runRules = false,
                    markUnreviewed = true,
                    onProgress = { progress += it },
                )

            assertEquals(MigrationSource.MONARCH, result.source)
            assertEquals(2, result.accountsCreated)
            assertEquals(3, result.transactionsImported)
            assertEquals(0, result.skippedCount)
            assertTrue(progress.isNotEmpty() && progress.last() == 3)
            assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("migrate-") })

            val live = client.budget("group", null)
            val imported =
                live.db.query(
                    "SELECT imported_id, amount, notes FROM v_transactions WHERE imported_id IN ('monarch:mon-1', 'monarch:mon-2', 'monarch:mon-3') ORDER BY imported_id",
                )
            assertEquals(3, imported.size)
            assertEquals(-650L, imported[0]["amount"])
            assertTrue((imported[0]["notes"] as String).contains("#unreviewed"))
            // Paired transfer legs imported as-is (not doubled to 4 transactions!)
            assertEquals(-50000L, imported[1]["amount"])
            assertEquals(50000L, imported[2]["amount"])
        }

    @Test
    fun importsYnab4ZipArchiveEndToEnd(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            val yfull =
                """
                {
                  "accounts": [{"entityId":"a1","accountName":"YNAB4 Checking","onBudget":true,"hidden":false,"isTombstone":false}],
                  "masterCategories": [{"entityId":"m1","name":"Bills","type":"OUTFLOW","isTombstone":false,"subCategories":[{"entityId":"c1","name":"Solar Power","isTombstone":false}]}],
                  "payees": [{"entityId":"p1","name":"Electric Co","isTombstone":false}],
                  "transactions": [{"entityId":"t1","accountId":"a1","categoryId":"c1","payeeId":"p1","date":"2026-11-20","amount":-120.45,"cleared":"Cleared","isTombstone":false}],
                  "monthlyBudgets": [{"month":"2026-11-01","monthlySubCategoryBudgets":[{"categoryId":"c1","budgeted":250.00,"overspendingHandling":"Confined"}]}]
                }
                """.trimIndent()
            val zip = ZipArchive.write(linkedMapOf("Home.ynab4/data1/dev/Budget.yfull" to yfull.encodeToByteArray()))

            val result =
                client.importMigrationToBudget(
                    budgetId = "group",
                    encryptionPassword = null,
                    source = MigrationSource.YNAB4,
                    bytes = zip,
                )

            assertEquals(MigrationSource.YNAB4, result.source)
            assertEquals(1, result.accountsCreated)
            assertEquals(1, result.categoriesCreated)
            assertEquals(1, result.transactionsImported)
            assertEquals(1, result.monthlyAllocationsImported)
            val live = client.budget("group", null)
            val tx = live.db.first("SELECT amount FROM v_transactions WHERE imported_id = 'ynab4:t1'")!!
            assertEquals(-12045L, tx["amount"])
            val budgetRow = live.db.first("SELECT amount, carryover FROM zero_budgets WHERE month = 202611 AND amount = 25000")!!
            assertEquals(25000L, budgetRow["amount"])
            assertEquals(1L, (budgetRow["carryover"] as Number).toLong())
            assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("migrate-") })

            // Verify importMigrationAsNewBudget uploads a brand-new budget leaving original untouched
            val emptyDb = live.snapshot(files, "group")
            val created =
                client.importMigrationAsNewBudget(
                    emptyDatabase = emptyDb,
                    newBudgetName = "Migrated YNAB4",
                    source = MigrationSource.YNAB4,
                    bytes = zip,
                )
            assertEquals("Migrated YNAB4", created.budgetName)
            assertTrue(created.budgetId != null && created.budgetId != "group")
            assertEquals(1, created.monthlyAllocationsImported)
            assertEquals(
                "invalid_budget_name",
                assertFailsWith<TandemApiException> {
                    client.importMigrationAsNewBudget(emptyDb, "   ", MigrationSource.YNAB4, zip)
                }.errorCode,
            )

            // Failure during importMigrationAsNewBudget cleans up the newly created server budget
            val beforeDeletes = server.deletes.size
            assertFailsWith<Exception> {
                client.importMigrationAsNewBudget(emptyDb, "Will Fail", MigrationSource.YNAB4, "not-a-zip".encodeToByteArray())
            }
            assertEquals(beforeDeletes + 1, server.deletes.size)

            assertEquals(
                "not_supported",
                assertFailsWith<TandemApiException> {
                    signedIn(server, files).apply { budgetFiles = null }.importMigrationToBudget("group", null, MigrationSource.YNAB4, zip)
                }.errorCode,
            )
        }
}
