package app.tandemforactual.data.statement

private const val MAX_COLUMNS = 16_384
private const val LETTERS = 26
private const val ISO_DATE_LENGTH = 10
private const val CSV_SPECIAL = ",\"\n\r"

/** A string's own text, or that of its text and rich text parts. */
internal fun cellText(node: XmlNode): String =
    node.text.ifEmpty { node.children.filter { it.name == "t" || it.name == "r" }.joinToString("", transform = ::cellText) }

/** Whether each cell style shows a date. */
internal fun xlsxDateStyles(xml: String): List<Boolean> {
    val custom = mutableMapOf<Int, String>()
    forEachXmlElement(xml, "styleSheet", "numFmts", "numFmt") {
        val id = it.attributes["numFmtId"]?.toIntOrNull()
        if (id != null) custom[id] = it.attributes["formatCode"].orEmpty()
    }
    val styles = mutableListOf<Boolean>()
    forEachXmlElement(xml, "styleSheet", "cellXfs", "xf") {
        val id = it.attributes["numFmtId"]?.toIntOrNull() ?: 0
        styles += custom[id]?.let(::isDateFormatCode) ?: isBuiltinDateFormat(id)
    }
    return styles
}

/** Reads a cell as the text a spreadsheet would save for it in CSV. */
internal class Cells(
    private val strings: List<String>,
    private val dateStyles: List<Boolean>,
    private val date1904: Boolean,
) {
    fun value(cell: XmlNode): String {
        val raw = cell.first("v")?.let(::cellText).orEmpty()
        return when (cell.attributes["t"]) {
            "s" -> raw.toIntOrNull()?.let(strings::getOrNull).orEmpty()
            "inlineStr" -> cell.first("is")?.let(::cellText).orEmpty()
            "b" -> booleanText(raw)
            "d" -> raw.take(ISO_DATE_LENGTH)
            "str", "e" -> raw
            else -> number(raw, cell.attributes["s"]?.toIntOrNull() ?: 0)
        }
    }

    private fun booleanText(raw: String): String =
        when (raw) {
            "1" -> "TRUE"
            "0" -> "FALSE"
            else -> ""
        }

    private fun number(
        raw: String,
        style: Int,
    ): String =
        when {
            raw.isEmpty() -> ""
            dateStyles.getOrNull(style) == true -> serialDate(raw, date1904)
            else -> spreadsheetNumber(raw)
        }
}

internal fun sheetCsv(
    xml: String,
    cells: Cells,
    maxChars: Int,
): String {
    val rows = mutableMapOf<Int, String>()
    var chars = 0L
    var count = 0
    forEachXmlElement(xml, "worksheet", "sheetData", "row") { row ->
        val index = row.attributes["r"]?.let { (it.toIntOrNull() ?: 0) - 1 } ?: count
        if (index < 0) return@forEachXmlElement
        count = maxOf(count, index + 1)
        val line = line(row, cells, maxChars)
        chars += (line?.length ?: 0) - (rows.remove(index)?.length ?: 0)
        if (chars > maxChars) fail(XlsxProblem.TOO_LARGE)
        if (line != null) rows[index] = line
    }
    if (rows.isEmpty()) fail(XlsxProblem.NO_CELLS)
    return rows.keys.sorted().joinToString("") { rows.getValue(it) }
}

/** One worksheet row as a CSV line, each cell at its own column, or null when it has no value. */
private fun line(
    row: XmlNode,
    cells: Cells,
    maxChars: Int,
): String? {
    val values = mutableMapOf<Int, String>()
    var width = 0
    row.all("c").forEach { cell ->
        val column = cell.attributes["r"]?.let(::columnIndex) ?: width
        if (column >= MAX_COLUMNS) fail(XlsxProblem.DAMAGED)
        if (column >= 0) {
            width = maxOf(width, column + 1)
            values[column] = cells.value(cell)
        }
    }
    if (values.values.all(String::isEmpty)) return null
    val line = StringBuilder()
    for (column in 0 until width) {
        if (column > 0) line.append(',')
        line.append(quoted(values[column].orEmpty()))
        // Many cells may repeat one long shared string.
        if (line.length > maxChars) fail(XlsxProblem.TOO_LARGE)
    }
    return line.append('\n').toString()
}

private fun quoted(value: String): String = if (value.any { it in CSV_SPECIAL }) "\"" + value.replace("\"", "\"\"") + "\"" else value

/** “C7” is column 2; -1 when the reference names no column, which leaves the cell out. */
private fun columnIndex(reference: String): Int {
    var index = 0
    for (letter in reference) {
        val value = letter.uppercaseChar() - 'A' + 1
        if (value !in 1..LETTERS || index > MAX_COLUMNS) break
        index = index * LETTERS + value
    }
    return index - 1
}
