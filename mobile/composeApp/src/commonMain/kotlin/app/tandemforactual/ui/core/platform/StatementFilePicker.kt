package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable
import app.tandemforactual.data.statement.XlsxException
import app.tandemforactual.data.statement.XlsxProblem
import app.tandemforactual.data.statement.XlsxSheet
import app.tandemforactual.ui.core.BYTE_MASK
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_CHARS
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_damaged
import app.tandemforactual.ui.generated.resources.accounts_import_empty
import app.tandemforactual.ui.generated.resources.accounts_import_not_workbook
import app.tandemforactual.ui.generated.resources.accounts_import_old_excel
import app.tandemforactual.ui.generated.resources.accounts_import_too_large

private const val BITS_PER_BYTE = 8
private const val BOM_HIGH_BYTE = 0xFE
private const val BOM_LOW_BYTE = 0xFF
private const val SNIFFED_BYTES = 4

/** A statement file as the import reads it: text as it is, and an Excel sheet as comma separated text. */
internal fun pickedStatement(
    name: String,
    bytes: ByteArray,
): PickedStatementFile {
    if (!XlsxSheet.isSpreadsheet(bytes)) return PickedStatementFile(name, decodeStatementBytes(bytes))
    return try {
        PickedStatementFile(name, XlsxSheet.toCsv(bytes, MAX_STATEMENT_IMPORT_CHARS), spreadsheet = true)
    } catch (error: XlsxException) {
        val message =
            when (error.problem) {
                XlsxProblem.OLD_OR_PROTECTED -> Res.string.accounts_import_old_excel
                XlsxProblem.NOT_A_WORKBOOK -> Res.string.accounts_import_not_workbook
                XlsxProblem.DAMAGED -> Res.string.accounts_import_damaged
                XlsxProblem.TOO_LARGE -> Res.string.accounts_import_too_large
                XlsxProblem.NO_CELLS -> Res.string.accounts_import_empty
            }
        PickedStatementFile(name, null, uiText(message))
    }
}

internal fun decodeStatementBytes(bytes: ByteArray): String =
    decodeUtf16(bytes) ?: runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }
        .getOrElse {
            val windows1252 =
                mapOf(
                    0x80 to '€',
                    0x82 to '‚',
                    0x83 to 'ƒ',
                    0x84 to '„',
                    0x85 to '…',
                    0x86 to '†',
                    0x87 to '‡',
                    0x88 to 'ˆ',
                    0x89 to '‰',
                    0x8A to 'Š',
                    0x8B to '‹',
                    0x8C to 'Œ',
                    0x8E to 'Ž',
                    0x91 to '‘',
                    0x92 to '’',
                    0x93 to '“',
                    0x94 to '”',
                    0x95 to '•',
                    0x96 to '–',
                    0x97 to '—',
                    0x98 to '˜',
                    0x99 to '™',
                    0x9A to 'š',
                    0x9B to '›',
                    0x9C to 'œ',
                    0x9E to 'ž',
                    0x9F to 'Ÿ',
                )
            buildString(bytes.size) {
                bytes.forEach { byte ->
                    val value = byte.toInt() and BYTE_MASK
                    append(windows1252[value] ?: value.toChar())
                }
            }
        }

/** Text saved as UTF-16, as spreadsheet apps' “Unicode text” exports are, told apart by its byte-order mark or its zero bytes. */
private fun decodeUtf16(bytes: ByteArray): String? {
    if (bytes.size < 2) return null
    val first = bytes[0].toInt() and BYTE_MASK
    val second = bytes[1].toInt() and BYTE_MASK
    val bigEndian = utf16BigEndian(bytes, first, second) ?: return null
    val start = if (first + second == BOM_HIGH_BYTE + BOM_LOW_BYTE) 2 else 0
    val units = (bytes.size - start) / 2
    return CharArray(units) { index ->
        val high = bytes[start + index * 2].toInt() and BYTE_MASK
        val low = bytes[start + index * 2 + 1].toInt() and BYTE_MASK
        (if (bigEndian) (high shl BITS_PER_BYTE) or low else (low shl BITS_PER_BYTE) or high).toChar()
    }.concatToString()
}

private fun utf16BigEndian(
    bytes: ByteArray,
    first: Int,
    second: Int,
): Boolean? =
    when {
        first == BOM_HIGH_BYTE && second == BOM_LOW_BYTE -> true
        first == BOM_LOW_BYTE && second == BOM_HIGH_BYTE -> false
        bytes.size >= SNIFFED_BYTES && first != 0 && second == 0 && bytes[SNIFFED_BYTES - 1].toInt() == 0 -> false
        bytes.size >= SNIFFED_BYTES && first == 0 && second != 0 && bytes[2].toInt() == 0 -> true
        else -> null
    }

/** Picks a statement file and decodes its text. */
@Composable
internal expect fun rememberStatementFilePicker(onPicked: (PickedStatementFile) -> Unit): () -> Unit
