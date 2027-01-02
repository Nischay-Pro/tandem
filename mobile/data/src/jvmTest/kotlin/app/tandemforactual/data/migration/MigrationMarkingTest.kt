package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ZipArchive
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MigrationMarkingTest {
    private fun withStore(block: (MigrationStagingStore) -> Unit) {
        val file = createTempFile(suffix = ".sqlite").toFile()
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        try {
            block(MigrationStagingStore(db))
        } finally {
            db.close()
            file.delete()
        }
    }

    private fun MigrationStagingStore.rows(): List<StagedTransaction> {
        val rows = mutableListOf<StagedTransaction>()
        forEachPage { rows += it }
        return rows
    }

    @Test
    fun ynabMarksInflowsOpeningBalancesAndTransferPairs() =
        withStore { store ->
            store.stageCsv(
                streamingCsvReaderOf(
                    """
                    Account,Date,Payee,Category Group/Category,Outflow,Inflow
                    Checking,11/01/2026,Starting Balance,Inflow: Ready to Assign,0,100
                    Checking,11/02/2026,Transfer : Brokerage,Goals: Retirement,20,0
                    Brokerage,11/02/2026,Transfer : Checking,,0,20
                    Checking,11/03/2026,Transfer : Savings,,0,0
                    Checking,11/04/2026,Transfer : ,,5,0
                    """.trimIndent(),
                ),
            )
            store.prepareCommit()
            val rows = store.rows()
            assertEquals("Income", rows[0].categoryName)
            assertTrue(rows[0].income)
            assertTrue(rows[0].openingBalance)
            assertEquals("Brokerage", rows[1].transferAccount)
            assertEquals(rows[1].transferKey, rows[2].transferKey)
            assertNull(rows[3].transferKey)
            assertNull(rows[4].transferKey)
            assertEquals(rows[2].seq, rows[1].mateSeq)
            assertEquals(rows[1].seq, store.stagedRow(rows[2].seq).mateSeq)
            assertNull(rows[3].mateSeq)
            assertEquals(rows.size, rows.mapNotNull { it.transactionId }.toSet().size)
            assertEquals(setOf("Brokerage"), store.trackingAccounts())
            assertEquals(listOf("Checking", "Brokerage"), store.stagedAccountNames())
        }

    @Test
    fun eachSourceMarksItsOwnIncomeCategories() {
        assertTrue(isIncomeCategory(MigrationSource.MINT, "Paycheck"))
        assertTrue(isIncomeCategory(MigrationSource.MONARCH, "Other Income"))
        assertTrue(isIncomeCategory(MigrationSource.SIMPLIFI, "Income: Salary"))
        assertTrue(!isIncomeCategory(MigrationSource.MINT, "Groceries"))
        assertTrue(!isIncomeCategory(MigrationSource.SIMPLIFI, "Paycheck"))
        assertTrue(!isIncomeCategory(MigrationSource.MONARCH, null))
    }

    private fun firefly(vararg lines: String) =
        streamingCsvReaderOf(
            "journal_id,type,date,amount,currency_code,foreign_currency_code,foreign_amount," +
                "source_name,source_type,destination_name,destination_type,category\n" + lines.joinToString("\n"),
        )

    @Test
    fun fireflyStagesBothSidesOfTransfersAndLoans() =
        withStore { store ->
            store.stageCsv(
                firefly(
                    "1,Deposit,2026-11-02,100,USD,,,Northwind,Revenue account,Checking,Asset account,Salary",
                    "2,Transfer,2026-11-03,40,USD,,,Checking,Asset account,Travel Card,Asset account,",
                    "3,Liability credit,2026-11-04,9000,USD,,,Car Loan,Loan,Car Loan credit,Liability credit account,",
                    "4,Deposit,2026-11-05,500,USD,,,Mortgage,Mortgage,Checking,Asset account,Home",
                ),
                MigrationSource.FIREFLY,
            )
            store.prepareCommit()
            val rows = store.rows()
            assertEquals(
                listOf("Checking", "Travel Card", "Car Loan", "Mortgage"),
                store.stagedAccountNames(),
            )
            assertEquals(setOf("Car Loan", "Mortgage"), store.trackingAccounts())
            assertEquals("Home", rows[4].categoryName)
            store.dropTables()
            assertNull(store.db.first("SELECT name FROM sqlite_master WHERE name GLOB 'migration_*'"))
            assertTrue(rows[0].income)
            assertEquals(-4000L, rows[1].amountMinor)
            assertEquals(4000L, rows[2].amountMinor)
            assertEquals("firefly:2:in", rows[2].importedId)
            assertEquals(rows[2].seq, rows[1].mateSeq)
            assertEquals("Car Loan", rows[3].accountName)
            assertEquals(-900000L, rows[3].amountMinor)
            assertTrue(!rows[4].income)
            assertEquals("Mortgage", rows[5].accountName)
            assertEquals(-50000L, rows[5].amountMinor)
            assertEquals(rows[5].seq, rows[4].mateSeq)
        }

    @Test
    fun fireflyExchangesAreNeitherLinkedNorWrittenInTheWrongCurrency() =
        withStore { store ->
            val line = "1,Transfer,2026-11-03,40,USD,EUR,35,Checking,Asset account,Travel,Asset account,"
            val blank = "2,Transfer,2026-11-03,40,USD,EUR,,Checking,Asset account,Travel,Asset account,"
            val unfiltered = store.stageCsv(firefly(line, blank), MigrationSource.FIREFLY)
            assertEquals(3, unfiltered.stagedCount)
            assertEquals(1, unfiltered.skippedCount)
            assertEquals(listOf(-4000L, 3500L, -4000L), store.rows().map { it.amountMinor })
            assertTrue(store.rows().all { it.transferKey == null && it.categoryName == "Transfer" })

            val filtered = store.stageCsv(firefly(line), MigrationSource.FIREFLY, expectedCurrency = "USD")
            assertEquals(1, filtered.stagedCount)
            assertEquals(1, filtered.skippedCount)
        }

    @Test
    fun aFireflyCategoryIsIncomeOnlyWhenItsDepositsOutweighItsWithdrawals() =
        withStore { store ->
            store.stageCsv(
                firefly(
                    "1,Withdrawal,2026-11-02,-50,USD,,,Checking,Asset account,Market,Expense account,Groceries",
                    "1,Deposit,2026-11-03,8,USD,,,Market,Revenue account,Checking,Asset account,Groceries",
                    "1,Deposit,2026-11-04,90,USD,,,Northwind,Revenue account,Checking,Asset account,Salary",
                    "1,Withdrawal,2026-11-05,-10,USD,,,Checking,Asset account,Northwind,Expense account,salary",
                ),
                MigrationSource.FIREFLY,
            )
            store.prepareCommit()
            val rows = store.rows()
            assertEquals(listOf(false, false, true, true), rows.map { it.income })
            assertEquals(4, rows.map { it.accountName to it.importedId }.toSet().size)
        }

    @Test
    fun ynab4ReadsTheLatestDeviceWithFullKnowledge() =
        withStore { store ->
            fun budget(vararg ids: String) =
                ids.joinToString(",", """{"transactions":[""", "]}") { """{"entityId":"$it","date":"2026-11-01","amount":1}""" }

            fun device(
                guid: String,
                knowledge: String,
                full: Boolean,
            ) = """{"deviceGUID":"$guid","knowledge":"$knowledge","hasFullKnowledge":$full}"""
            val entries =
                linkedMapOf(
                    "Home.ynab4/Budget.ymeta" to """{"relativeDataFolderName":"data1"}""",
                    "Home.ynab4/data1/devices/A.ydevice" to device("old", "A-5", true),
                    "Home.ynab4/data1/devices/B.ydevice" to device("new", "A-9,B-3", true),
                    "Home.ynab4/data1/devices/C.ydevice" to device("phone", "C-99", false),
                    "Home.ynab4/data1/devices/D.ydevice" to "not json",
                    "Home.ynab4/data1/old/Budget.yfull" to budget("one", "two"),
                    "Home.ynab4/data1/new/Budget.yfull" to budget("three"),
                )

            fun zip() = ZipArchive.write(entries.mapValues { it.value.encodeToByteArray() })
            assertEquals(1, Ynab4Importer.stageZipArchive(zip(), store).transactionCount)
            assertEquals("ynab4:three", store.rows().single().importedId)
            entries.remove("Home.ynab4/data1/new/Budget.yfull")
            assertFailsWith<IllegalArgumentException> { Ynab4Importer.stageZipArchive(zip(), store) }
        }

    @Test
    fun ynab4MarksIncomeOpeningBalancesAndTransfers() =
        withStore { store ->
            val summary =
                Ynab4Importer.stageBudgetYfull(
                    """
                    {
                      "accounts": [{"entityId":"a","accountName":"Checking","onBudget":true},
                                   {"entityId":"b","accountName":"Savings","onBudget":true}],
                      "payees": [{"entityId":"p","name":"Starting Balance"}],
                      "transactions": [
                        {"entityId":"t1","accountId":"a","payeeId":"p","date":"2026-11-01","amount":10,
                         "categoryId":"Category/__ImmediateIncome__"},
                        {"entityId":"t2","accountId":"a","date":"2026-11-02","amount":-5,
                         "transferTransactionId":"t3","targetAccountId":"b"}
                      ]
                    }
                    """.trimIndent(),
                    store,
                )
            val rows = store.rows()
            assertEquals(2, summary.transactionCount)
            assertEquals("Income", rows[0].categoryName)
            assertTrue(rows[0].income)
            assertTrue(!rows[0].openingBalance)
            assertEquals("Savings", rows[1].transferAccount)
            assertEquals("t2|t3", rows[1].transferKey)
        }

    // The case of Actual's `ynab4.test.ts` for income held for next month (#10034).
    @Test
    fun ynab4HoldsDeferredIncomeByPaymentMonth() =
        withStore { store ->
            fun row(
                id: String,
                date: String = "2026-12-19",
                amount: String = "1000.25",
                category: String = "Category/__DeferredIncome__",
                account: String = "checking",
                extra: String = "",
            ) = """{"entityId":"$id","accountId":"$account","date":"$date","amount":$amount,"categoryId":"$category"$extra}"""

            val split =
                listOf(
                    row("deferred", amount = "30.75"),
                    row("now", amount = "50", category = "Category/__ImmediateIncome__"),
                    row("gone-child", extra = ""","isTombstone":true"""),
                ).joinToString(",", ""","subTransactions":[""", "]")
            val transactions =
                listOf(
                    row("salary"),
                    row("immediate", amount = "50", category = "Category/__ImmediateIncome__"),
                    row("split", amount = "80.75", category = "Category/__Split__", extra = split),
                    row("next", date = "2027-01-19"),
                    row("deleted", extra = ""","isTombstone":true"""),
                    row("tracked", account = "tracking"),
                    row("reversal", date = "2027-02-10", amount = "-50"),
                ).joinToString(",")
            val summary =
                Ynab4Importer.stageBudgetYfull(
                    """
                    {"accounts": [{"entityId":"checking","accountName":"checking","onBudget":true},
                                  {"entityId":"tracking","accountName":"tracking","onBudget":false}],
                     "transactions": [$transactions]}
                    """.trimIndent(),
                    store,
                )
            // A month whose total isn't above zero is not held; the budget writer leaves it out, as Actual does.
            assertEquals(mapOf("2026-12" to 103100L, "2027-01" to 100025L, "2027-02" to -5000L), summary.heldByMonth)
        }

    @Test
    fun ynab4HoldsNextMonthsIncomeAndReadsHowOverspendingRolls() =
        withStore { store ->
            val summary =
                Ynab4Importer.stageBudgetYfull(
                    """
                    {
                      "accounts": [{"entityId":"a","accountName":"Checking","onBudget":true},
                                   {"entityId":"b","accountName":"Brokerage","onBudget":false}],
                      "masterCategories": [{"entityId":"m","name":"Bills","type":"OUTFLOW",
                                            "subCategories":[{"entityId":"rent","name":"Rent"}]}],
                      "transactions": [
                        {"entityId":"t1","accountId":"a","date":"2026-11-27","amount":100,
                         "categoryId":"Category/__DeferredIncome__"},
                        {"entityId":"t2","accountId":"a","date":"2026-11-30","amount":50,
                         "categoryId":"Category/__DeferredIncome__"},
                        {"entityId":"t3","accountId":"b","date":"2026-11-30","amount":9,
                         "categoryId":"Category/__DeferredIncome__"}
                      ],
                      "monthlyBudgets": [
                        {"month":"2026-12-01","monthlySubCategoryBudgets":[
                          {"categoryId":"rent","budgeted":900,"overspendingHandling":"AffectsBuffer"}]},
                        {"month":"2026-11-01","monthlySubCategoryBudgets":[
                          {"categoryId":"rent","budgeted":900,"overspendingHandling":"Confined"}]}
                      ]
                    }
                    """.trimIndent(),
                    store,
                )
            assertEquals(mapOf("2026-11" to 15000L), summary.heldByMonth)
            assertTrue(store.rows().all { it.income })
            assertEquals(listOf("2026-11" to true, "2026-12" to false), summary.allocations.map { it.month to it.carryover })
        }
}
