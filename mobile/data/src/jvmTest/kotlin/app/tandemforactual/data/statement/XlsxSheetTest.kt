package app.tandemforactual.data.statement

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val NS = """xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main""""

/** The cases of Actual's `xlsx2csv.test.ts`, on workbooks made here, and files that must be refused. */
class XlsxSheetTest {
    private fun zip(entries: Map<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { out ->
            entries.forEach { (name, text) ->
                out.putNextEntry(ZipEntry(name))
                out.write(text.encodeToByteArray())
            }
        }
        return bytes.toByteArray()
    }

    private fun parts(
        sheet: String,
        strings: List<String> = emptyList(),
        formats: String = "",
        styles: String = """<xf numFmtId="0"/>""",
        workbookPr: String = "",
        target: String = "worksheets/sheet1.xml",
    ) = mapOf(
        "xl/workbook.xml" to
            """<workbook $NS xmlns:r="r">$workbookPr<sheets><sheet name="A" sheetId="1" r:id="rId1"/></sheets></workbook>""",
        "xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1" Target="$target"/></Relationships>""",
        "xl/worksheets/sheet1.xml" to "<worksheet $NS><sheetData>$sheet</sheetData></worksheet>",
        "xl/sharedStrings.xml" to "<sst $NS>${strings.joinToString("") { "<si>$it</si>" }}</sst>",
        "xl/styles.xml" to "<styleSheet $NS><numFmts>$formats</numFmts><cellXfs>$styles</cellXfs></styleSheet>",
    )

    private fun csv(
        entries: Map<String, String>,
        maxChars: Int = 10_000,
    ) = XlsxSheet.toCsv(zip(entries), maxChars)

    private fun problem(
        bytes: ByteArray,
        maxChars: Int = 10_000,
    ) = assertFailsWith<XlsxException> { XlsxSheet.toCsv(bytes, maxChars) }.problem

    private fun row(cells: String) = "<row>$cells</row>"

    private fun number(
        value: String,
        style: Int = 0,
    ) = """<c s="$style"><v>$value</v></c>"""

    @Test
    fun readsEveryCellType() {
        val sheet =
            """<row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c>""" +
                """<c r="C1" t="inlineStr"><is><t>inline</t></is></c></row>""" +
                """<row r="2"><c r="A2" t="b"><v>1</v></c><c r="B2" t="str"><f>A1</f><v>formula</v></c>""" +
                """<c r="C2" t="e"><v>#N/A</v></c></row>""" +
                """<row r="3"><c r="A3"><v>0.30000000000000004</v></c><c r="B3" t="d"><v>2026-01-05T00:00:00</v></c>""" +
                """<c r="C3" t="s"/></row>"""
        assertEquals(
            listOf(""""Payee, Inc",Rich text,inline""", "TRUE,formula,#N/A", "0.3,2026-01-05,", "").joinToString("\n"),
            csv(parts(sheet, strings = listOf("<t>Payee, Inc</t>", "<r><t>Rich </t></r><r><t>text</t></r>"))),
        )
    }

    @Test
    fun keepsTheColumnsOfMissingCellsAndLeavesEmptyRowsOut() {
        val sheet =
            """<row r="3"><c r="A3"><v>2</v></c><c r="C3"><v>3</v></c></row>""" +
                """<row r="1"><c r="B1"><v>1</v></c></row><row r="2"><c r="A2"/><c r="B2" t="b"><v>x</v></c></row>""" +
                """<row r="0"><c r="A1"><v>9</v></c></row><row><c><v>4</v></c><c r="7"><v>5</v></c><c t="s"><v>9</v></c></row>"""
        assertEquals(listOf(",1", "2,,3", "4,", "").joinToString("\n"), csv(parts(sheet)))
    }

    @Test
    fun turnsDateCellsIntoDatesInBothDateSystems() {
        val formats =
            """<numFmt numFmtId="164" formatCode="dd/mm/yyyy"/><numFmt numFmtId="165" formatCode="#,##0.00\ _D_M"/>""" +
                """<numFmt numFmtId="166" formatCode="[Red]0 &quot;days&quot;"/><numFmt formatCode="d"/>"""
        val styles = listOf(0, 14, 164, 165, 166, 31).joinToString("") { """<xf numFmtId="$it"/>""" } + "<xf/>"
        val sheet = row(number("46027", 1) + number("46027.75", 2) + number("1234.5", 3) + number("5", 4) + number("46027", 5))
        val options = parts(sheet, formats = formats, styles = styles)
        assertEquals("2026-01-05,2026-01-05,1234.5,5,2026-01-05\n", csv(options))
        val later = parts(sheet, formats = formats, styles = styles, workbookPr = """<workbookPr date1904="true"/>""")
        assertEquals("2030-01-06,2030-01-06,1234.5,5,2030-01-06\n", csv(later))
    }

    @Test
    fun writesNumbersAsASpreadsheetShowsThem() {
        val written =
            mapOf(
                "-29.99" to "-29.99",
                "2500" to "2500",
                "1.0E7" to "10000000",
                "1E-7" to "0.0000001",
                "-0.30000000000000004" to "-0.3",
                "99.999999999999999" to "100",
                "0.12345678901234567" to "0.123456789012346",
                "1234567890123456789" to "1234567890123460000",
                "9999999999999999" to "10000000000000000",
                "0.0" to "0",
                "abc" to "abc",
                "" to "",
            )
        written.forEach { (value, expected) ->
            assertEquals("x,$expected\n", csv(parts(row("""<c t="str"><v>x</v></c>""" + number(value)))), value)
        }
    }

    @Test
    fun readsTheActiveSheetOrElseTheFirst() {
        fun book(tab: String) =
            parts("") +
                mapOf(
                    "xl/workbook.xml" to
                        """<workbook $NS><bookViews><workbookView $tab/></bookViews>""" +
                        """<sheets><sheet r:id="rId1"/><sheet r:id="rId2"/></sheets></workbook>""",
                    "xl/_rels/workbook.xml.rels" to
                        """<Relationships><Relationship Id="rId1" Target="/xl/worksheets/sheet1.xml"/>""" +
                        """<Relationship Id="rId2" Target="../xl/./worksheets/sheet2.xml"/></Relationships>""",
                    "xl/worksheets/sheet1.xml" to "<worksheet><sheetData>${row(number("1"))}</sheetData></worksheet>",
                    "xl/worksheets/sheet2.xml" to "<worksheet><sheetData>${row(number("2"))}</sheetData></worksheet>",
                )
        assertEquals("2\n", csv(book("""activeTab="1"""")))
        assertEquals("1\n", csv(book("""activeTab="7"""")))
        assertEquals("1\n", csv(book("")))
    }

    @Test
    fun acceptsRelativeSheetPaths() {
        assertEquals("1\n", csv(parts(row(number("1")), target = "./worksheets/sheet1.xml")))
    }

    @Test
    fun refusesWhatHasNoSheetToRead() {
        assertEquals(XlsxProblem.NO_CELLS, problem(zip(parts(row(number("1")), target = "chartsheets/sheet1.xml"))))
        assertEquals(XlsxProblem.NO_CELLS, problem(zip(parts(""))))
        assertEquals(XlsxProblem.NO_CELLS, problem(zip(parts("") - "xl/_rels/workbook.xml.rels")))
        assertEquals(
            XlsxProblem.NO_CELLS,
            problem(zip(parts("") + ("xl/_rels/workbook.xml.rels" to """<Relationships><Relationship Id="rId1"/></Relationships>"""))),
        )
        assertEquals(XlsxProblem.NOT_A_WORKBOOK, problem(zip(mapOf("notes.txt" to "hello"))))
        assertEquals(XlsxProblem.NOT_A_WORKBOOK, problem(zip(parts("") + ("xl/workbook.xml" to "<other/>"))))
    }

    @Test
    fun tellsOldAndPasswordProtectedFilesApart() {
        val compound = byteArrayOf(-48, -49, 17, -32, -95, -79, 26, -31, 0, 0)
        assertEquals(true, XlsxSheet.isSpreadsheet(compound))
        assertEquals(XlsxProblem.OLD_OR_PROTECTED, problem(compound))
        assertEquals(false, XlsxSheet.isSpreadsheet("Date,Amount".encodeToByteArray()))
        assertEquals(false, XlsxSheet.isSpreadsheet(byteArrayOf(0x50)))
    }

    @Test
    fun refusesDamagedFiles() {
        val whole = zip(parts(row(number("1"))))
        assertEquals(true, XlsxSheet.isSpreadsheet(whole))
        assertEquals(XlsxProblem.DAMAGED, problem(whole.copyOf(whole.size / 2)))
        assertEquals(XlsxProblem.DAMAGED, problem(zip(parts(row(number("1")) + "<row>"))))
        assertEquals(XlsxProblem.DAMAGED, problem(zip(parts("") + ("xl/workbook.xml" to "<!DOCTYPE x><workbook/>"))))
        assertEquals(XlsxProblem.DAMAGED, problem(zip(parts(row("""<c r="ZZZZZZZZ1"><v>1</v></c>""")))))
        listOf("x", "1e300", "2999999").forEach { date ->
            assertEquals(XlsxProblem.DAMAGED, problem(zip(parts(row(number(date, 0)), styles = """<xf numFmtId="14"/>"""))), date)
        }
    }

    @Test
    fun refusesFilesThatUnpackToTooMuch() {
        val padded = parts(row(number("1"))) + ("xl/media/image.bin" to "0".repeat(2 shl 20))
        assertEquals(XlsxProblem.TOO_LARGE, problem(zip(padded)))
        val many = parts(row(number("1"))) + (0..2_000).associate { "extra/$it" to "" }
        assertEquals(XlsxProblem.TOO_LARGE, problem(zip(many)))
        val repeated = parts(row("""<c t="s"><v>0</v></c>""".repeat(20)), strings = listOf("<t>${"a".repeat(1_000)}</t>"))
        assertEquals(XlsxProblem.TOO_LARGE, problem(zip(repeated)))
        val tall = parts(row(number("1234567")).repeat(2))
        assertEquals(XlsxProblem.TOO_LARGE, problem(zip(tall), maxChars = 10))
    }

    @Test
    fun aRowWrittenTwiceKeepsItsLastCells() {
        val sheet = """<row r="1"><c><v>1</v></c></row><row r="1"><c><v>2</v></c></row>"""
        assertEquals("2\n", csv(parts(sheet), maxChars = 2))
    }

    @Test
    fun readsASheetOfManyRows() {
        val sheet = (1..20_000).joinToString("") { row("""<c t="s"><v>0</v></c>""" + number("46027", 1) + number("-$it.5")) }
        val options = parts(sheet, strings = listOf("<t>Shop</t>"), styles = """<xf/><xf numFmtId="14"/>""")
        val lines = csv(options, maxChars = 10_000_000).lines()
        assertEquals("Shop,2026-01-05,-20000.5", lines[19_999])
    }
}
