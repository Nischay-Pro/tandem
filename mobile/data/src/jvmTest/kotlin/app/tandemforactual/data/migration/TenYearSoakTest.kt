package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Deterministic 10-year (2016–2025, 30,000-row) scale & integrity soak tests for ALL 6 migration sources.
 * Generated in-test to avoid bloating git while verifying flat 500-row keyset paging, exact sums, and throughput.
 */
class TenYearSoakTest {
    private val rowsPerSource = 30_000
    private val accounts = (0 until 8).map { "Account $it" }
    private val categories = (0 until 40).map { "Group ${it / 8}: Category $it" }

    private fun tempDb(): Pair<ActualDatabase, File> {
        val file = createTempFile(suffix = ".sqlite").toFile()
        return ActualDatabase(BundledSQLiteDriver().open(file.path)) to file
    }

    private fun dateFor(index: Int): String {
        val year = 2016 + (index / 3000)
        val month = ((index / 250) % 12) + 1
        val day = (index % 28) + 1
        return "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
    }

    private fun assertPagesAndSum(
        source: MigrationSource,
        staging: MigrationStagingStore,
        expectedCount: Int,
        expectedSum: Long,
        elapsedMs: Long,
    ) {
        val pageSizes = mutableListOf<Int>()
        var count = 0
        var sum = 0L
        staging.forEachPage(MIGRATION_BATCH_SIZE) { page ->
            pageSizes += page.size
            count += page.size
            page.forEach { sum += it.amountMinor }
        }
        assertEquals(expectedCount, count, "$source row count mismatch")
        assertEquals(expectedSum, sum, "$source net amount sum mismatch")
        assertEquals(
            List(expectedCount / MIGRATION_BATCH_SIZE) { MIGRATION_BATCH_SIZE },
            pageSizes.dropLast(
                if (expectedCount %
                    MIGRATION_BATCH_SIZE ==
                    0
                ) {
                    0
                } else {
                    1
                },
            ),
        )
        println("SOAK $source: $count rows staged & paged (${pageSizes.size} pages) in ${elapsedMs}ms")
    }

    @Test
    fun tenYearMintSoak() {
        val (db, file) = tempDb()
        try {
            val sb = StringBuilder("Date,Description,Original Description,Amount,Transaction Type,Category,Account Name,Labels,Notes\n")
            var expectedSum = 0L
            repeat(rowsPerSource) { i ->
                val isCredit = i % 10 == 0
                val minor = (i % 500 + 1) * 100L + (i % 99)
                expectedSum += if (isCredit) minor else -minor
                val amount = "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"
                val merchant = """"Merchant, #$i""""
                sb
                    .append(dateFor(i))
                    .append(',')
                    .append(merchant)
                    .append(",ORIG $i,$amount,${if (isCredit) "credit" else "debit"},")
                    .append("${categories[i % 40]},${accounts[i % 8]},tag$i,Note $i")
                    .append('\n')
            }
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = staging.stageCsv(streamingCsvReaderOf(sb.toString()), MigrationSource.MINT)
                    assertEquals(rowsPerSource, summary.stagedCount)
                    assertEquals(0, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.MINT, staging, rowsPerSource, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun tenYearMonarchSoak() {
        val (db, file) = tempDb()
        try {
            val sb =
                StringBuilder(
                    "Date,Merchant,Category,Account,Original Statement," +
                        "Notes,Amount,Tags,Transaction ID\n",
                )
            var expectedSum = 0L
            repeat(rowsPerSource) { i ->
                val signed = if (i % 9 == 0) (i % 400 + 1) * 100L else -((i % 200 + 1) * 100L + (i % 97))
                expectedSum += signed
                val abs = kotlin.math.abs(signed)
                val sign = if (signed < 0) "-" else ""
                val date = dateFor(i)
                val cents = (abs % 100).toString().padStart(2, '0')
                sb.append(
                    "$date,Merchant $i,${categories[i % 40]},${accounts[i % 8]}," +
                        "RAW $i,Note $i,$sign${abs / 100}.$cents,t$i,mon-$i\n",
                )
            }
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = staging.stageCsv(streamingCsvReaderOf(sb.toString()), MigrationSource.MONARCH)
                    assertEquals(rowsPerSource, summary.stagedCount)
                    assertEquals(0, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.MONARCH, staging, rowsPerSource, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun tenYearYnabWebCsvSoak() {
        val (db, file) = tempDb()
        try {
            val sb = StringBuilder("Account,Flag,Date,Payee,Category Group/Category,Memo,Outflow,Inflow,Cleared\n")
            var expectedSum = 0L
            repeat(rowsPerSource) { i ->
                val isInflow = i % 12 == 0
                val minor = (i % 350 + 1) * 100L + (i % 89)
                expectedSum += if (isInflow) minor else -minor
                val formatted = "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"
                val outflow = if (isInflow) "0.00" else formatted
                val inflow = if (isInflow) formatted else "0.00"
                sb.append(
                    "${accounts[i % 8]},${if (i % 5 == 0) "Red" else ""},${dateFor(
                        i,
                    )},Payee $i,${categories[i % 40]},Memo $i,$$outflow,$$inflow,Cleared\n",
                )
            }
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = staging.stageCsv(streamingCsvReaderOf(sb.toString()), MigrationSource.YNAB)
                    assertEquals(rowsPerSource, summary.stagedCount)
                    assertEquals(0, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.YNAB, staging, rowsPerSource, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun tenYearSimplifiSoak() {
        val (db, file) = tempDb()
        try {
            val sb = StringBuilder("Date,Account,Payee,Category,Amount,State,Tags,Notes\n")
            var expectedSum = 0L
            repeat(rowsPerSource) { i ->
                val isChild = i % 3 != 0
                val minor = -((i % 150 + 1) * 100L + (i % 50))
                expectedSum += minor
                val abs = kotlin.math.abs(minor)
                val dateCol = if (isChild) "" else dateFor(i)
                val acctCol = if (isChild) "" else accounts[i % 8]
                val payeeCol = if (isChild) "" else "Payee $i"
                sb.append(
                    "$dateCol,$acctCol,$payeeCol,${categories[i % 40]},-${abs / 100}.${(abs % 100).toString().padStart(
                        2,
                        '0',
                    )},Cleared,tag,Note $i\n",
                )
            }
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = staging.stageCsv(streamingCsvReaderOf(sb.toString()), MigrationSource.SIMPLIFI)
                    assertEquals(rowsPerSource, summary.stagedCount)
                    assertEquals(0, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.SIMPLIFI, staging, rowsPerSource, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun tenYearFireflySoak() {
        val (db, file) = tempDb()
        try {
            val sb =
                StringBuilder(
                    "transaction_journal_id,type,date,amount,currency_code,source_name,destination_name,category,description,tags,notes\n",
                )
            var expectedSum = 0L
            var expectedStaged = 0
            var expectedSkipped = 0
            repeat(rowsPerSource) { i ->
                val isJpy = i % 100 == 0
                val type =
                    when (i % 3) {
                        0 -> "withdrawal"
                        1 -> "deposit"
                        else -> "transfer"
                    }
                val minor = (i % 250 + 1) * 100L
                val currency = if (isJpy) "JPY" else "USD"
                if (isJpy) {
                    expectedSkipped++
                } else {
                    // A transfer stages both of its sides, which cancel out.
                    expectedStaged += if (type == "transfer") 2 else 1
                    expectedSum +=
                        when (type) {
                            "deposit" -> minor
                            "withdrawal" -> -minor
                            else -> 0L
                        }
                }
                sb.append(
                    "ff-$i,$type,${dateFor(
                        i,
                    )}T10:00:00+00:00,${minor / 100}.00,$currency,${accounts[i % 8]},${accounts[(i + 1) % 8]},${categories[i % 40]},Desc $i,t$i,\n",
                )
            }
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = staging.stageCsv(streamingCsvReaderOf(sb.toString()), MigrationSource.FIREFLY, expectedCurrency = "USD")
                    assertEquals(expectedStaged, summary.stagedCount)
                    assertEquals(expectedSkipped, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.FIREFLY, staging, expectedStaged, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun tenYearYnab4Soak() {
        val (db, file) = tempDb()
        try {
            val sb = StringBuilder("""{"accounts":[""")
            accounts.forEachIndexed { idx, name ->
                if (idx > 0) sb.append(',')
                sb.append("""{"entityId":"a$idx","accountName":"$name","onBudget":true,"hidden":false,"isTombstone":false}""")
            }
            sb.append("""],"masterCategories":[{"entityId":"m0","name":"Expenses","type":"OUTFLOW","isTombstone":false,"subCategories":[""")
            repeat(40) { idx ->
                if (idx > 0) sb.append(',')
                sb.append("""{"entityId":"c$idx","name":"Cat $idx","isTombstone":false}""")
            }
            sb.append("""]}],"payees":[{"entityId":"p0","name":"Store","isTombstone":false}],"transactions":[""")
            var expectedSum = 0L
            repeat(rowsPerSource) { i ->
                if (i > 0) sb.append(',')
                val signed = if (i % 10 == 0) (i % 400 + 1) * 100L else -((i % 200 + 1) * 100L + (i % 97))
                expectedSum += signed
                val abs = kotlin.math.abs(signed)
                val sign = if (signed < 0) "-" else ""
                sb.append(
                    """{"entityId":"t$i","accountId":"a${i % 8}","categoryId":"c${i % 40}","payeeId":"p0","date":"${dateFor(
                        i,
                    )}","amount":$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')},"cleared":"Cleared","isTombstone":false}""",
                )
            }
            sb.append("""],"monthlyBudgets":[]}""")
            val staging = MigrationStagingStore(db)
            val elapsed =
                measureTimeMillis {
                    val summary = Ynab4Importer.stageBudgetYfull(sb.toString(), staging)
                    assertEquals(rowsPerSource, summary.transactionCount)
                    assertEquals(0, summary.skippedCount)
                }
            assertPagesAndSum(MigrationSource.YNAB4, staging, rowsPerSource, expectedSum, elapsed)
        } finally {
            db.close()
            file.delete()
        }
    }
}
