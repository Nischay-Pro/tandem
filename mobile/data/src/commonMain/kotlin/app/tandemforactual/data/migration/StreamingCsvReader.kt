package app.tandemforactual.data.migration

/**
 * Memory-flat RFC-4180 CSV reader that pulls one physical line at a time from [nextLine].
 * Strips a leading UTF-8 BOM, supports escaped quotes (`""`), embedded delimiters, and multiline quoted fields.
 * Bounds both single lines and multiline quoted fields at [maxRecordChars], and field count at [maxFields].
 * Never truncates valid values and never drops `$0` rows.
 */
class StreamingCsvReader(
    private val nextLine: () -> String?,
    private val delimiter: Char = ',',
    private val maxRecordChars: Int = DEFAULT_MAX_RECORD_CHARS,
    private val maxFields: Int = DEFAULT_MAX_FIELDS,
) {
    private var strippedBom = false

    /** Reads the next logical CSV record, or null at EOF. */
    fun readRow(): List<String>? {
        val first = readPhysicalLine() ?: return null
        require(first.length <= maxRecordChars) { "CSV record exceeds $maxRecordChars characters" }
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var line = first
        var index = 0
        var totalChars = first.length
        while (true) {
            if (index >= line.length) {
                if (!inQuotes) {
                    fields += field.toString()
                    return fields
                }
                val continuation = readPhysicalLine() ?: return (fields + field.toString())
                require(continuation.length <= maxRecordChars - totalChars) {
                    "CSV record exceeds $maxRecordChars characters (possible unclosed quote)"
                }
                totalChars += continuation.length + 1
                field.append('\n')
                line = continuation
                index = 0
                continue
            }
            val ch = line[index]
            if (inQuotes) {
                if (ch == '"') {
                    if (index + 1 < line.length && line[index + 1] == '"') {
                        field.append('"')
                        index += 2
                        continue
                    }
                    inQuotes = false
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> {
                        if (field.isEmpty()) inQuotes = true else field.append(ch)
                    }

                    delimiter -> {
                        require(fields.size + 1 < maxFields) { "CSV record exceeds $maxFields fields" }
                        fields += field.toString()
                        field.setLength(0)
                    }

                    else -> {
                        field.append(ch)
                    }
                }
            }
            index++
        }
    }

    /** Streams every non-blank record to [onRow], keeping only one row in memory at a time. */
    fun forEachRow(onRow: (List<String>) -> Unit) {
        while (true) {
            val row = readRow() ?: return
            if (row.any { it.isNotBlank() }) onRow(row)
        }
    }

    private fun readPhysicalLine(): String? {
        val raw = nextLine() ?: return null
        val withoutCr = raw.removeSuffix("\r")
        if (!strippedBom) {
            strippedBom = true
            return withoutCr.removePrefix("\uFEFF")
        }
        return withoutCr
    }

    companion object {
        const val DEFAULT_MAX_RECORD_CHARS = 64 * 1024
        const val DEFAULT_MAX_FIELDS = 256
    }
}

/** Convenience factory that streams lines via index scanning without eagerly splitting the full string. */
fun streamingCsvReaderOf(
    text: String,
    delimiter: Char = ',',
    maxRecordChars: Int = StreamingCsvReader.DEFAULT_MAX_RECORD_CHARS,
    maxFields: Int = StreamingCsvReader.DEFAULT_MAX_FIELDS,
): StreamingCsvReader {
    val end = if (text.endsWith('\n')) text.length - 1 else text.length
    var cursor = 0
    return StreamingCsvReader(
        nextLine = {
            if (cursor >= end && text.isEmpty()) {
                null
            } else if (cursor > end) {
                null
            } else if (cursor == end) {
                cursor = end + 1
                null
            } else {
                val nl = text.indexOf('\n', cursor)
                val lineEnd = if (nl in cursor until end) nl else end
                val line = text.substring(cursor, lineEnd)
                cursor = lineEnd + 1
                line
            }
        },
        delimiter = delimiter,
        maxRecordChars = maxRecordChars,
        maxFields = maxFields,
    )
}
