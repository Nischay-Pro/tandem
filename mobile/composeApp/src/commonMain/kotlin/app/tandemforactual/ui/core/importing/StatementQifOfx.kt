package app.tandemforactual.ui.core.importing

import app.tandemforactual.ui.core.HEX_RADIX
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_row_zero_skipped

internal fun parseQif(
    content: String,
    dateOrder: StatementDateOrder,
    currencyFractionDigits: Int,
    numberFormat: String?,
): StatementParseResult {
    val records = qifRecords(content)
    var skipped = 0
    var firstSkippedReason: UiText? = null
    val ids = StatementImportIds()
    val fileDateOrder = statementDateOrderFor(records.map { it['D'].orEmpty() }, dateOrder)
    val transactions =
        records.mapIndexedNotNull { index, fields ->
            val rowNumber = index + 1
            try {
                val date = parseStatementDate(fields['D'].orEmpty(), fileDateOrder)
                val amount = parseMoney(fields['T'].orEmpty(), currencyFractionDigits, numberFormat)
                if (amount == 0L) {
                    skipped++
                    if (firstSkippedReason == null) firstSkippedReason = uiText(Res.string.accounts_import_row_zero_skipped, rowNumber)
                    return@mapIndexedNotNull null
                }
                val payee = fields['P'].orEmpty().ifBlank { "Imported transaction" }.take(200)
                StatementImportDraft(
                    date = date,
                    amountMinor = amount,
                    payeeName = payee,
                    notes = fields['M']?.take(500),
                    hashId = ids.next(date, amount, payee),
                    bankId = fields['N']?.trim()?.takeIf { it.any(Char::isDigit) }?.take(200),
                    rowNumber = rowNumber,
                )
            } catch (error: IllegalArgumentException) {
                skipped++
                if (firstSkippedReason == null) firstSkippedReason = statementImportRowFailure(rowNumber, error)
                null
            }
        }
    return StatementParseResult(transactions, skipped, firstSkippedReason, fileDateOrder)
}

private fun qifRecords(content: String): List<Map<Char, String>> {
    val records = mutableListOf<Map<Char, String>>()
    var current = mutableMapOf<Char, String>()
    var inTransactions = true
    content.lineSequence().forEach { rawLine ->
        val line = rawLine.trim().removeSuffix("\r")
        when {
            line.startsWith("!Account", ignoreCase = true) -> {
                inTransactions = false
            }

            line.startsWith("!Type:", ignoreCase = true) -> {
                if (!inTransactions) current = mutableMapOf()
                inTransactions = line.substringAfter(':').trim().lowercase() in QIF_TRANSACTION_TYPES
            }

            line == "^" -> {
                if (current.isNotEmpty() && inTransactions) records += current
                current = mutableMapOf()
            }

            line.length > 1 && line[0].isLetter() -> {
                current[line[0]] = line.drop(1).trim()
            }
        }
    }
    if (current.isNotEmpty() && inTransactions) records += current
    return records
}

private val QIF_TRANSACTION_TYPES = setOf("bank", "cash", "ccard", "oth a", "oth l", "invst")

internal fun parseOfx(
    content: String,
    currencyFractionDigits: Int,
): StatementParseResult {
    val records =
        Regex("(?is)<STMTTRN>(.*?)(?=<STMTTRN>|</BANKTRANLIST>|</STMTRS>|$)")
            .findAll(content)
            .map(MatchResult::value)
            .toList()
    val isXml = isWellFormedOfx(content)
    var skipped = 0
    var firstSkippedReason: UiText? = null
    val ids = StatementImportIds()
    val transactions =
        records.mapIndexedNotNull { index, record ->
            val rowNumber = index + 1
            try {
                val date = parseStatementDate(ofxField(record, "DTPOSTED"), StatementDateOrder.MONTH_DAY_YEAR)
                val amount = parseOfxAmount(ofxField(record, "TRNAMT"), currencyFractionDigits)
                if (amount == 0L) {
                    skipped++
                    if (firstSkippedReason == null) firstSkippedReason = uiText(Res.string.accounts_import_row_zero_skipped, rowNumber)
                    return@mapIndexedNotNull null
                }
                val fitId = ofxText(record, "FITID").let { if (isXml) decodeOfxEntities(it) else it }.ifBlank { null }
                val payee = ofxField(record, "NAME").ifBlank { ofxField(record, "MEMO") }.ifBlank { "Imported transaction" }.take(200)
                StatementImportDraft(
                    date = date,
                    amountMinor = amount,
                    payeeName = payee,
                    notes = ofxField(record, "MEMO").take(500).ifBlank { null }?.takeUnless { it == payee },
                    hashId = ids.next(date, amount, payee),
                    bankId = fitId,
                    rowNumber = rowNumber,
                    savedId = fitId,
                )
            } catch (error: IllegalArgumentException) {
                skipped++
                if (firstSkippedReason == null) firstSkippedReason = statementImportRowFailure(rowNumber, error)
                null
            }
        }
    return StatementParseResult(transactions, skipped, firstSkippedReason)
}

private fun ofxField(
    record: String,
    name: String,
): String = decodeOfxEntities(ofxText(record, name)).trim()

private fun ofxText(
    record: String,
    name: String,
): String =
    Regex("""(?is)<$name>\s*([^<\r\n]+)""")
        .find(record)
        ?.groupValues
        ?.getOrNull(1)
        ?.trim()
        .orEmpty()

private val ofxTag = Regex("""<(/?)([^\s<>/!?]+)[^<>]*?(/?)>""")
private val bareAmpersand = Regex("""&(?!(#\d+|#[xX][0-9a-fA-F]+|amp|lt|gt|quot|apos);)""")

/**
 * Whether an OFX file is XML, with every tag closed. Actual reads such a file as XML, which decodes entities in a FITID,
 * and any other as SGML, which leaves them as they are.
 */
internal fun isWellFormedOfx(content: String): Boolean {
    val body = content.substring(content.indexOf("<OFX", ignoreCase = true).coerceAtLeast(0))
    val open = ArrayDeque<String>()
    val matched =
        ofxTag.findAll(body).all { tag ->
            val (closing, name, empty) = tag.destructured
            when {
                closing.isNotEmpty() -> open.removeLastOrNull() == name
                else -> empty.isNotEmpty() || open.add(name)
            }
        }
    return matched && open.isEmpty() && !bareAmpersand.containsMatchIn(body)
}

private val ofxEntity = Regex("&(#[xX][0-9a-fA-F]{1,6}|#\\d{1,7}|amp|lt|gt|quot|apos|nbsp);")

/** OFX is SGML, so “AT&amp;T” in a payee is AT&T. */
internal fun decodeOfxEntities(value: String): String =
    ofxEntity.replace(value) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HEX_RADIX)?.let(::codePointText)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointText)
            else -> namedOfxEntities[name]
        } ?: match.value
    }

private val namedOfxEntities = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

private fun codePointText(codePoint: Int): String? =
    when {
        codePoint !in 1..MAX_CODE_POINT || codePoint in HIGH_SURROGATE_START..LOW_SURROGATE_END -> {
            null
        }

        codePoint < MIN_SUPPLEMENTARY_CODE_POINT -> {
            codePoint.toChar().toString()
        }

        else -> {
            val offset = codePoint - MIN_SUPPLEMENTARY_CODE_POINT
            charArrayOf(
                (HIGH_SURROGATE_START + (offset shr SURROGATE_PAYLOAD_BITS)).toChar(),
                (
                    LOW_SURROGATE_START +
                        (offset and SURROGATE_PAYLOAD_MASK)
                ).toChar(),
            ).concatToString()
        }
    }

private const val MAX_CODE_POINT = 0x10FFFF
private const val MIN_SUPPLEMENTARY_CODE_POINT = 0x10000
private const val HIGH_SURROGATE_START = 0xD800
private const val LOW_SURROGATE_START = 0xDC00
private const val LOW_SURROGATE_END = 0xDFFF
private const val SURROGATE_PAYLOAD_BITS = 10
private const val SURROGATE_PAYLOAD_MASK = 0x3FF
