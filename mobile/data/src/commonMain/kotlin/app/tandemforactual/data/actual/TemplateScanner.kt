package app.tandemforactual.data.actual

private const val YEAR_DIGITS = 4

/** The grammar reads at most this many decimals of an amount and ignores the rest. */
private const val AMOUNT_DECIMALS = 2

/**
 * The lexing steps of Actual's `goal-template.pegjs` over one template line. A step that matches moves [pos] past what it
 * read; a rule that fails is undone by [optional] or by starting the next rule from the beginning.
 */
internal class TemplateScanner(
    val input: String,
) {
    var pos = 0

    fun <T> optional(rule: () -> T?): T? {
        val start = pos
        return rule() ?: null.also { pos = start }
    }

    fun literal(
        text: String,
        ignoreCase: Boolean = true,
    ): Boolean {
        if (!input.regionMatches(pos, text, 0, text.length, ignoreCase)) return false
        pos += text.length
        return true
    }

    fun spaces(): String {
        val start = pos
        while (pos < input.length && (input[pos] == ' ' || input[pos] == '\t')) pos++
        return input.substring(start, pos)
    }

    /** [text] after any spaces. */
    fun word(text: String): Boolean {
        spaces()
        return literal(text)
    }

    /** [rule] after any spaces. */
    fun <T> spaced(rule: () -> T): T {
        spaces()
        return rule()
    }

    /** [rule] after any spaces once [text] matched after any spaces. */
    fun <T> after(
        text: String,
        rule: () -> T?,
    ): T? = if (word(text)) spaced(rule) else null

    fun digits(min: Int = 1): String? {
        val start = pos
        while (pos < input.length && input[pos].isAsciiDigit()) pos++
        return input.substring(start, pos).takeIf { it.length >= min } ?: null.also { pos = start }
    }

    fun positive(): Int? {
        if (pos >= input.length || input[pos] !in '1'..'9') return null
        return digits()!!.toIntOrNull() ?: Int.MAX_VALUE
    }

    /** `d+ ('.' d*)?` */
    fun decimal(): String? {
        val start = pos
        digits() ?: return null
        if (literal(".")) digits(0)
        return input.substring(start, pos)
    }

    fun fixedDigits(count: Int): Boolean {
        if (pos + count > input.length || (0 until count).any { !input[pos + it].isAsciiDigit() }) return false
        pos += count
        return true
    }
}

private fun Char.isAsciiDigit() = this in '0'..'9'

internal fun TemplateScanner.template(): Int? {
    if (!literal(TEMPLATE_PREFIX, ignoreCase = false)) return null
    return optional { if (literal("-")) digits() else null }?.let { it.toIntOrNull() ?: Int.MAX_VALUE } ?: 0
}

internal fun TemplateScanner.amount(signed: Boolean = true): Double? =
    optional {
        if (pos < input.length && input[pos].category == CharCategory.CURRENCY_SYMBOL) pos++
        spaces()
        val start = pos
        if (signed) literal("-")
        if (digits() == null) return@optional null
        if (literal(".") && digits() != null) pos = minOf(pos, input.indexOf('.', start) + 1 + AMOUNT_DECIMALS)
        input.substring(start, pos).toDouble()
    }

internal fun TemplateScanner.percent(): String? =
    optional {
        val value = decimal() ?: return@optional null
        spaces()
        if (literal("%")) value else null
    }

internal fun TemplateScanner.month(): String? =
    optional {
        val start = pos
        if (fixedDigits(YEAR_DIGITS) && literal("-") && fixedDigits(2)) input.substring(start, pos) else null
    }

internal fun TemplateScanner.date(): String? =
    optional {
        val start = pos
        if (month() != null && literal("-") && fixedDigits(2)) input.substring(start, pos) else null
    }

/** Everything up to the end of the line or a tab, or null when that is nothing. */
internal fun TemplateScanner.restOfLine(): String? {
    val start = pos
    while (pos < input.length && input[pos] !in "\r\n\t") pos++
    return if (pos == start) null else input.substring(start, pos)
}
