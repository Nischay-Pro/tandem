package app.tandemforactual.ui.feature.transactions.receipt

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_list_comma
import app.tandemforactual.ui.generated.resources.transactions_receipt_part_date
import app.tandemforactual.ui.generated.resources.transactions_receipt_part_payee
import app.tandemforactual.ui.generated.resources.transactions_receipt_part_total
import app.tandemforactual.ui.generated.resources.transactions_receipt_partly_read
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

internal enum class ReceiptPart(
    val label: StringResource,
) {
    TOTAL(Res.string.transactions_receipt_part_total),
    PAYEE(Res.string.transactions_receipt_part_payee),
    DATE(Res.string.transactions_receipt_part_date),
}

/** Which parts of the form a scan filled in and which it left alone, the payee counting only when it matched one of the budget's. */
internal fun receiptPartsRead(
    receipt: ScannedReceipt,
    payeeFilled: Boolean,
): Pair<List<ReceiptPart>, List<ReceiptPart>> =
    ReceiptPart.entries.partition { part ->
        when (part) {
            ReceiptPart.TOTAL -> receipt.amountMinor != null
            ReceiptPart.PAYEE -> payeeFilled
            ReceiptPart.DATE -> receipt.date != null
        }
    }

/** What was found and what is still to fill in, or null when the scan read all of it. */
internal suspend fun receiptReadSummary(
    found: List<ReceiptPart>,
    missing: List<ReceiptPart>,
): String? {
    if (missing.isEmpty() || found.isEmpty()) return null

    suspend fun names(parts: List<ReceiptPart>) =
        parts.map { getString(it.label) }.reduce { joined, next -> getString(Res.string.session_list_comma, joined, next) }
    return getString(Res.string.transactions_receipt_partly_read, names(found), names(missing))
}
