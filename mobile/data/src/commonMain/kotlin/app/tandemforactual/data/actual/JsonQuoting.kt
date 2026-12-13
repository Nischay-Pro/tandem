package app.tandemforactual.data.actual

/** `JSON.stringify` of a string: quoted, with control characters and lone surrogates escaped. */
internal fun quoteJson(text: String): String {
    val out = StringBuilder(text.length + 2).append('"')
    for ((i, c) in text.withIndex()) {
        val escape = jsonEscapes[c]
        when {
            escape != null -> out.append(escape)
            c < ' ' || isLoneHighSurrogate(text, i) || isLoneLowSurrogate(text, i) -> out.append(unicodeEscape(c))
            else -> out.append(c)
        }
    }
    return out.append('"').toString()
}

private val jsonEscapes =
    mapOf('"' to "\\\"", '\\' to "\\\\", '\b' to "\\b", '\u000C' to "\\f", '\n' to "\\n", '\r' to "\\r", '\t' to "\\t")

private fun isLoneHighSurrogate(
    text: String,
    i: Int,
): Boolean = text[i].isHighSurrogate() && (i + 1 >= text.length || !text[i + 1].isLowSurrogate())

private fun isLoneLowSurrogate(
    text: String,
    i: Int,
): Boolean = text[i].isLowSurrogate() && (i == 0 || !text[i - 1].isHighSurrogate())

private fun unicodeEscape(c: Char): String = "\\u" + c.code.toString(HEX_RADIX).padStart(UNICODE_ESCAPE_DIGITS, '0')

private const val HEX_RADIX = 16
private const val UNICODE_ESCAPE_DIGITS = 4
