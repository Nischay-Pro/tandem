package app.tandemforactual.data.statement

import app.tandemforactual.data.actual.ZipFormatException
import app.tandemforactual.data.actual.ZipTooLargeException
import app.tandemforactual.data.actual.ZipUnpacker
import kotlinx.io.Buffer
import kotlinx.io.buffered
import kotlinx.io.readByteArray

/** Why a spreadsheet file can't be imported. */
enum class XlsxProblem { OLD_OR_PROTECTED, NOT_A_WORKBOOK, DAMAGED, TOO_LARGE, NO_CELLS }

class XlsxException(
    val problem: XlsxProblem,
) : IllegalArgumentException(problem.name)

internal fun fail(problem: XlsxProblem): Nothing = throw XlsxException(problem)

/**
 * Turns the worksheet Actual would import from an `.xlsx` file, the active one, into CSV text, as its `xlsx2csv` does,
 * so the CSV import reads it. The file is not trusted: how many entries it has and how far they unpack are limited, its
 * XML may not declare a document type, nothing is written to disk and entry names are only compared.
 */
object XlsxSheet {
    private const val MAX_ENTRIES = 2_000
    private const val MAX_UNPACKED_BYTES = 32L shl 20
    private const val SMALL_UNPACKED_BYTES = 1L shl 20
    private const val MAX_RATIO = 200L
    private const val WORKBOOK = "xl/workbook.xml"
    private const val RELATIONS = "xl/_rels/workbook.xml.rels"
    private const val STRINGS = "xl/sharedStrings.xml"
    private const val STYLES = "xl/styles.xml"

    /** A zip, which every `.xlsx` file is, or the old compound file that `.xls` and password-protected files are. */
    fun isSpreadsheet(bytes: ByteArray): Boolean = startsWith(bytes, zipMagic) || startsWith(bytes, compoundMagic)

    private val zipMagic = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val compoundMagic = intArrayOf(0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1).map(Int::toByte).toByteArray()

    private fun startsWith(
        bytes: ByteArray,
        magic: ByteArray,
    ): Boolean = bytes.size >= magic.size && magic.indices.all { bytes[it] == magic[it] }

    /** The sheet as CSV, comma separated, without its empty rows; [maxChars] bounds the text. */
    fun toCsv(
        bytes: ByteArray,
        maxChars: Int,
    ): String {
        if (startsWith(bytes, compoundMagic)) fail(XlsxProblem.OLD_OR_PROTECTED)
        return try {
            convert(bytes, maxChars)
        } catch (_: ZipTooLargeException) {
            fail(XlsxProblem.TOO_LARGE)
        } catch (_: ZipFormatException) {
            fail(XlsxProblem.DAMAGED)
        } catch (_: XmlFormatException) {
            fail(XlsxProblem.DAMAGED)
        }
    }

    private fun convert(
        bytes: ByteArray,
        maxChars: Int,
    ): String {
        val index = unpack(bytes, setOf(WORKBOOK, RELATIONS))
        val workbook = readWorkbook(index[WORKBOOK] ?: fail(XlsxProblem.NOT_A_WORKBOOK))
        val target = index[RELATIONS]?.let { sheetPath(it, workbook.sheetId) } ?: fail(XlsxProblem.NO_CELLS)
        val parts = unpack(bytes, setOf(target, STRINGS, STYLES)).toMutableMap()
        val strings = mutableListOf<String>()
        parts.remove(STRINGS)?.let { xml -> forEachXmlElement(xml.decodeToString(), "sst", "si") { strings += cellText(it) } }
        val dateStyles = parts.remove(STYLES)?.let { xlsxDateStyles(it.decodeToString()) }.orEmpty()
        val sheet = parts.remove(target) ?: fail(XlsxProblem.NO_CELLS)
        val cells = Cells(strings, dateStyles, workbook.date1904)
        return sheetCsv(sheet.decodeToString(), cells, maxChars)
    }

    private fun unpack(
        bytes: ByteArray,
        wanted: Set<String>,
    ): Map<String, ByteArray> {
        val found = mutableMapOf<String, Buffer>()
        var entries = 0
        val limit = (bytes.size * MAX_RATIO).coerceIn(SMALL_UNPACKED_BYTES, MAX_UNPACKED_BYTES)
        ZipUnpacker.unpack(bytes, 0L, limit, {}, { false }, { ZipUnpacker.BytesSource(bytes).buffered() }) { name ->
            if (++entries > MAX_ENTRIES) fail(XlsxProblem.TOO_LARGE)
            if (name in wanted) Buffer().also { found[name] = it } else null
        }
        return found.mapValues { it.value.readByteArray() }
    }

    private class Workbook(
        val date1904: Boolean,
        val sheetId: String?,
    )

    private fun readWorkbook(xml: ByteArray): Workbook {
        val text = xml.decodeToString()
        var date1904 = false
        var activeTab = 0
        val sheets = mutableListOf<String?>()
        val isWorkbook = forEachXmlElement(text, "workbook", "workbookPr") { date1904 = it.attributes["date1904"] in trueValues }
        if (!isWorkbook) fail(XlsxProblem.NOT_A_WORKBOOK)
        forEachXmlElement(text, "workbook", "bookViews", "workbookView") {
            activeTab = it.attributes["activeTab"]?.toIntOrNull() ?: 0
        }
        forEachXmlElement(text, "workbook", "sheets", "sheet") { sheets += it.attributes["id"] }
        return Workbook(date1904, sheets.getOrNull(activeTab) ?: sheets.firstOrNull())
    }

    private val trueValues = setOf("1", "true")

    /** The archive name of the sheet [id] points to, its target resolved against the `xl` folder. */
    private fun sheetPath(
        relations: ByteArray,
        id: String?,
    ): String? {
        var target: String? = null
        forEachXmlElement(relations.decodeToString(), "Relationships", "Relationship") {
            if (target == null && it.attributes["Id"] == id) target = it.attributes["Target"]
        }
        val path = target ?: return null
        val parts = if (path.startsWith('/')) mutableListOf() else mutableListOf("xl")
        path.split('/').forEach { part ->
            when (part) {
                ".." -> {
                    parts.removeLastOrNull()
                }

                "", "." -> {}

                else -> {
                    parts += part
                }
            }
        }
        return parts.joinToString("/")
    }
}
