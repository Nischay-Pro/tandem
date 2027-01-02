package app.tandemforactual.ui.core.importing

import app.tandemforactual.data.statement.XmlFormatException
import app.tandemforactual.data.statement.XmlNode
import app.tandemforactual.data.statement.XmlReader
import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_ROWS
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_damaged
import app.tandemforactual.ui.generated.resources.accounts_import_row_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_row_zero_skipped
import kotlin.math.abs
import kotlin.math.floor

/** One transaction as Actual reads it from a CAMT entry, or from one payment of a batch entry. */
private class CamtRow(
    val date: String?,
    val amount: Double?,
    val payee: String?,
    val notes: String?,
    val id: String? = null,
)

/** A CAMT.053 (or .052, .054) file, read as Actual's `xmlCAMT2json` reads it. */
internal fun parseCamt(content: String): StatementParseResult {
    val rows = camtRows(content)
    var skipped = 0
    var firstSkippedReason: UiText? = null
    val ids = StatementImportIds()
    val transactions =
        rows.mapIndexedNotNull { index, row ->
            val rowNumber = index + 1
            val amount = row.amount?.let(::camtHundredths)
            if (row.date == null || amount == null || amount == 0L) {
                skipped++
                if (firstSkippedReason == null) {
                    firstSkippedReason =
                        if (amount == 0L) {
                            uiText(Res.string.accounts_import_row_zero_skipped, rowNumber)
                        } else {
                            statementImportRowFailure(rowNumber, StatementImportParseException(Res.string.accounts_import_row_unreadable))
                        }
                }
                return@mapIndexedNotNull null
            }
            val payee = (row.payee ?: "Imported transaction").take(200)
            StatementImportDraft(
                date = row.date,
                amountMinor = amount,
                payeeName = payee,
                notes = row.notes?.take(500),
                hashId = ids.next(row.date, amount, payee),
                bankId = row.id,
                rowNumber = rowNumber,
                savedId = row.id,
            )
        }
    return StatementParseResult(transactions, skipped, firstSkippedReason)
}

/** Reads one entry at a time, and stops once there are more rows than an import takes. */
private fun camtRows(content: String): List<CamtRow> {
    val rows = mutableListOf<CamtRow>()
    try {
        val reader = XmlReader(content)
        while (rows.size <= MAX_STATEMENT_IMPORT_ROWS) {
            val event = reader.next()
            if (event == XmlReader.Event.DONE) break
            if (event == XmlReader.Event.START && reader.name == "Ntry") {
                val remaining = MAX_STATEMENT_IMPORT_ROWS + 1 - rows.size
                rows += entryRows(XmlNode.read(reader), remaining)
            }
        }
    } catch (_: XmlFormatException) {
        throw StatementImportParseException(Res.string.accounts_import_damaged)
    }
    return rows
}

private fun entryRows(
    entry: XmlNode,
    maxRows: Int,
): List<CamtRow> {
    val debit = entry.value("CdtDbtInd") == "DBIT"
    val date = entry.first("ValDt")?.let(::camtDate) ?: entry.first("BookgDt")?.let(::camtDate)
    // Actual sees no payments in an entry that has its details in several blocks.
    val details =
        entry
            .all("NtryDtls")
            .singleOrNull()
            ?.all("TxDtls")
            .orEmpty()
    // A batch is split only when every payment says its own amount, so none of the entry's total is lost.
    val batch = details.size > 1
    val sign = if (debit) -1 else 1
    return if (batch && details.all { detailAmount(it) != null }) {
        details.take(maxRows).map { CamtRow(date, detailAmount(it)?.times(sign), partyName(it, debit), remittance(it)) }
    } else {
        listOf(wholeEntry(entry, details.singleOrNull(), debit, date))
    }
}

private fun wholeEntry(
    entry: XmlNode,
    detail: XmlNode?,
    debit: Boolean,
    date: String?,
): CamtRow {
    val information = entry.value("AddtlNtryInf")
    val payee = detail?.let { partyName(it, debit) } ?: information
    var notes = detail?.let(::remittance) ?: information?.takeIf { it != payee }
    if (payee == null && notes == null) notes = entry.value("NtryRef")
    if (payee != null && notes != null && notes in payee) notes = null
    val amount = camtNumber(entry.value("Amt"))
    return CamtRow(date, amount?.times(if (debit) -1 else 1), payee, notes, entry.value("AcctSvcrRef"))
}

private fun XmlNode.value(tag: String): String? = first(tag)?.text?.ifEmpty { null }

private val isoDay = Regex("""^\d{4}-\d{2}-\d{2}""")

private fun camtDate(node: XmlNode): String? {
    val text = (if (node.first("DtTm") != null) node.value("DtTm") else node.value("Dt")) ?: return null
    val day = isoDay.find(text)?.value ?: return null
    return runCatching { parseStatementDate(day, StatementDateOrder.MONTH_DAY_YEAR) }.getOrNull()
}

private val decimalNumber = Regex("""^\s*[+-]?(\d+(\.\d*)?|\.\d+)\s*$""")

private fun camtNumber(text: String?): Double? = text?.takeIf(decimalNumber::matches)?.trim()?.toDouble()

private fun detailAmount(detail: XmlNode): Double? {
    val first = detail.descendants("Amt").firstOrNull()
    return camtNumber(first?.text)
}

/** Actual's `amountToInteger`; null for more than it can hold exactly. */
private fun camtHundredths(amount: Double): Long? = floor(amount * HUNDREDTHS + ROUND_HALF).takeIf { abs(it) < MAX_EXACT_INTEGER }?.toLong()

private const val MAX_EXACT_INTEGER = 9.0e15
private const val HUNDREDTHS = 100
private const val ROUND_HALF = 0.5

/** The other side of the payment: the creditor of money going out, the debtor of money coming in. */
private fun partyName(
    detail: XmlNode,
    debit: Boolean,
): String? {
    val side = if (debit) "Cdtr" else "Dbtr"
    val party = detail.all("RltdPties").singleOrNull()?.first(side) ?: return null
    val name = party.descendants("Nm").firstOrNull()
    return name?.text?.ifEmpty { null }
}

private fun remittance(detail: XmlNode): String? =
    detail
        .all("RmtInf")
        .singleOrNull()
        ?.all("Ustrd")
        ?.joinToString(" ") { it.text }
        ?.ifEmpty { null }
