package app.tandemforactual.ui.core.platform

import androidx.compose.runtime.Composable

internal const val MAX_STATEMENT_IMPORT_CHARS = 10_000_000
internal const val MAX_STATEMENT_IMPORT_BYTES = 10_000_000
internal const val MAX_BINARY_FILE_BYTES = 200_000_000
private const val BITS_PER_BYTE = 8
private const val BOM_HIGH_BYTE = 0xFE
private const val BOM_LOW_BYTE = 0xFF
private const val SNIFFED_BYTES = 4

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
                    val value = byte.toInt() and 0xFF
                    append(windows1252[value] ?: value.toChar())
                }
            }
        }

/** Text saved as UTF-16, as spreadsheet apps' “Unicode text” exports are, told apart by its byte-order mark or its zero bytes. */
private fun decodeUtf16(bytes: ByteArray): String? {
    if (bytes.size < 2) return null
    val first = bytes[0].toInt() and 0xFF
    val second = bytes[1].toInt() and 0xFF
    val bigEndian = utf16BigEndian(bytes, first, second) ?: return null
    val start = if (first + second == BOM_HIGH_BYTE + BOM_LOW_BYTE) 2 else 0
    val units = (bytes.size - start) / 2
    return CharArray(units) { index ->
        val high = bytes[start + index * 2].toInt() and 0xFF
        val low = bytes[start + index * 2 + 1].toInt() and 0xFF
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

/** Picks a file; a [binary] pick keeps the raw bytes, up to [MAX_BINARY_FILE_BYTES], instead of decoding text. */
@Composable
internal expect fun rememberStatementFilePicker(
    binary: Boolean = false,
    onPicked: (PickedStatementFile) -> Unit,
): () -> Unit
