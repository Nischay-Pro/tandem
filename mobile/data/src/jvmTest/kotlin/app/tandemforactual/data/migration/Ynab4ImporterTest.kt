@file:Suppress("LongMethod")

package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ZipArchive
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Ynab4ImporterTest {
    private fun tempDb(): Pair<ActualDatabase, File> {
        val file = createTempFile(suffix = ".sqlite").toFile()
        return ActualDatabase(BundledSQLiteDriver().open(file.path)) to file
    }

    private fun resourceText(name: String): String = javaClass.getResource("/migration/$name")!!.readText()

    @Test
    fun parsesYnab4BudgetYfullWithSplitsTransfersTombstonesAndMonthlyBudgets() {
        val (db, file) = tempDb()
        try {
            val staging = MigrationStagingStore(db)
            val summary = Ynab4Importer.stageBudgetYfull(resourceText("ynab4_sample.json"), staging)
            assertEquals(3, summary.accounts.size)
            assertEquals(3, summary.categories.size)
            assertEquals(2, summary.payees.size)
            assertEquals(3, summary.transactionCount)
            assertEquals(1, summary.splitCount)
            assertEquals(1, summary.transferCount)
            assertEquals(1, summary.skippedCount)
            assertEquals(2, summary.allocations.size)
            assertEquals("2026-11", summary.allocations[0].month)
            assertEquals(40000L, summary.allocations[0].budgetedMinor)
            assertTrue(summary.allocations[0].carryover)
            assertFalse(summary.allocations[1].carryover)

            val staged = mutableListOf<StagedTransaction>()
            staging.forEachPage { staged += it }
            assertEquals("ynab4:sub-1", staged[0].importedId)
            assertEquals(-5000L, staged[0].amountMinor)
            assertEquals("Everyday Expenses: Groceries", staged[0].categoryName)
            assertEquals("Produce #flag-red", staged[0].notes)
            assertEquals("ynab4:sub-2", staged[1].importedId)
            assertEquals(-2550L, staged[1].amountMinor)
            assertEquals("ynab4:tx-xfer-out", staged[2].importedId)
            assertEquals(-50000L, staged[2].amountMinor)
            assertEquals(false, staged[2].cleared)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun stagesYnab4ZipArchiveAndRejectsZipSlip() {
        val (db, file) = tempDb()
        try {
            val staging = MigrationStagingStore(db)
            val sampleBytes = resourceText("ynab4_sample.json").encodeToByteArray()
            val zip =
                ZipArchive.write(
                    linkedMapOf(
                        "../evil/Budget.yfull" to "{}".encodeToByteArray(),
                        "MyBudget.ynab4/data1~dev/dev-guid/Budget.yfull" to sampleBytes,
                    ),
                )
            val summary = Ynab4Importer.stageZipArchive(zip, staging)
            assertEquals(3, summary.transactionCount)

            val emptyZip = ZipArchive.write(linkedMapOf("../Budget.yfull" to sampleBytes))
            assertFailsWith<IllegalArgumentException> {
                Ynab4Importer.stageZipArchive(emptyZip, staging)
            }
            assertFalse(Ynab4Importer.isSafeZipPath("../a/Budget.yfull"))
            assertFalse(Ynab4Importer.isSafeZipPath("/abs/Budget.yfull"))
            assertTrue(Ynab4Importer.isSafeZipPath("MyBudget.ynab4/data1/dev/Budget.yfull"))

            // Budget.ymeta picks matching relativeDataFolderName
            val ymeta = """{"relativeDataFolderName":"data1~dev"}""".encodeToByteArray()
            val withMeta =
                ZipArchive.write(
                    linkedMapOf(
                        "MyBudget.ynab4/Budget.ymeta" to ymeta,
                        "MyBudget.ynab4/data1~dev/dev-guid/Budget.yfull" to sampleBytes,
                        "MyBudget.ynab4/other/dev-guid/Budget.yfull" to "{}".encodeToByteArray(),
                    ),
                )
            assertEquals(3, Ynab4Importer.stageZipArchive(withMeta, staging).transactionCount)

            // Missing accountId and invalid amount warnings + rollback on malformed JSON
            val edgeYfull =
                """
                {
                  "accounts": [],
                  "masterCategories": [],
                  "payees": [],
                  "transactions": [
                    {"entityId":"e1","date":"2026-11-20","amount":-10.0,"isTombstone":false},
                    {"entityId":"e2","accountId":"a1","date":"2026-11-20","amount":"not-a-num","isTombstone":false},
                    {"entityId":"e3","accountId":"a1","date":"2026-11-20","amount":null,"isTombstone":false,
                     "subTransactions":[{"entityId":"s1","amount":"bad","isTombstone":false}]}
                  ]
                }
                """.trimIndent()
            val edgeSummary = Ynab4Importer.stageBudgetYfull(edgeYfull, staging)
            assertTrue(edgeSummary.warnings.any { it.reason == "missing_account" })
            assertTrue(edgeSummary.warnings.any { it.reason == "invalid_amount" })
            assertFailsWith<Exception> { Ynab4Importer.stageBudgetYfull("{not valid json", staging) }
            // Verify clearRows() works explicitly and rollback handles a closed staging DB cleanly
            val (closedDb, closedFile) = tempDb()
            val closedStaging = MigrationStagingStore(closedDb).also { it.initSchema() }
            closedDb.close()
            try {
                assertFailsWith<Exception> { Ynab4Importer.stageBudgetYfull(edgeYfull, closedStaging) }
            } finally {
                closedFile.delete()
            }
            staging.clearRows()
            assertTrue(staging.readPage(0L).isEmpty())
        } finally {
            db.close()
            file.delete()
        }
    }
}
