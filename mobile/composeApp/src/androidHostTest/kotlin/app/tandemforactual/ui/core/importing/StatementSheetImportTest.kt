package app.tandemforactual.ui.core.importing

import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.platform.pickedStatement
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_damaged
import app.tandemforactual.ui.generated.resources.accounts_import_not_workbook
import app.tandemforactual.ui.generated.resources.accounts_import_old_excel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StatementSheetImportTest {
    private fun workbook(vararg rows: List<Any>): ByteArray {
        val sheet =
            rows.joinToString("") { row ->
                row.joinToString("", "<row>", "</row>") { value ->
                    when (value) {
                        is Int -> """<c s="1"><v>$value</v></c>"""
                        is Double -> "<c><v>$value</v></c>"
                        else -> """<c t="inlineStr"><is><t>$value</t></is></c>"""
                    }
                }
            }
        val parts =
            mapOf(
                "xl/workbook.xml" to """<workbook><sheets><sheet id="rId1"/></sheets></workbook>""",
                "xl/_rels/workbook.xml.rels" to
                    """<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""",
                "xl/styles.xml" to """<styleSheet><cellXfs><xf/><xf numFmtId="14"/></cellXfs></styleSheet>""",
                "xl/worksheets/sheet1.xml" to "<worksheet><sheetData>$sheet</sheetData></worksheet>",
            )
        return ZipArchive.write(parts.mapValues { it.value.encodeToByteArray() })
    }

    private fun parse(
        file: PickedStatementFile,
        numberFormat: String? = null,
    ) = parseStatementImport(file.name, checkNotNull(file.contents), numberFormat = numberFormat, spreadsheet = file.spreadsheet)

    @Test
    fun aSheetGoesThroughTheCsvImport() {
        val file =
            pickedStatement(
                "march.xlsx",
                workbook(
                    listOf("Date", "Payee", "Notes", "Amount"),
                    listOf(46027, "Fast Internet", "a; b; c; d; e", -29.99),
                    listOf(46029, "&lt;OFX&gt;", "x", 2500.0),
                ),
            )

        assertEquals(StatementFormat.DELIMITED, detectStatementFormat(file.contents!!, file.name, file.spreadsheet))
        assertEquals(listOf("Date", "Payee", "Notes", "Amount"), inspectStatementCsv(file.contents, true).columns.map { it.name })
        assertEquals(
            listOf(Triple("2026-01-05", -2_999L, "Fast Internet"), Triple("2026-01-07", 250_000L, "<OFX>")),
            parse(file).transactions.map { Triple(it.date, it.amountMinor, it.payeeName) },
        )
    }

    @Test
    fun numberCellsKeepTheirValueWhateverTheBudgetsNumberFormat() {
        val file =
            pickedStatement(
                "a.xlsx",
                workbook(
                    listOf("Date", "Payee", "Amount"),
                    listOf(46027, "Fuel", -1.005001),
                    listOf(46027, "Rounded", 1.2350000001),
                    listOf(46027, "Rounded debit", -1.2350000001),
                    listOf(46027, "Rate", 13.756),
                    listOf(46027, "Tax", -13.7549),
                    listOf(46027, "Text", "1.234,56"),
                    listOf(46027, "Thousands", 1.234),
                ),
            )
        val result = parse(file, DOT_COMMA_NUMBER_FORMAT)

        // Four decimals and more round as Actual rounds them; three could mean thousands, so the row is left out.
        assertEquals(listOf(-101L, 124L, -124L, -1_375L, 123_456L), result.transactions.map { it.amountMinor })
        assertEquals(2, result.skippedRows)
    }

    private fun refusal(bytes: ByteArray): PickedStatementFile = pickedStatement("a.xlsx", bytes).also { assertNull(it.contents) }

    @Test
    fun saysWhyAFileCannotBeOpened() {
        val old = intArrayOf(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1).map(Int::toByte).toByteArray()
        assertEquals(uiText(Res.string.accounts_import_old_excel), refusal(old).errorMessage)
        val other = ZipArchive.write(mapOf("content.xml" to "<a/>".encodeToByteArray()))
        assertEquals(uiText(Res.string.accounts_import_not_workbook), refusal(other).errorMessage)
        val whole = workbook(listOf("Date"))
        assertEquals(uiText(Res.string.accounts_import_damaged), refusal(whole.copyOf(whole.size - 30)).errorMessage)
    }
}
