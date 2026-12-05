package app.tandemforactual.ui.feature.transactions.receipt

/** What Tandem read from an order confirmation or e-receipt shared into the app. */
internal data class SharedOrder(
    val merchant: String?,
    val date: String?,
    val totalMinor: Long?,
    val currency: String?,
    val lines: List<String>,
) {
    val items: List<ReceiptLineItem> get() = parseReceiptItems(lines)
}

private val htmlMarkup = Regex("""<\s*/?\s*(html|body|table|div|p|br|td|tr|span|li|h[1-6])\b""", RegexOption.IGNORE_CASE)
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
private val spaces = Regex("""[\s ]+""")
private val lonePrice =
    Regex("""^(?:[A-Z]{3}|R\$|[A-Z]{1,2}\$|[$€£¥₹₩])?\s?(?:\d{1,3}(?:[,.' ]\d{3})+|\d+)[.,]\d{2}(?:\s?(?:€|zł|kr|円|[A-Z]{3}))?$""")
private val quantityOnly = Regex("""^(?:qty|quantity|menge|quantité|cantidad)\s*:?\s*\d+$""", RegexOption.IGNORE_CASE)
private val wholeAmount = Regex("""(¥|₩|\b(?:JPY|KRW)\s?)(\d{1,3}(?:,\d{3})+|\d+)(?!\d|[.,]\d)""")
private val wholeAmountAfter = Regex("""(?<![\d.,])(\d{1,3}(?:,\d{3})+|\d+)(?!\d|[.,]\d)(\s?(?:円|JPY|KRW))""")
private val currencyNextToAmount =
    Regex(
        """(?:(?:\b(?:US|CA|AU|NZ|HK|MX|CN|[CASR]))?[$€£¥₹₩]|\bRs\.?|\b(?:$ORDER_CURRENCY_CODES)\b)\s?(?=\d)|""" +
            """(?<=\d)\s?(?:[€£¥₹₩円]|zł|\b(?:$ORDER_CURRENCY_CODES)\b)""",
    )
private val greeting = Regex("""^(hello|hi|hey|dear|hallo|bonjour|hola|ciao)\b""", RegexOption.IGNORE_CASE)
private val notOrderMerchant =
    Regex("""\b(thank|order|receipt|invoice|date|total|confirm\w*|shipped|delivered)\b|[@:#]""", RegexOption.IGNORE_CASE)
private val orderWords =
    Regex(
        """\b(order|receipt|invoice|purchase|bestellung|rechnung|commande|facture|pedido|factura|ordine|bestelling)\b""",
        RegexOption.IGNORE_CASE,
    )
private val strongTotal =
    Regex(
        """\b(grand\s*total|order\s*total|total\s*(charged|paid|amount|due|to\s*pay|ttc)|amount\s*(charged|paid|due)|""" +
            """payment\s*total|you\s*paid|gesamtbetrag|gesamtsumme|montant\s*total|importe\s*total|totale\s*ordine)\b""",
        RegexOption.IGNORE_CASE,
    )
private val plainTotal = Regex("""\b(total|summe|gesamt|totale|totaal)\b""", RegexOption.IGNORE_CASE)
private val notOrderTotal =
    Regex(
        """\b(sub\s*-?\s*total|zwischensumme|sous-total|before|excl|pre-?tax|savings?|discount|shipping|delivery|refund)\b""",
        RegexOption.IGNORE_CASE,
    )
private val taxOnly = Regex("""\b(tax|vat|gst|mwst|tva|iva)\b""", RegexOption.IGNORE_CASE)
private val taxIncluded = Regex("""\b(incl|inkl|including|ttc)\b""", RegexOption.IGNORE_CASE)
private val dateLabel =
    Regex(
        """\b(order(ed)?\s*(date|placed|on)|placed\s*on|(order|purchase|invoice|receipt)\s*date|date\s*of\s*(order|purchase)|""" +
            """bestelldatum|date\s*de\s*commande|fecha\s*del?\s*pedido)\b|^(date|sent)\s*:""",
        RegexOption.IGNORE_CASE,
    )
private val merchantPatterns =
    listOf(
        Regex(
            """\bthanks?\s*(?:you\s*)?for\s*(?:your\s*)?(?:order|shopping|purchase|choosing|ordering)\s*""" +
                """(?:at|with|from)\s+([^!.,:\n]{2,40})""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """\b(?:order|receipt|purchase|invoice)\s*(?:from|at|with)\s+([^!,:#\n]{2,40}?)(?:[.!,:#]\s|[!,:#]|\s#|\s+\d|$)""",
            RegexOption.IGNORE_CASE,
        ),
        Regex("""\byour\s+([^\s#:,][^#:,\n]{0,30}?)\s+(?:order|receipt|purchase)\b""", RegexOption.IGNORE_CASE),
        Regex("""^(?:from|sender)\s*:\s*"?([^"<\n]+?)"?\s*(?:<[^>]*>)?$""", RegexOption.IGNORE_CASE),
        Regex("""^(?:sold\s*by|merchant|store|seller|retailer|shop)\s*:?\s+([^\n]{2,40})$""", RegexOption.IGNORE_CASE),
    )
private val notAName = Regex("""^(?:an?|the|new|recent|online|order|recent order|latest|last|my|first|\d+)$""", RegexOption.IGNORE_CASE)
private val emailAddress = Regex("""\S+@\S+""")
private val currencyMarks =
    listOf(
        "BRL" to Regex("""R\$|\bBRL\b"""),
        "CAD" to Regex("""\bC\$|\bCA\$|\bCAD\b"""),
        "AUD" to Regex("""\bA\$|\bAU\$|\bAUD\b"""),
        "NZD" to Regex("""\bNZ\$|\bNZD\b"""),
        "HKD" to Regex("""\bHK\$|\bHKD\b"""),
        "SGD" to Regex("""\bS\$|\bSGD\b"""),
        "USD" to Regex("""\bUS\$|\bUSD\b"""),
        "CNY" to Regex("""CN¥|\bRMB\b|\bCNY\b"""),
        "EUR" to Regex("""€|\bEUR\b"""),
        "GBP" to Regex("""£|\bGBP\b"""),
        "INR" to Regex("""₹|\bRs\.?\s?\d|\bINR\b"""),
        "JPY" to Regex("""¥|円|\bJPY\b"""),
        "KRW" to Regex("""₩|\bKRW\b"""),
        "CHF" to Regex("""\bCHF\b"""),
        "PLN" to Regex("""zł|\bPLN\b"""),
        "SEK" to Regex("""\bSEK\b"""),
        "NOK" to Regex("""\bNOK\b"""),
        "DKK" to Regex("""\bDKK\b"""),
        "MXN" to Regex("""\bMX\$|\bMXN\b"""),
        "ZAR" to Regex("""\bZAR\b"""),
    )

/**
 * Reads an order confirmation or e-receipt, as plain text or an HTML email body: the merchant, order date, total, its
 * currency and the priced lines for splitting by item. Null when the text doesn't read as an order with a total, so a
 * bank alert keeps going to the payment text reader.
 */
internal fun parseSharedOrder(
    text: String,
    today: String,
): SharedOrder? {
    val lines = orderTextLines(text)
    if (lines.size < MIN_ORDER_LINES || lines.none { orderWords.containsMatchIn(it) }) return null
    val totalLine = orderTotalLine(lines) ?: return null
    val total = lineAmounts(totalLine).lastOrNull() ?: return null
    val itemLines = lines.map { it.replace(currencyNextToAmount, " ").replace(spaces, " ").trim() }
    return SharedOrder(orderMerchant(lines), orderDate(lines, today), total, orderCurrency(totalLine, lines), itemLines)
}

/** An amount read in hundredths, in the minor units of a currency with [fractionDigits] decimals, rounding half up. */
internal fun hundredthsToMinor(
    hundredths: Long,
    fractionDigits: Int,
): Long {
    var minor = hundredths
    repeat((fractionDigits - 2).coerceAtLeast(0)) { minor *= 10 }
    repeat((2 - fractionDigits).coerceIn(0, 2)) { minor = (minor + 5) / 10 }
    return minor
}

/** The text as trimmed lines, HTML turned into one line per row, prices on their own line joined to the item above. */
internal fun orderTextLines(text: String): List<String> {
    val capped = text.take(MAX_ORDER_TEXT)
    val plain = if (htmlMarkup.containsMatchIn(capped)) htmlText(capped) else capped
    val lines =
        plain
            .lines()
            .map { it.replace(spaces, " ").trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_ORDER_LINES)
            .map { line -> line.replace(wholeAmount) { "${it.groupValues[1]}${it.groupValues[2]}.00" } }
            .map { line -> line.replace(wholeAmountAfter) { "${it.groupValues[1]}.00${it.groupValues[2]}" } }
    return joinLonePrices(lines)
}

private fun htmlText(html: String): String {
    val text =
        html
            .replace(htmlHidden, " ")
            .replace(htmlLineBreak, "\n")
            .replace(htmlCellEnd, "  ")
            .replace(htmlTag, " ")
    val named = namedEntities.entries.fold(text) { acc, (entity, value) -> acc.replace(entity, value, ignoreCase = true) }
    return named.replace(numericEntity) { match ->
        val code = match.groupValues[1]
        val value = if (code.startsWith("x")) code.drop(1).toIntOrNull(HEX) else code.toIntOrNull()
        value?.takeIf { it in 1..Char.MAX_VALUE.code }?.toChar()?.toString() ?: " "
    }
}

private fun joinLonePrices(lines: List<String>): List<String> {
    val joined = mutableListOf<String>()
    for (line in lines) {
        val target = joined.indexOfLast { !quantityOnly.matches(it) }
        val above = joined.getOrNull(target)
        if (lonePrice.matches(line) && above != null && lineAmounts(above).isEmpty() && above.any(Char::isLetter)) {
            joined[target] = "$above $line"
        } else {
            joined += line
        }
    }
    return joined
}

private fun lineAmounts(line: String): List<Long> =
    money
        .findAll(line)
        .mapNotNull { match ->
            if (line.getOrNull(match.range.first - 1) == '-') return@mapNotNull null
            match.groupValues[1]
                .filter(Char::isDigit)
                .toLongOrNull()
                ?.takeIf { it < MAX_WHOLE }
                ?.let { it * 100 + match.groupValues[2].toLong() }
        }.filter { it > 0 }
        .toList()

private fun orderTotalLine(lines: List<String>): String? {
    for (words in listOf(strongTotal, plainTotal)) {
        lines
            .filter { line ->
                words.containsMatchIn(line) &&
                    !notOrderTotal.containsMatchIn(line) &&
                    !(taxOnly.containsMatchIn(line) && !taxIncluded.containsMatchIn(line)) &&
                    lineAmounts(line).isNotEmpty()
            }.maxByOrNull { lineAmounts(it).last() }
            ?.let { return it }
    }
    return null
}

private fun orderMerchant(lines: List<String>): String? {
    val head = lines.take(MERCHANT_SEARCH_LINES)
    for (pattern in merchantPatterns) {
        head
            .firstNotNullOfOrNull { line ->
                pattern
                    .find(line)
                    ?.groupValues
                    ?.get(1)
                    ?.let(::merchantName)
            }?.let { return it }
    }
    return lines
        .take(FALLBACK_MERCHANT_LINES)
        .firstOrNull { line ->
            line.count(Char::isLetter) >= 3 &&
                line.length <= MAX_MERCHANT &&
                !greeting.containsMatchIn(line) &&
                !notOrderMerchant.containsMatchIn(line) &&
                lineAmounts(line).isEmpty()
        }?.let(::merchantName)
}

private fun merchantName(raw: String): String? {
    val name =
        raw
            .replace(emailAddress, "")
            .replace(spaces, " ")
            .trim(' ', '"', '\'', '.', '-', '*', '|')
    if (name.count(Char::isLetter) < 2 || notAName.matches(name) || !(name.first().isUpperCase() || name.first().isDigit())) return null
    return if (name.none(Char::isLowerCase)) capitalizeWords(name) else name
}

private fun orderDate(
    lines: List<String>,
    today: String,
): String? = receiptDate(lines.filter { dateLabel.containsMatchIn(it) }, today) ?: receiptDate(lines, today)

private fun orderCurrency(
    totalLine: String,
    lines: List<String>,
): String? =
    currencyMarks.firstOrNull { (_, mark) -> mark.containsMatchIn(totalLine) }?.first
        ?: if ('$' in totalLine) null else currencyMarks.firstOrNull { (_, mark) -> lines.any { mark.containsMatchIn(it) } }?.first

private const val MIN_ORDER_LINES = 3
private const val MAX_ORDER_TEXT = 200_000
private const val MAX_ORDER_LINES = 600
private const val MERCHANT_SEARCH_LINES = 40
private const val FALLBACK_MERCHANT_LINES = 6
private const val MAX_MERCHANT = 40
private const val ORDER_CURRENCY_CODES = "USD|EUR|GBP|INR|CAD|AUD|NZD|JPY|CHF|SEK|NOK|DKK|PLN|BRL|MXN|ZAR|SGD|HKD|CNY|KRW"
private const val MAX_WHOLE = 100_000_000L
private const val HEX = 16
