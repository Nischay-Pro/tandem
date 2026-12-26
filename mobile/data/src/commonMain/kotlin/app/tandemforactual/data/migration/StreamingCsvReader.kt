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
        val state = RowReadState(first)
        while (!state.done) {
            if (state.index >= state.line.length) {
                advanceLine(state)
            } else {
                consumeChar(state)
            }
        }
        return state.fields
    }

    private fun advanceLine(state: RowReadState) {
        state.fields += state.field.toString()
        if (!state.inQuotes) {
            state.done = true
            return
        }
        val continuation = readPhysicalLine()
        if (continuation == null) {
            state.done = true
            return
        }
        state.fields.removeAt(state.fields.lastIndex)
        require(continuation.length <= maxRecordChars - state.totalChars) {
            "CSV record exceeds $maxRecordChars characters (possible unclosed quote)"
        }
        state.totalChars += continuation.length + 1
        state.field.append('\n')
        state.line = continuation
        state.index = 0
    }

    private fun consumeChar(state: RowReadState) {
        val ch = state.line[state.index]
        if (state.inQuotes) {
            if (ch == '"') {
                if (state.index + 1 < state.line.length && state.line[state.index + 1] == '"') {
                    state.field.append('"')
                    state.index += 2
                    return
                }
                state.inQuotes = false
            } else {
                state.field.append(ch)
            }
        } else {
            when (ch) {
                '"' -> {
                    if (state.field.isEmpty()) state.inQuotes = true else state.field.append(ch)
                }

                delimiter -> {
                    require(state.fields.size + 1 < maxFields) { "CSV record exceeds $maxFields fields" }
                    state.fields += state.field.toString()
                    state.field.setLength(0)
                }

                else -> {
                    state.field.append(ch)
                }
            }
        }
        state.index++
    }

    private class RowReadState(
        var line: String,
    ) {
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var index = 0
        var totalChars = line.length
        var done = false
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
            if (cursor >= end) {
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
