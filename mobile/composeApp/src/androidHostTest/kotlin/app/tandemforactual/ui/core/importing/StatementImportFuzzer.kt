package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.APOSTROPHE_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.BYTE_MASK
import app.tandemforactual.ui.core.COMMA_DOT_IN_NUMBER_FORMAT
import app.tandemforactual.ui.core.COMMA_DOT_NUMBER_FORMAT
import app.tandemforactual.ui.core.DOT_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.MAX_CURRENCY_FRACTION_DIGITS
import app.tandemforactual.ui.core.SPACE_COMMA_NUMBER_FORMAT
import app.tandemforactual.ui.core.platform.decodeStatementBytes

private val numberFormats =
    listOf(
        COMMA_DOT_NUMBER_FORMAT,
        DOT_COMMA_NUMBER_FORMAT,
        SPACE_COMMA_NUMBER_FORMAT,
        APOSTROPHE_DOT_NUMBER_FORMAT,
        COMMA_DOT_IN_NUMBER_FORMAT,
    )

/**
 * Reads a statement file's bytes as the import sheet does, with the date order, decimals and number format the first
 * byte picks, and checks that reading the same file twice gives the same rows.
 */
object StatementImportFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        if (data.isEmpty()) return
        val options = data[0].toInt() and BYTE_MASK
        val contents = decodeStatementBytes(data.copyOfRange(1, data.size))
        val order = if (options and 1 == 0) StatementDateOrder.MONTH_DAY_YEAR else StatementDateOrder.DAY_MONTH_YEAR
        val fractionDigits = (options shr 1) % (MAX_CURRENCY_FRACTION_DIGITS + 2)
        val numberFormat = numberFormats.getOrNull(options shr 5)
        readable { detectStatementFormat(contents) }
        val suggested = readable { inspectStatementCsv(contents) }?.suggestedMapping
        listOf(null, suggested).distinct().forEach { mapping ->
            val first = readable { parseStatementImport("statement", contents, order, fractionDigits, numberFormat, mapping) }
            val second = readable { parseStatementImport("statement", contents, order, fractionDigits, numberFormat, mapping) }
            check(first?.transactions == second?.transactions) { "Reading the same statement twice gave different rows" }
        }
    }
}

private inline fun <T> readable(read: () -> T): T? =
    try {
        read()
    } catch (e: StatementImportParseException) {
        null
    }
