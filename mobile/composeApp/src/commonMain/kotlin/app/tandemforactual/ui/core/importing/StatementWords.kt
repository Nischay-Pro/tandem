package app.tandemforactual.ui.core.importing

private val GENERIC_WORDS =
    setOf(
        "ach",
        "and",
        "atm",
        "authorized",
        "autopay",
        "bill",
        "card",
        "cash",
        "charge",
        "check",
        "cheque",
        "com",
        "contactless",
        "credit",
        "debit",
        "deposit",
        "direct",
        "fee",
        "fees",
        "for",
        "from",
        "gmbh",
        "inc",
        "llc",
        "ltd",
        "mastercard",
        "mobile",
        "online",
        "payment",
        "payments",
        "pmt",
        "pos",
        "ppd",
        "purchase",
        "recurring",
        "ref",
        "reference",
        "service",
        "thank",
        "the",
        "transaction",
        "transfer",
        "visa",
        "web",
        "withdrawal",
        "www",
        "you",
    )

/** Words that can tell merchants apart: short words, numbers and generic banking words aren't evidence. */
internal fun meaningfulWords(text: String): Set<String> =
    text
        .lowercase()
        .split(Regex("[^\\p{L}]+"))
        .filter { it.length >= MIN_MEANINGFUL_WORD_LENGTH && it !in GENERIC_WORDS }
        .toSet()

internal fun sharedWordCount(
    first: Set<String>,
    second: Set<String>,
): Int = first.count { word -> second.any { it == word || sharesStem(it, word) } }

private fun sharesStem(
    first: String,
    second: String,
): Boolean = minOf(first.length, second.length) >= MIN_SHARED_STEM_LENGTH && (first.startsWith(second) || second.startsWith(first))

private const val MIN_MEANINGFUL_WORD_LENGTH = 3
private const val MIN_SHARED_STEM_LENGTH = 4
