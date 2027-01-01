package app.tandemforactual.data.statement

private const val MAX_ENTITY_LENGTH = 12
private const val MAX_CODE_POINT = 0x10FFFF
private const val SUPPLEMENTARY = 0x10000
private const val HIGH_SURROGATE = 0xD800
private const val LOW_SURROGATE = 0xDC00
private const val SURROGATE_BITS = 10
private const val SURROGATE_MASK = 0x3FF
private const val HEX = 16

private val namedEntities = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")

internal fun xmlCheck(
    valid: Boolean,
    problem: () -> String,
) {
    if (!valid) throw XmlFormatException(problem())
}

internal fun unixLineEnds(value: String): String = if ('\r' in value) value.replace("\r\n", "\n").replace('\r', '\n') else value

/** [value] with its entities read: the five built-in ones and character numbers, as there are no others. */
internal fun decodeEntities(value: String): String {
    if ('&' !in value) return value
    val out = StringBuilder(value.length)
    var from = 0
    var start = value.indexOf('&')
    while (start >= 0) {
        out.append(value, from, start)
        val end = value.indexOf(';', start + 1)
        xmlCheck(end > start && end - start <= MAX_ENTITY_LENGTH) { "bad entity" }
        appendEntity(out, value.substring(start + 1, end))
        from = end + 1
        start = value.indexOf('&', from)
    }
    out.append(value, from, value.length)
    return out.toString()
}

private fun appendEntity(
    out: StringBuilder,
    entity: String,
) {
    val named = namedEntities[entity]
    if (named != null) {
        out.append(named)
        return
    }
    val code =
        when {
            entity.startsWith("#x") -> entity.drop(2).toIntOrNull(HEX)
            entity.startsWith("#") -> entity.drop(1).toIntOrNull()
            else -> null
        }
    if (code == null || code !in 1..MAX_CODE_POINT) throw XmlFormatException("unknown entity")
    if (code < SUPPLEMENTARY) {
        out.append(code.toChar())
    } else {
        val offset = code - SUPPLEMENTARY
        out.append((HIGH_SURROGATE + (offset shr SURROGATE_BITS)).toChar())
        out.append((LOW_SURROGATE + (offset and SURROGATE_MASK)).toChar())
    }
}

internal fun afterSpace(
    xml: String,
    from: Int,
): Int {
    var index = from
    while (index < xml.length && xml[index].isWhitespace()) index++
    return index
}
