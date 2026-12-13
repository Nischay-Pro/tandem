package app.tandemforactual.ui.feature.transactions.receipt

import app.tandemforactual.ui.core.HEX_RADIX

private val htmlHidden = Regex("""<(head|style|script|title)\b[^>]*>[\s\S]*?</\1\s*>|<!--[\s\S]*?-->""", RegexOption.IGNORE_CASE)
private val htmlLineBreak = Regex("""<br\s*/?>|</\s*(p|div|tr|li|h[1-6]|table|section|header|footer)\s*>""", RegexOption.IGNORE_CASE)
private val htmlCellEnd = Regex("""</\s*t[dh]\s*>""", RegexOption.IGNORE_CASE)
private val htmlTag = Regex("""<[^>]*>""")
private val numericEntity = Regex("""&#(x[0-9a-fA-F]+|\d+);""")
private val namedEntities =
    mapOf(
        "&nbsp;" to " ",
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&apos;" to "'",
        "&euro;" to "€",
        "&pound;" to "£",
        "&yen;" to "¥",
        "&times;" to "×",
        "&rsquo;" to "’",
    )

internal fun htmlText(html: String): String {
    val text =
        html
            .replace(htmlHidden, " ")
            .replace(htmlLineBreak, "\n")
            .replace(htmlCellEnd, "  ")
            .replace(htmlTag, " ")
    val named = namedEntities.entries.fold(text) { acc, (entity, value) -> acc.replace(entity, value, ignoreCase = true) }
    return named.replace(numericEntity) { match ->
        val code = match.groupValues[1]
        val value = if (code.startsWith("x")) code.drop(1).toIntOrNull(HEX_RADIX) else code.toIntOrNull()
        value?.takeIf { it in 1..Char.MAX_VALUE.code }?.toChar()?.toString() ?: " "
    }
}
