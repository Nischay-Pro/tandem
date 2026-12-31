package app.tandemforactual.data.migration

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MigrationStagingTest {
    private fun tempDb(): Pair<ActualDatabase, File> {
        val file = createTempFile(suffix = ".sqlite").toFile()
        return ActualDatabase(BundledSQLiteDriver().open(file.path)) to file
    }

    private fun resourceText(name: String): String = javaClass.getResource("/migration/$name")!!.readText()

    @Test
    fun streamingCsvReaderHandlesBomMultilineQuotesEscapesAndZeroRows() {
        val csv =
            "\uFEFF" +
                """
                h1,h2,h3
                "a,b","c""d","line1
                line2"

                0.00,plain,"unclosed
                """.trimIndent()
        val rows = mutableListOf<List<String>>()
        streamingCsvReaderOf(csv).forEachRow { rows += it }
        assertEquals(3, rows.size)
        assertEquals(listOf("h1", "h2", "h3"), rows[0])
        assertEquals(listOf("a,b", "c\"d", "line1\nline2"), rows[1])
        assertEquals(listOf("0.00", "plain", "unclosed"), rows[2])
    }

    @Test
    fun mintSampleStagesCleanlyAndSkipsInvalidOrPre1995Rows() {
        val (db, file) = tempDb()
        try {
            val store = MigrationStagingStore(db)
            val summary = store.stageCsv(streamingCsvReaderOf(resourceText("mint_sample.csv")))
            assertEquals(MigrationSource.MINT, summary.source)
            assertEquals(3, summary.stagedCount)
            assertEquals(3, summary.skippedCount)
            assertEquals(listOf("Main Checking"), summary.accounts)
            assertEquals(listOf("Groceries", "Paycheck"), summary.categories)
            assertEquals("2026-11-20", summary.earliestDate)
            assertEquals("2026-11-22", summary.latestDate)
            assertEquals(
                listOf("date_before_1995", "invalid_date", "invalid_amount"),
                summary.warnings.map { it.reason },
            )

            val staged = mutableListOf<StagedTransaction>()
            store.forEachPage(pageSize = 2) { staged += it }
            assertEquals(3, staged.size)
            assertEquals(-8450L, staged[0].amountMinor)
            assertEquals("Dinner\nand snacks #food #weekly", staged[0].notes)
            assertEquals(250000L, staged[1].amountMinor)
            assertEquals(0L, staged[2].amountMinor)
            assertTrue(staged[0].importedId.startsWith("mint-"))
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun monarchSampleUsesNativeIdsAndSignedAmounts() {
        val (db, file) = tempDb()
        try {
            val store = MigrationStagingStore(db)
            val summary = store.stageCsv(streamingCsvReaderOf(resourceText("monarch_sample.csv")))
            assertEquals(MigrationSource.MONARCH, summary.source)
            assertEquals(4, summary.stagedCount)
            assertEquals(1, summary.skippedCount)

            val staged = mutableListOf<StagedTransaction>()
            store.forEachPage { staged += it }
            assertEquals("monarch:mon-101", staged[0].importedId)
            assertEquals(-575L, staged[0].amountMinor)
            assertEquals("Morning latte #coffee #work", staged[0].notes)
            assertEquals(320000L, staged[1].amountMinor)
            assertEquals(-50000L, staged[2].amountMinor)
            assertTrue(staged[2].importedId.startsWith("monarch-"))
            assertEquals(4210L, staged[3].amountMinor)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun detectsUnsupportedFormatsAndLargeStreamingExports() {
        val (db, file) = tempDb()
        try {
            val store = MigrationStagingStore(db)
            assertNull(detectMigrationSource(listOf("foo", "bar")))
            assertFailsWith<IllegalStateException> { store.stageCsv(streamingCsvReaderOf("")) }
            assertFailsWith<IllegalStateException> { store.stageCsv(streamingCsvReaderOf("a,b\n1,2")) }
            // All 5 adapters are now supported; verify unsupported random header still throws
            assertFailsWith<IllegalStateException> {
                store.stageCsv(streamingCsvReaderOf("a,b\n1,2"))
            }

            // 1,200 rows verifies multiple 500-row flush & keyset-pagination boundaries
            val sb = StringBuilder("Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags\n")
            repeat(1200) { i ->
                sb.append("2026-01-${(i % 28 + 1).toString().padStart(2, '0')},Shop $i,Food,Chk,ORIG,,-$i.00,\n")
            }
            val summary = store.stageCsv(streamingCsvReaderOf(sb.toString()))
            assertEquals(1200, summary.stagedCount)
            val pageSizes = mutableListOf<Int>()
            store.forEachPage { pageSizes += it.size }
            assertEquals(listOf(500, 500, 200), pageSizes)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun dateHelpersHandleEdgeCases() {
        assertNull(parseMigrationDate("2026-13-01"))
        assertNull(parseMigrationDate("2026-01-40"))
        assertNull(parseMigrationDate("2026-02-31"))
        assertNull(parseMigrationDate("2026-04-31"))
        assertNull(parseMigrationDate("2025-02-29"))
        assertEquals("2024-02-29", parseMigrationDate("2024-02-29"))
        assertNull(parseMigrationDate("2026-+1-01"))
        assertNull(parseMigrationDate("001/002/2026"))
        assertNull(parseMigrationDate("99/01/2026"))
        assertNull(parseMigrationDate("19/01/20"))
        assertNull(parseMigrationDate("not-a-date"))
        assertEquals("2026-03-05", parseMigrationDate("3/5/2026"))
        assertEquals("2026-05-03", parseMigrationDate("3/5/2026", MigrationDateOrder.DAY_FIRST))
        assertEquals("2026-03-05", parseMigrationDate("3-5-2026", MigrationDateOrder.MONTH_FIRST))
        assertEquals("2026-11-25", parseMigrationDate("25.11.2026"))
        assertEquals("2026-03-05", parseMigrationDate("5.3.2026"))
        assertEquals("2026-11-25", parseMigrationDate("25-11-2026"))
        assertEquals("2026-11-25", parseMigrationDate("25/11/2026"))
        assertEquals("2026-11-25", parseMigrationDate("11/25/2026"))
        assertEquals("2026-11-25", parseMigrationDate("11/25/2026", MigrationDateOrder.DAY_FIRST))
        assertEquals("2026-11-25", parseMigrationDate("11-25-2026"))
        assertNull(parseMigrationDate("ab/01/2026"))
        assertNull(parseMigrationDate("01/ab/2026"))
        assertNull(parseMigrationDate("32.01.2026"))
        assertNull(parseMigrationDate("29.02.2025"))
    }

    @Test
    fun amountHelpersHandleEdgeCases() {
        assertEquals(0L, parseMinorUnits(".00"))
        assertEquals(100000L, parseMinorUnits("1,000"))
        assertEquals(-250000L, parseMinorUnits("-2,500"))
        assertEquals(-100000L, parseMinorUnits("(1,000)"))
        assertEquals(123456700L, parseMinorUnits("1,234,567"))
        assertEquals(100000L, parseMinorUnits("¥1,000"))
        assertEquals(5000L, parseMinorUnits("€50.00"))
        assertEquals(2550L, parseMinorUnits("£25.50"))
        assertNull(parseMinorUnits("1,2.34"))
        assertEquals(1100L, parseMinorUnits("10.999"))
        assertEquals(123456L, parseMinorUnits("1,234.56"))
        assertEquals(123456L, parseMinorUnits("1.234,56"))
        assertEquals(123456789L, parseMinorUnits("1.234.567,89"))
        assertEquals(1250L, parseMinorUnits("12,50"))
        assertEquals(-1250L, parseMinorUnits("-12,50"))
        assertEquals(50L, parseMinorUnits(",50"))
        assertEquals(123456L, parseMinorUnits("1 234,56"))
        assertEquals(123456L, parseMinorUnits("€1\u00A0234,56"))
        assertEquals(123457L, parseMinorUnits("1.234,567"))
        assertNull(parseMinorUnits("1,234,56"))
        assertNull(parseMinorUnits("1.23,456"))
        assertNull(parseMinorUnits("--10.00"))
        assertNull(parseMinorUnits("(-10.00)"))
        assertNull(parseMinorUnits("(+10.00)"))
        assertNull(parseMinorUnits("10.-5"))
        assertNull(parseMinorUnits("1.23.4"))
        assertNull(parseMinorUnits("."))
        assertNull(parseMinorUnits("(-)"))
        assertNull(parseMinorUnits("99999999999999999999.00"))
        assertNull(parseMinorUnits(""))
        assertNull(parseMinorUnits("xyz"))
        assertNull(parseMinorUnits("12.xx"))
        assertNull(combineNotesAndTags("", ""))
        assertEquals("note", combineNotesAndTags("note", "  "))
    }

    @Test
    fun adversarialGuardsPreventOomCorruptionAndStagedDataLoss() {
        assertNull(streamingCsvReaderOf("").readRow())
        assertFailsWith<IllegalArgumentException> {
            streamingCsvReaderOf("x".repeat(20), maxRecordChars = 10).readRow()
        }
        assertFailsWith<IllegalArgumentException> {
            streamingCsvReaderOf("a,b,c,d", maxFields = 3).readRow()
        }
        assertFailsWith<IllegalArgumentException> {
            streamingCsvReaderOf("\"a\n" + "x".repeat(20), maxRecordChars = 10).readRow()
        }

        val (db, file) = tempDb()
        try {
            val store = MigrationStagingStore(db)
            store.stageCsv(streamingCsvReaderOf(resourceText("monarch_sample.csv")))
            // Failed stageCsv must NOT wipe previously staged rows
            assertFailsWith<IllegalStateException> { store.stageCsv(streamingCsvReaderOf("a,b\n1,2")) }
            assertEquals(4L, db.first("SELECT count(*) AS n FROM migration_staging")!!["n"])
            assertFailsWith<IllegalArgumentException> { store.forEachPage(pageSize = 0) {} }
        } finally {
            db.close()
            file.delete()
        }

        // Duplicate importedId uses per-key occurrence index, not shifting row numbers
        val headers =
            listOf(
                "Date",
                "Description",
                "Original Description",
                "Amount",
                "Transaction Type",
                "Category",
                "Account Name",
                "Labels",
                "Notes",
            )
        val a1 = MintCsvAdapter(headers)
        val a2 = MintCsvAdapter(headers)
        val coffee = listOf("11/20/2026", "Coffee", "COFFEE", "5.00", "debit", "Dining", "Chk", "", "")
        val inserted = listOf("11/19/2026", "Other", "OTHER", "1.00", "debit", "Misc", "Chk", "", "")
        val r1 = (a1.parse(coffee) as RowParseResult.Ok).row.importedId
        a2.parse(inserted)
        val r2 = (a2.parse(coffee) as RowParseResult.Ok).row.importedId
        assertEquals(r1, r2)
    }

    @Test
    fun ynabSimplifiAndFireflyAdaptersStageAccurately() {
        val (db, file) = tempDb()
        try {
            val store = MigrationStagingStore(db)
            val ynab = store.stageCsv(streamingCsvReaderOf(resourceText("ynab_register_sample.csv")))
            assertEquals(MigrationSource.YNAB, ynab.source)
            assertEquals(4, ynab.stagedCount)
            val ynabRows = mutableListOf<StagedTransaction>()
            store.forEachPage { ynabRows += it }
            assertEquals(-4520L, ynabRows[0].amountMinor)
            assertEquals("Living: Groceries", ynabRows[0].categoryName)
            assertEquals("Weekly veggies #flag-red", ynabRows[0].notes)
            assertEquals(250000L, ynabRows[1].amountMinor)
            assertEquals(false, ynabRows[2].cleared)

            val simplifi = store.stageCsv(streamingCsvReaderOf(resourceText("simplifi_sample.csv")))
            assertEquals(MigrationSource.SIMPLIFI, simplifi.source)
            assertEquals(4, simplifi.stagedCount)
            val simplifiRows = mutableListOf<StagedTransaction>()
            store.forEachPage { simplifiRows += it }
            // Split child rows inherit parent date, account, and payee
            assertEquals("2026-11-20", simplifiRows[1].dateIso)
            assertEquals("Checking", simplifiRows[1].accountName)
            assertEquals("Target", simplifiRows[1].payeeName)
            assertEquals(-2500L, simplifiRows[2].amountMinor)
            assertEquals(false, simplifiRows[2].cleared)

            val simplifiAdapter = SimplifiCsvAdapter(listOf("Date", "Account", "Payee", "Category", "Amount", "State", "Tags", "Notes"))
            assertTrue(
                simplifiAdapter.parse(listOf("2026-11-20", "Checking", "Store", "Food", "-10.00", "Cleared", "", "")) is RowParseResult.Ok,
            )
            assertEquals(
                RowParseResult.Skip("invalid_amount"),
                simplifiAdapter.parse(listOf("2026-11-20", "Checking", "Store", "Food", "bad", "Cleared", "", "")),
            )
            assertEquals(
                RowParseResult.Skip("invalid_date"),
                simplifiAdapter.parse(listOf("", "", "", "OrphanAfterBadAmt", "-2.00", "Cleared", "", "")),
            )
            assertTrue(
                simplifiAdapter.parse(listOf("2026-11-20", "Checking", "Store", "Food", "-10.00", "Cleared", "", "")) is RowParseResult.Ok,
            )
            assertEquals(
                RowParseResult.Skip("invalid_date"),
                simplifiAdapter.parse(listOf("bad-date", "Other", "Bad", "Misc", "-5.00", "Cleared", "", "")),
            )
            assertEquals(
                RowParseResult.Skip("invalid_date"),
                simplifiAdapter.parse(listOf("", "", "", "Orphan", "-2.00", "Cleared", "", "")),
            )
            assertFireflyAndEdgeCases(store, simplifiAdapter)
        } finally {
            db.close()
            file.delete()
        }
    }

    private fun assertFireflyAndEdgeCases(
        store: MigrationStagingStore,
        simplifiAdapter: SimplifiCsvAdapter,
    ) {
        val ffAdapter = FireflyCsvAdapter(listOf("type", "date", "amount", "currency_code", "source_name", "destination_name"))
        val ffTransfer =
            (
                ffAdapter.parse(
                    listOf("transfer", "2026-11-20", "500.00", "USD", "Checking", "Savings"),
                ) as RowParseResult.Ok
            ).row
        assertEquals(-50000L, ffTransfer.amountMinor)
        assertEquals("Checking", ffTransfer.accountName)

        val firefly = store.stageCsv(streamingCsvReaderOf(resourceText("firefly_sample.csv")), expectedCurrency = "USD")
        assertEquals(MigrationSource.FIREFLY, firefly.source)
        assertEquals(2, firefly.stagedCount)
        assertEquals(1, firefly.skippedCount)
        assertEquals(listOf("currency_mismatch"), firefly.warnings.map { it.reason })
        val fireflyRows = mutableListOf<StagedTransaction>()
        store.forEachPage { fireflyRows += it }
        assertEquals("firefly:ff-101", fireflyRows[0].importedId)
        assertEquals(-8950L, fireflyRows[0].amountMinor)
        assertEquals(240000L, fireflyRows[1].amountMinor)
        assertEquals("Checking", fireflyRows[1].accountName)

        val mintAdapter =
            MintCsvAdapter(
                listOf(
                    "Date",
                    "Description",
                    "Original Description",
                    "Amount",
                    "Transaction Type",
                    "Category",
                    "Account Name",
                    "Labels",
                    "Notes",
                ),
            )
        val mintOtherRow =
            mintAdapter.parse(
                listOf("11/20/2026", "Adj", "ADJ", "12.50", "other", "Misc", "Chk", "", ""),
            ) as RowParseResult.Ok
        assertEquals(1250L, mintOtherRow.row.amountMinor)
        val ffOtherRow =
            ffAdapter.parse(
                listOf("opening balance", "2026-11-20", "100.00", "USD", "Checking", "Opening"),
            ) as RowParseResult.Ok
        assertEquals(10000L, ffOtherRow.row.amountMinor)
        assertStagingGuards(store, simplifiAdapter)
    }

    private fun assertStagingGuards(
        store: MigrationStagingStore,
        simplifiAdapter: SimplifiCsvAdapter,
    ) {
        assertTrue(
            simplifiAdapter.parse(listOf("2026-11-20", "Checking", "Store", "Food", "-10.00", "Cleared", "", "")) is RowParseResult.Ok,
        )
        assertEquals(
            RowParseResult.Skip("date_before_1995"),
            simplifiAdapter.parse(listOf("1990-01-01", "Checking", "Old", "Misc", "-1.00", "Cleared", "", "")),
        )
        assertEquals(
            RowParseResult.Skip("invalid_date"),
            simplifiAdapter.parse(listOf("", "", "", "OrphanAfterOld", "-2.00", "Cleared", "", "")),
        )
        assertTrue(store.readPage(0L).isNotEmpty())
        assertFailsWith<UnsupportedOperationException> {
            store.stageCsv(streamingCsvReaderOf("a,b\n1,2"), source = MigrationSource.YNAB4)
        }
        assertFailsWith<IllegalArgumentException> {
            store.stageCsv(
                streamingCsvReaderOf("Date,Amount\n" + "x".repeat(40), maxRecordChars = 16),
                source = MigrationSource.MINT,
            )
        }
        assertTrue(store.readPage(0L).isEmpty())
    }

    @Test
    fun aFileWithoutTheExportsColumnsIsRefused() {
        requireMigrationColumns(listOf("Account", "Date", "Outflow", "Inflow"), MigrationSource.YNAB)
        requireMigrationColumns(listOf(" date ", "AMOUNT"), MigrationSource.MINT)
        MigrationSource.entries.filter { it != MigrationSource.YNAB4 }.forEach { source ->
            assertFailsWith<IllegalArgumentException> { requireMigrationColumns(listOf("Milk"), source) }
        }
        assertFailsWith<IllegalArgumentException> { requireMigrationColumns(listOf("Date", "Amount"), MigrationSource.YNAB) }
        assertFails { Ynab4Importer.requireZipArchive("Milk".encodeToByteArray()) }
    }
}
