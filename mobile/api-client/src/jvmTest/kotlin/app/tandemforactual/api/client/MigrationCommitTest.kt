package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.migration.MigrationDateOrder
import app.tandemforactual.data.migration.MigrationSource
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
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
            val empty = File("../composeApp/src/commonMain/composeResources/files/empty-budget.sqlite").readBytes()
            verifyYnab4NewBudgetAndValidation(server, files, client, empty, zip)
        }

    private suspend fun verifyYnab4NewBudgetAndValidation(
        server: FakeActualServer,
        files: TempBudgetFiles,
        client: TandemApiClient,
        emptyDb: ByteArray,
        zip: ByteArray,
    ) {
        val created = client.importMigrationAsNewBudget(emptyDb, "Migrated YNAB4", MigrationSource.YNAB4, zip)
        assertEquals("Migrated YNAB4", created.budgetName)
        assertTrue(created.budgetId != null && created.budgetId != "group")
        assertEquals(1, created.monthlyAllocationsImported)
        assertEquals(
            "invalid_budget_name",
            assertFailsWith<TandemApiException> {
                client.importMigrationAsNewBudget(emptyDb, "   ", MigrationSource.YNAB4, zip)
            }.errorCode,
        )
        assertEquals(
            "not_supported",
            assertFailsWith<TandemApiException> {
                signedIn(server, files).apply { budgetFiles = null }.importMigrationToBudget("group", null, MigrationSource.YNAB4, zip)
            }.errorCode,
        )
    }

    @Test
    fun importsMigrationFilesFromDiskAndHandlesErrors(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = signedIn(server, files)
            val emptyDb = client.budget("group", null).snapshot(files, "group")
            val csvFile = File.createTempFile("migration-test-", ".csv")
            var zipFile: File? = null
            try {
                zipFile = File.createTempFile("migration-test-", ".zip")
                csvFile.writeText(
                    "Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID\n" +
                        "2026-11-20,Bakery,Living: Food,Disk Checking,BAKERY,Roll,-4.25,,disk-1\n",
                )
                val progress = mutableListOf<Int>()
                val csvResult =
                    client.importMigrationFileToBudget(
                        budgetId = "group",
                        encryptionPassword = null,
                        source = MigrationSource.MONARCH,
                        filePath = csvFile.absolutePath,
                        markUnreviewed = true,
                        onProgress = { progress += it },
                    )
                assertEquals(1, csvResult.transactionsImported)
                assertEquals(1, csvResult.accountsCreated)
                assertEquals(1, csvResult.categoriesCreated)
                assertEquals(MigrationSource.MONARCH, csvResult.source)
                assertEquals(listOf(1), progress)
                verifyReimportSkipsDuplicates(client, csvFile)

                val live = client.budget("group", null)
                val tx = live.db.first("SELECT amount, notes FROM v_transactions WHERE imported_id = 'monarch:disk-1'")!!
                assertEquals(-425L, tx["amount"])
                assertTrue((tx["notes"] as String).contains("#unreviewed"))
                assertTrue(live.db.query("SELECT 1 FROM sqlite_master WHERE name GLOB 'migration_*'").isEmpty())
                assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("migrate-") })

                val newCsv =
                    client.importMigrationFileAsNewBudget(
                        emptyDatabase = emptyDb,
                        newBudgetName = "Disk CSV",
                        source = MigrationSource.MONARCH,
                        filePath = csvFile.absolutePath,
                    )
                assertEquals("Disk CSV", newCsv.budgetName)
                assertTrue(newCsv.budgetId != null && newCsv.budgetId != "group")
                assertEquals(1, newCsv.accountsCreated)
                assertEquals(1, newCsv.categoriesCreated)
                assertEquals(1, newCsv.transactionsImported)

                verifyYnab4FileImport(client, files, zipFile)
                verifyFireflyCurrencyFilterFileImport(client, csvFile)
                verifyMigrationFileErrors(server, files, client, emptyDb, csvFile, zipFile)
            } finally {
                csvFile.delete()
                zipFile?.delete()
            }
        }

    private suspend fun verifyReimportSkipsDuplicates(
        client: TandemApiClient,
        csvFile: File,
    ) {
        val reimport =
            client.importMigrationFileToBudget(
                budgetId = "group",
                encryptionPassword = null,
                source = MigrationSource.MONARCH,
                filePath = csvFile.absolutePath,
            )
        assertEquals(0, reimport.transactionsImported)
        assertEquals(1, reimport.skippedCount)
        assertEquals(0, reimport.accountsCreated)
        assertEquals(0, reimport.categoriesCreated)
        val count =
            client
                .budget("group", null)
                .db
                .query("SELECT id FROM v_transactions WHERE imported_id = 'monarch:disk-1'")
                .size
        assertEquals(1, count)
    }

    private suspend fun verifyYnab4FileImport(
        client: TandemApiClient,
        files: TempBudgetFiles,
        zipFile: File,
    ) {
        val yfull =
            """
            {
              "accounts": [{"entityId":"a1","accountName":"Disk YNAB4","onBudget":true,"hidden":false,"isTombstone":false}],
              "masterCategories": [{"entityId":"m1","name":"Home","type":"OUTFLOW","isTombstone":false,"subCategories":[{"entityId":"c1","name":"Rent","isTombstone":false}]}],
              "payees": [{"entityId":"p1","name":"Landlord","isTombstone":false}],
              "transactions": [{"entityId":"t1","accountId":"a1","categoryId":"c1","payeeId":"p1","date":"2026-11-20","amount":-9.50,"cleared":"Cleared","isTombstone":false}],
              "monthlyBudgets": [
                {"month":"2026-11-01","monthlySubCategoryBudgets":[{"categoryId":"c1","budgeted":50.00,"overspendingHandling":"Confined"}]},
                {"month":"2099-01-01","monthlySubCategoryBudgets":[{"categoryId":"c1","budgeted":10.00,"overspendingHandling":"Confined"}]}
              ]
            }
            """.trimIndent()
        zipFile.writeBytes(ZipArchive.write(linkedMapOf("Budget.yfull" to yfull.encodeToByteArray())))
        val zipResult =
            client.importMigrationFileToBudget(
                budgetId = "group",
                encryptionPassword = null,
                source = MigrationSource.YNAB4,
                filePath = zipFile.absolutePath,
            )
        assertEquals(MigrationSource.YNAB4, zipResult.source)
        assertEquals(1, zipResult.accountsCreated)
        assertEquals(1, zipResult.categoriesCreated)
        assertEquals(1, zipResult.transactionsImported)
        assertEquals(1, zipResult.monthlyAllocationsImported)
        assertEquals(1, zipResult.monthlyAllocationsSkipped)
        val live = client.budget("group", null)
        assertEquals(-950L, live.db.first("SELECT amount FROM v_transactions WHERE imported_id = 'ynab4:t1'")!!["amount"])
        assertEquals(5000L, live.db.first("SELECT amount FROM zero_budgets WHERE month = 202611 AND amount = 5000")!!["amount"])
        assertTrue(live.db.query("SELECT 1 FROM sqlite_master WHERE name GLOB 'migration_*'").isEmpty())
        assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("migrate-") })
    }

    private suspend fun verifyFireflyCurrencyFilterFileImport(
        client: TandemApiClient,
        csvFile: File,
    ) {
        csvFile.writeText(
            """
            type,date,amount,currency_code,source_name,destination_name,category_name,internal_reference
            withdrawal,03/04/2026,12.00,USD,FF Checking,Coffee,Dining,ff-usd
            withdrawal,03/04/2026,99.00,EUR,FF Checking,Hotel,Travel,ff-eur
            """.trimIndent() + "\n",
        )
        val result =
            client.importMigrationFileToBudget(
                budgetId = "group",
                encryptionPassword = null,
                source = MigrationSource.FIREFLY,
                filePath = csvFile.absolutePath,
                expectedCurrency = "USD",
                dateOrder = MigrationDateOrder.DAY_FIRST,
            )
        assertEquals(1, result.transactionsImported)
        assertEquals(1, result.skippedCount)
        val date = client.budget("group", null).db.first("SELECT date FROM v_transactions WHERE imported_id = 'firefly:ff-usd'")!!["date"]
        assertEquals(20260403L, (date as Number).toLong())
    }

    private suspend fun verifyMigrationFileErrors(
        server: FakeActualServer,
        files: TempBudgetFiles,
        client: TandemApiClient,
        emptyDb: ByteArray,
        csvFile: File,
        zipFile: File,
    ) {
        assertEquals(
            "archive_too_large",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileToBudget("group", null, MigrationSource.YNAB4, zipFile.absolutePath, maxZipBytes = 4L)
            }.errorCode,
        )
        assertEquals(
            "file_unavailable",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileToBudget("group", null, MigrationSource.MONARCH, csvFile.absolutePath + ".missing")
            }.errorCode,
        )
        assertEquals(
            "file_unavailable",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileToBudget("group", null, MigrationSource.YNAB4, zipFile.absolutePath + ".missing")
            }.errorCode,
        )
        assertEquals(
            "invalid_budget_name",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileAsNewBudget(emptyDb, "  ", MigrationSource.MONARCH, csvFile.absolutePath)
            }.errorCode,
        )
        assertEquals(
            "invalid_budget_name",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileAsNewBudget(emptyDb, "x".repeat(201), MigrationSource.MONARCH, csvFile.absolutePath)
            }.errorCode,
        )
        assertEquals(
            "not_supported",
            assertFailsWith<TandemApiException> {
                signedIn(server, files)
                    .apply { budgetFiles = null }
                    .importMigrationFileToBudget("group", null, MigrationSource.MONARCH, csvFile.absolutePath)
            }.errorCode,
        )
        assertEquals(
            "not_supported",
            assertFailsWith<TandemApiException> {
                signedIn(server, files)
                    .apply { budgetFiles = null }
                    .importMigrationFileAsNewBudget(emptyDb, "Nope", MigrationSource.MONARCH, csvFile.absolutePath)
            }.errorCode,
        )
        val beforeDeletes = server.deletes.size
        assertEquals(
            "file_unavailable",
            assertFailsWith<TandemApiException> {
                client.importMigrationFileAsNewBudget(emptyDb, "Fail", MigrationSource.MONARCH, csvFile.absolutePath + ".missing")
            }.errorCode,
        )
        assertEquals(beforeDeletes, server.deletes.size)
        verifyNewBudgetRemovedWhenStopped(server, client, emptyDb, csvFile)
    }

    private suspend fun verifyNewBudgetRemovedWhenStopped(
        server: FakeActualServer,
        client: TandemApiClient,
        emptyDb: ByteArray,
        csvFile: File,
    ) {
        val beforeDeletes = server.deletes.size
        assertFails {
            client.importMigrationFileAsNewBudget(emptyDb, "Stopped", MigrationSource.MONARCH, csvFile.absolutePath) {
                error("stopped")
            }
        }
        assertEquals(beforeDeletes + 1, server.deletes.size)
        assertFails {
            client.importMigrationAsNewBudget(emptyDb, "Stopped", MigrationSource.MONARCH, csvFile.readBytes()) {
                error("stopped")
            }
        }
        assertEquals(beforeDeletes + 2, server.deletes.size)
        assertTrue(server.deletes.none { it == "group" })
    }
}
