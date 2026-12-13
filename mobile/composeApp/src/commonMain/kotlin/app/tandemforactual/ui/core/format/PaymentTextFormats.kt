package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.ui.core.MAX_SHARED_TEXT
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.payment_problem_empty
import app.tandemforactual.ui.generated.resources.payment_problem_invalid
import app.tandemforactual.ui.generated.resources.payment_problem_nested_repeat
import app.tandemforactual.ui.generated.resources.payment_problem_no_amount
import app.tandemforactual.ui.generated.resources.payment_problem_no_match
import app.tandemforactual.ui.generated.resources.payment_problem_too_long
import app.tandemforactual.ui.generated.resources.payment_read_account
import app.tandemforactual.ui.generated.resources.payment_read_date
import app.tandemforactual.ui.generated.resources.payment_read_in
import app.tandemforactual.ui.generated.resources.payment_read_out
import app.tandemforactual.ui.generated.resources.payment_read_payee
import app.tandemforactual.ui.generated.resources.payment_read_reference

/**
 * One way a bank or payment app words a payment. [pattern] names what it reads: `amount` (required), and any of `type`,
 * `payee`, `account` (last digits), `date` and `ref`. [income] fixes the direction when the wording has no `type`.
 * [examples] are anonymised real messages; tests read each one with its own format.
 */
internal data class PaymentTextFormat(
    val name: String,
    val pattern: Regex,
    val examples: List<String>,
    val income: Boolean? = null,
)

/** What a payment format read from a message. */
internal data class ReadPayment(
    val amountMinor: Long,
    val isIncome: Boolean,
    val payee: String?,
    val accountDigits: String?,
    val dateText: String?,
    val reference: String?,
)

private val INCOME_TYPE = Regex("""credit|receiv|deposit|refund|incoming""", RegexOption.IGNORE_CASE)

private fun format(
    name: String,
    pattern: String,
    vararg examples: String,
    income: Boolean? = null,
) = PaymentTextFormat(name, Regex(pattern, RegexOption.IGNORE_CASE), examples.toList(), income)

private const val MONEY = """(?:[$€£₹]|rs\.?|inr|usd|eur|gbp)?\s?(?<amount>\d[\d,]*(?:\.\d{1,2})?)"""

internal val BUILT_IN_PAYMENT_FORMATS: List<PaymentTextFormat> =
    listOf(
        format(
            "Card charge",
            """(?:a\s+)?(?:charge|purchase|transaction) of\s+$MONEY\s+(?:at|with)\s+(?<payee>.+?)\s+(?:was|has been)\s+""" +
                """(?:made|authori[sz]ed|approved).*?(?:card|account)\s+ending\s+(?:in\s+)?(?<account>\d{4})""" +
                """(?:.*?\bon\s+(?<date>\d{1,2}/\d{1,2}(?:/\d{2,4})?))?""",
            "A charge of \$12.40 at BLUE BOTTLE COFFEE was made on your card ending in 1234 on 11/28/2026.",
            "A purchase of £8.50 at Pret A Manger has been approved on your account ending 5678.",
            income = false,
        ),
        format(
            "Refund",
            """refund of\s+$MONEY\s+from\s+(?<payee>.+?)(?:\s+(?:has|was|is)\b|[.!]|$)""",
            "A refund of €23.99 from Zalando has been issued to your card.",
            income = true,
        ),
        format(
            "Money received",
            """you(?:\x27|’)ve\s+received\s+$MONEY\s+from\s+(?<payee>.+?)(?:[.!]|\s+(?:on|for)\b|$)""",
            "You’ve received \$40.00 from Sam Lee.",
            income = true,
        ),
        format(
            "Bank UPI sent",
            """sent\s+$MONEY\s+from\s+.*?a/?c\s*[*x]*(?<account>\d{3,4})\s+to\s+(?<payee>.+?)\s+on\s+""" +
                """(?<date>\d{1,2}[/-]\d{1,2}[/-]\d{2,4})\s+ref\s*(?:no\.?)?\s*(?<ref>\d+)""",
            "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 28/11/26 Ref 433212345678 Not You? Call 18002586161",
            income = false,
        ),
        format(
            "Bank UPI transfer",
            """a/c\s*[x*]*(?<account>\d{3,4})\s+(?<type>debited|credited)\s+by\s+$MONEY\s+on\s+date\s+""" +
                """(?<date>\d{1,2}\s?[a-z]{3}\s?\d{2,4})\s+trf\s+(?:to|from)\s+(?<payee>.+?)\s+ref\s*no\s*(?<ref>\d+)""",
            "Dear UPI user A/C X1234 debited by 120.0 on date 28Nov26 trf to ZOMATO Refno 433298765432. If not u? call 1800111109. -SBI",
            "Dear UPI user A/C X5678 credited by 2,500.00 on date 27Nov26 trf from RAVI KUMAR Refno 433200009999. -SBI",
        ),
        format(
            "Bank account debit",
            """acct\s*[x*]*(?<account>\d{3,4})\s+(?<type>debited|credited)\s+(?:for|with)\s+$MONEY\s+on\s+""" +
                """(?<date>\d{1,2}-[a-z]{3}-\d{2,4});\s*(?<payee>.+?)\s+(?:credited|debited)\.\s*upi[:\s]*(?<ref>\d+)""",
            "ICICI Bank Acct XX234 debited for Rs 499.00 on 28-Nov-26; AMAZON PAY credited. UPI:433211112222. Call 18002662.",
        ),
        format(
            "Bank account UPI credit",
            """$MONEY\s+(?<type>credited|debited)\s+(?:to|from)\s+a/c\s*(?:no\.?)?\s*[x*]*(?<account>\d{3,4})\s+on\s+""" +
                """(?<date>\d{1,2}-\d{1,2}-\d{2,4}).*?upi/[a-z0-9]+/(?<ref>\d+)/(?<payee>[^/.\n]+)""",
            "INR 5,000.00 credited to A/c no. XX1234 on 28-11-2026 at 10:15:22 IST. " +
                "Info- UPI/P2A/433200001111/RAVI KUMAR. Avl Bal- INR 12,345.67",
        ),
        format(
            "UPI app payment",
            """paid\s+$MONEY\s+to\s+(?<payee>.+?)(?:\s+(?:using|via|from|on)\b|[.!]|$)""",
            "Paid ₹149 to Swiggy using UPI",
            "Paid ₹1,250.50 to Ravi Kumar.",
            income = false,
        ),
        format(
            "UPI app received",
            """$MONEY\s+received\s+from\s+(?<payee>.+?)(?:\s+(?:on|via|in)\b|[.!]|$)""",
            "₹2,000 received from Ravi Kumar",
            income = true,
        ),
    )

/** The first format in [formats] that reads [text], or null when none does. */
internal fun readPaymentText(
    text: String,
    formats: List<PaymentTextFormat>,
): ReadPayment? =
    formats.firstNotNullOfOrNull { format ->
        val match = format.pattern.find(text) ?: return@firstNotNullOfOrNull null

        fun group(name: String): String? = runCatching { match.groups[name]?.value?.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

        val amount = group(PaymentPart.AMOUNT.group)?.let(::sharedAmountHundredths) ?: return@firstNotNullOfOrNull null
        ReadPayment(
            amountMinor = amount,
            isIncome = group(PaymentPart.DIRECTION.group)?.let(INCOME_TYPE::containsMatchIn) ?: format.income ?: false,
            payee = group(PaymentPart.PAYEE.group)?.trimEnd('.', ',', '-', '*'),
            accountDigits = group(PaymentPart.ACCOUNT.group),
            dateText = group(PaymentPart.DATE.group),
            reference = group(PaymentPart.REFERENCE.group),
        )
    }

private const val MAX_CUSTOM_PATTERN = 500
private val BRACE_QUANTIFIER = Regex("""\{(\d+)(?:,(\d*))?\}""")

private fun hasNestedQuantifier(pattern: String): Boolean {
    val scan = NestedQuantifierScan(pattern)
    var index = 0
    while (index < pattern.length && !scan.found) {
        index = scan.step(index)
    }
    return scan.found
}

private class NestedQuantifierScan(
    private val pattern: String,
) {
    private val groupHasRepeat = mutableListOf<Boolean>()
    private var inCharClass = false
    private var charClassStart = -1

    var found = false
        private set

    fun step(index: Int): Int {
        val ch = pattern[index]
        return when {
            ch == '\\' -> index + 2
            inCharClass -> stepInCharClass(ch, index)
            else -> stepOutsideCharClass(ch, index)
        }
    }

    private fun stepInCharClass(
        ch: Char,
        index: Int,
    ): Int {
        val isLeadingClose = index == charClassStart + 1 || (index == charClassStart + 2 && pattern[charClassStart + 1] == '^')
        if (ch == ']' && !isLeadingClose) inCharClass = false
        return index + 1
    }

    private fun stepOutsideCharClass(
        ch: Char,
        index: Int,
    ): Int =
        when (ch) {
            '[' -> {
                inCharClass = true
                charClassStart = index
                index + 1
            }

            '(' -> {
                groupHasRepeat.add(false)
                index + 1
            }

            ')' -> {
                closeGroup(index)
            }

            '*', '+' -> {
                markGroupRepeats()
                skipQuantifierModifier(pattern, index + 1)
            }

            '{' -> {
                val (hasRepeat, nextIndex) = parseBraceQuantifier(pattern, index, onGroup = false)
                if (hasRepeat) markGroupRepeats()
                nextIndex
            }

            else -> {
                index + 1
            }
        }

    private fun closeGroup(index: Int): Int {
        val innerHasRepeat = groupHasRepeat.removeLastOrNull() ?: false
        val (hasRepeat, nextIndex) = parseRepeatingQuantifier(pattern, index + 1)
        if (innerHasRepeat && hasRepeat) {
            found = true
        } else if (innerHasRepeat || hasRepeat) {
            markGroupRepeats()
        }
        return nextIndex
    }

    private fun markGroupRepeats() {
        if (groupHasRepeat.isNotEmpty()) groupHasRepeat[groupHasRepeat.lastIndex] = true
    }
}

private fun parseRepeatingQuantifier(
    pattern: String,
    start: Int,
): Pair<Boolean, Int> {
    if (start >= pattern.length) return false to start
    return when (pattern[start]) {
        '*', '+' -> true to skipQuantifierModifier(pattern, start + 1)
        '?' -> false to skipQuantifierModifier(pattern, start + 1)
        '{' -> parseBraceQuantifier(pattern, start, onGroup = true)
        else -> false to start
    }
}

private fun parseBraceQuantifier(
    pattern: String,
    start: Int,
    onGroup: Boolean,
): Pair<Boolean, Int> {
    val match = BRACE_QUANTIFIER.matchAt(pattern, start) ?: return false to (start + 1)
    val min = match.groupValues[1].toIntOrNull() ?: 0
    val hasComma = ',' in match.value
    val maxText = match.groupValues[2]
    val isRepeating =
        if (hasComma) {
            maxText.isEmpty() || (maxText.toIntOrNull() ?: 0).let { max -> max > 1 && max > min }
        } else {
            onGroup && min >= 3
        }
    return isRepeating to skipQuantifierModifier(pattern, match.range.last + 1)
}

private fun skipQuantifierModifier(
    pattern: String,
    index: Int,
): Int = if (index < pattern.length && (pattern[index] == '?' || pattern[index] == '+')) index + 1 else index

/**
 * Why a pattern the user wrote can't be used, or null when it can: it must compile, name the amount, read its own
 * sample, and avoid a repeat inside a repeat, which can make matching take very long on some messages.
 */
internal fun paymentFormatProblem(
    pattern: String,
    sample: String,
): UiText? {
    val regex = runCatching { Regex(pattern, RegexOption.IGNORE_CASE) }.getOrNull()
    return when {
        pattern.isBlank() -> {
            uiText(Res.string.payment_problem_empty)
        }

        pattern.length > MAX_CUSTOM_PATTERN -> {
            uiText(Res.string.payment_problem_too_long, MAX_CUSTOM_PATTERN)
        }

        "(?<amount>" !in pattern -> {
            uiText(Res.string.payment_problem_no_amount)
        }

        hasNestedQuantifier(pattern) -> {
            uiText(Res.string.payment_problem_nested_repeat)
        }

        regex == null -> {
            uiText(Res.string.payment_problem_invalid)
        }

        readPaymentText(sample.take(MAX_SHARED_TEXT), listOf(PaymentTextFormat("", regex, emptyList()))) == null -> {
            uiText(Res.string.payment_problem_no_match)
        }

        else -> {
            null
        }
    }
}

/** The user's own formats that pass every check, to try before the built-in ones. */
internal fun customPaymentFormats(saved: List<CustomPaymentFormat>): List<PaymentTextFormat> =
    saved
        .filter { paymentFormatProblem(it.pattern, it.sample) == null }
        .map { PaymentTextFormat(it.name, Regex(it.pattern, RegexOption.IGNORE_CASE), listOf(it.sample)) }

/** The fields a format read, written out for the editor's preview. */
internal fun describeReadPayment(
    read: ReadPayment,
    format: (Long) -> String,
): List<UiText> =
    listOfNotNull(
        uiText(if (read.isIncome) Res.string.payment_read_in else Res.string.payment_read_out, format(read.amountMinor)),
        read.payee?.let { uiText(Res.string.payment_read_payee, it) },
        read.accountDigits?.let { uiText(Res.string.payment_read_account, it) },
        read.dateText?.let { uiText(Res.string.payment_read_date, it) },
        read.reference?.let { uiText(Res.string.payment_read_reference, it) },
    )
