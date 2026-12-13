package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.payment_part_account
import app.tandemforactual.ui.generated.resources.payment_part_amount
import app.tandemforactual.ui.generated.resources.payment_part_date
import app.tandemforactual.ui.generated.resources.payment_part_direction
import app.tandemforactual.ui.generated.resources.payment_part_payee
import app.tandemforactual.ui.generated.resources.payment_part_reference
import org.jetbrains.compose.resources.StringResource

/** A piece of a payment message someone can mark, and the named group it becomes. */
internal enum class PaymentPart(
    val group: String,
    val label: StringResource,
    /** Its text varies in length, like a name, so it takes as little as it can and the words after it decide where it ends. */
    private val varies: Boolean = false,
) {
    AMOUNT(AMOUNT_FIELD, Res.string.payment_part_amount),
    PAYEE(PAYEE_FIELD, Res.string.payment_part_payee, varies = true),
    ACCOUNT(ACCOUNT_FIELD, Res.string.payment_part_account),
    DATE(DATE_FIELD, Res.string.payment_part_date, varies = true),
    REFERENCE("ref", Res.string.payment_part_reference),
    DIRECTION(TYPE_FIELD, Res.string.payment_part_direction),
    ;

    /** Whether the part marked as [text] varies in length: always for names and dates, and for any mark of several words. */
    fun stretches(text: String): Boolean = this != AMOUNT && (varies || text.any(Char::isWhitespace))

    /**
     * What the part accepts, judged from the [text] marked: any amount; a stretch of text, running to the end of the line
     * when nothing follows it; or one word made of letters, digits and the symbols the marked word used, such as a dash.
     */
    fun shape(
        text: String,
        last: Boolean,
    ): String =
        when {
            this == AMOUNT -> """\d[\d,]*(?:\.\d{1,2})?"""
            stretches(text) -> if (last) """[^\n]+""" else ".+?"
            else -> "[\\w" + text.filterNot(::isAsciiWord).toSet().joinToString("") { if (it.isLetterOrDigit()) "$it" else "\\$it" } + "]+"
        }
}

/** The characters [start] until [end] of the sample message, marked as [part]. */
internal data class MarkedPart(
    val part: PaymentPart,
    val start: Int,
    val end: Int,
)

/** A word of the sample message without the punctuation around it, which is what a tap marks. */
internal data class MessageWord(
    val start: Int,
    val end: Int,
)

/**
 * The pattern that reads messages shaped like [sample], with each marked part as a named group. Numbers outside the
 * marked parts, such as a balance, match any number, and spaces match any run of spaces, so the next message still
 * reads. Only a few words before the first part are kept, and one word after a last part that stretches.
 */
internal fun paymentPattern(
    sample: String,
    marks: List<MarkedPart>,
): String {
    val sorted = marks.sortedBy { it.start }
    val trailing = sorted.lastOrNull()?.let { firstWord(sample.substring(it.end)) }.orEmpty()
    return buildString {
        var cursor = 0
        sorted.forEachIndexed { index, mark ->
            val before = sample.substring(cursor, mark.start)
            append(messageLiteral(if (index == 0) lastWords(before) else before))
            val text = sample.substring(mark.start, mark.end)
            append("(?<${mark.part.group}>${mark.part.shape(text, last = index == sorted.lastIndex && trailing.isBlank())})")
            cursor = mark.end
        }
        val last = sorted.lastOrNull()
        if (last != null && last.part.stretches(sample.substring(last.start, last.end))) append(messageLiteral(trailing))
    }
}

/** The parts an existing pattern marks in its own sample, or empty when it doesn't read the sample. */
internal fun markedParts(
    pattern: String,
    sample: String,
): List<MarkedPart> {
    val match = runCatching { Regex(pattern, RegexOption.IGNORE_CASE).find(sample) }.getOrNull() ?: return emptyList()
    var cursor = match.range.first
    return PaymentPart.entries
        .filter { "(?<${it.group}>" in pattern }
        .sortedBy { pattern.indexOf("(?<${it.group}>") }
        .mapNotNull { part ->
            val value = runCatching { match.groups[part.group]?.value }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val start = sample.indexOf(value, cursor, ignoreCase = true).takeIf { it >= 0 } ?: return@mapNotNull null
            cursor = start + value.length
            MarkedPart(part, start, cursor)
        }
}

/** The amount and date spotted in a fresh sample, to start from. */
internal fun suggestedParts(sample: String): List<MarkedPart> {
    val amount =
        (CURRENCY_AMOUNT.find(sample)?.let { NUMBER.find(sample, it.range.first) } ?: DECIMAL_AMOUNT.find(sample))
            ?.let { MarkedPart(PaymentPart.AMOUNT, it.range.first, it.range.last + 1) }
    val date =
        DATE_TEXT
            .findAll(sample)
            .map { MarkedPart(PaymentPart.DATE, it.range.first, it.range.last + 1) }
            .firstOrNull { date -> amount == null || date.end <= amount.start || date.start >= amount.end }
    return listOfNotNull(amount, date)
}

/** The sample's words, each without leading brackets or quotes and trailing punctuation. */
internal fun messageWords(sample: String): List<MessageWord> =
    WORD
        .findAll(sample)
        .map { word ->
            val text = word.value
            val lead = text.indexOfFirst { it !in WORD_LEAD }.takeIf { it >= 0 } ?: 0
            val trail = text.indexOfLast { it !in WORD_TRAIL }.takeIf { it >= lead } ?: (text.length - 1)
            MessageWord(word.range.first + lead, word.range.first + trail + 1)
        }.toList()

/**
 * Marks [word] as [part]: a word inside the part's mark clears it, a word next to it extends it, and any other word
 * moves it there. Other parts under the new mark are cleared.
 */
internal fun markWord(
    marks: List<MarkedPart>,
    words: List<MessageWord>,
    part: PaymentPart,
    word: MessageWord,
): List<MarkedPart> {
    val current = marks.firstOrNull { it.part == part }
    val others = marks.filter { it.part != part }
    if (current != null && word.start >= current.start && word.end <= current.end) return others
    val index = words.indexOf(word)
    val covered = current?.let { mark -> words.indices.filter { words[it].start >= mark.start && words[it].end <= mark.end } }.orEmpty()
    val next =
        when {
            covered.isNotEmpty() && index == covered.last() + 1 -> MarkedPart(part, current!!.start, word.end)
            covered.isNotEmpty() && index == covered.first() - 1 -> MarkedPart(part, word.start, current!!.end)
            else -> MarkedPart(part, word.start, word.end)
        }
    return others.filter { it.end <= next.start || it.start >= next.end } + next
}

private fun messageLiteral(text: String): String =
    buildString {
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            when {
                ch.isWhitespace() -> {
                    while (index < text.length && text[index].isWhitespace()) index++
                    append("""\s+""")
                }

                ch.isDigit() -> {
                    while (continuesNumber(text, index)) index++
                    append("""[\d,.]+""")
                }

                else -> {
                    if (ch in REGEX_SPECIAL) append('\\')
                    append(ch)
                    index++
                }
            }
        }
    }

private fun continuesNumber(
    text: String,
    index: Int,
): Boolean {
    val ch = text.getOrNull(index) ?: return false
    return ch.isDigit() || (ch in ",." && text.getOrNull(index + 1)?.isDigit() == true)
}

private fun lastWords(text: String): String = LEADING_CONTEXT.find(text)?.value.orEmpty()

private fun firstWord(text: String): String = TRAILING_CONTEXT.find(text)?.value.orEmpty()

private fun isAsciiWord(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'

private const val REGEX_SPECIAL = "\\^$.|?*+()[]{}"
private const val WORD_LEAD = "([{\"'"
private const val WORD_TRAIL = ".,;:!?)]}\"'"
private val WORD = Regex("""\S+""")
private val LEADING_CONTEXT = Regex("""(?:\S+\s*){0,3}$""")
private val TRAILING_CONTEXT = Regex("""^\s*\S+""")
private val NUMBER = Regex("""\d[\d,]*(?:\.\d{1,2})?""")
private val CURRENCY_AMOUNT = Regex("""(?:rs\.?|inr|usd|eur|gbp|aud|cad|[$€£₹¥])\s*\d""", RegexOption.IGNORE_CASE)
private val DECIMAL_AMOUNT = Regex("""\d[\d,]*\.\d{2}\b""")
private val DATE_TEXT =
    Regex(
        """\b\d{1,2}[-/.]\d{1,2}[-/.]\d{2,4}\b|\b\d{1,2}[- ]?(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[- ,]*\d{2,4}\b""",
        RegexOption.IGNORE_CASE,
    )
