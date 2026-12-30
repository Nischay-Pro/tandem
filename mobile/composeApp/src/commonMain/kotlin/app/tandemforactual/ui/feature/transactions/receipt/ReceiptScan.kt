package app.tandemforactual.ui.feature.transactions.receipt
import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.core.DECIMAL_BASE
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.SharedTransactionText
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.matchAccountByDigits
import app.tandemforactual.ui.core.format.matchSharedPayee
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.suggestedCategoryForPayee
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.unlinkReplacedEntry
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_duplicate_reference
import app.tandemforactual.ui.generated.resources.transactions_duplicate_reference_on

internal data class ReceiptScanResult(
    val lines: List<String>?,
    val errorMessage: String? = null,
    val photo: ByteArray? = null,
)

internal class ReceiptScanner(
    val canTakePhoto: Boolean,
    val takePhoto: () -> Unit,
    val choosePhoto: () -> Unit,
    val readPhoto: (reference: String) -> Unit = {},
)

/**
 * Opens the camera or photo library and reads the chosen receipt's text on the device unless [readText] is false. With
 * [photo] settings it also hands back the receipt as a JPEG small enough to keep; without them the photo is dropped.
 */
@Composable
internal expect fun rememberReceiptScanner(
    readText: Boolean = true,
    photo: ReceiptPhotoSettings? = null,
    onStarted: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit,
    onResult: (ReceiptScanResult) -> Unit,
): ReceiptScanner

/** Fills the new transaction from shared bank or payment text: amount, direction, payee, date and the account it names. */
internal suspend fun fillFromSharedText(
    state: AppState,
    mobileSession: TandemMobileSession,
    shared: SharedTransactionText,
    accounts: List<Pair<String, String>>,
) {
    matchAccountByDigits(shared.accountDigits, accounts)?.let { (id, name) ->
        state.newTransactionAccountId = id
        state.transactionAccount = name
    }
    val date = shared.dateText?.let { receiptDate(listOf(it), platformTodayIsoDate()) }
    fillNewTransaction(state, mobileSession, shared.amountMinor, shared.payeeHint, date, shared.isIncome, shared.original)
    val reference = shared.reference ?: return
    state.transactionNotes = notesWithReference(state.transactionNotes, reference)
    val known =
        mobileSession.transactionRecords
            .filterNot { it.localDeleted || it.remoteDeleted }
            .map { record ->
                val body = record.recordBody()
                KnownPayment(record.recordDate, body?.stringValue(NOTES_FIELD), body?.stringValue(IMPORTED_ID_FIELD))
            }
    findByReference(reference, known)?.let { match ->
        mobileSession.reportTransactionWriteMessage(
            match.date?.let { uiText(Res.string.transactions_duplicate_reference_on, reference, it) }
                ?: uiText(Res.string.transactions_duplicate_reference, reference),
        )
    }
}

/**
 * Fills the new transaction from a shared order: total, date and merchant. A total in another currency than the budget's
 * goes to the notes instead of the amount; that total, like "USD 67.39", is returned so the person can be told.
 */
internal suspend fun fillFromOrder(
    state: AppState,
    mobileSession: TandemMobileSession,
    order: SharedOrder,
): String? {
    val settings = state.budgetDisplaySettings
    val budgetCurrency = settings?.currencyCode?.uppercase()?.takeIf { it.isNotBlank() }
    val foreign = order.currency?.takeIf { budgetCurrency != null && it != budgetCurrency }
    val amount = order.totalMinor?.takeIf { foreign == null }
    fillNewTransaction(state, mobileSession, amount, order.merchant, order.date)
    val total = order.totalMinor
    if (total == null || foreign == null) return null
    val foreignTotal = "$foreign ${total / 100}.${(total % 100).toString().padStart(2, '0')}"
    state.transactionNotes = listOf(state.transactionNotes, foreignTotal).filter(String::isNotBlank).joinToString(" · ").take(MAX_NOTES)
    return foreignTotal
}

/** An amount read in hundredths, in the minor units of a currency with [fractionDigits] decimals, rounding half up. */
internal fun hundredthsToMinor(
    hundredths: Long,
    fractionDigits: Int,
): Long {
    var minor = hundredths
    repeat((fractionDigits - STORED_AMOUNT_DIGITS).coerceAtLeast(0)) { minor *= DECIMAL_BASE }
    repeat((STORED_AMOUNT_DIGITS - fractionDigits).coerceIn(0, STORED_AMOUNT_DIGITS)) { minor = (minor + DECIMAL_BASE / 2) / DECIMAL_BASE }
    return minor
}

/** A saved transaction's date and the fields a payment reference can be kept in. */
internal data class KnownPayment(
    val date: String?,
    val notes: String?,
    val importedId: String?,
)

/** The saved transaction that already carries [reference], so the same payment isn't added twice. */
internal fun findByReference(
    reference: String?,
    known: List<KnownPayment>,
): KnownPayment? {
    val ref = reference?.trim()?.takeIf { it.length >= MIN_REFERENCE } ?: return null
    return known.firstOrNull { it.importedId == ref || it.notes?.contains(ref) == true }
}

/** Notes that keep the payment's reference, so a later share of the same message can be recognised. */
internal fun notesWithReference(
    notes: String,
    reference: String,
): String =
    when {
        reference in notes -> notes
        notes.isBlank() -> "Ref $reference"
        else -> "Ref $reference · $notes"
    }.take(MAX_NOTES)

private const val MIN_REFERENCE = 6
private const val MAX_NOTES = 200

/** Fills the new transaction from what was read, matching the payee to an existing one and suggesting its usual category. */
internal suspend fun fillNewTransaction(
    state: AppState,
    mobileSession: TandemMobileSession,
    amountMinor: Long?,
    payeeHint: String?,
    date: String? = null,
    isIncome: Boolean = false,
    unmatchedNote: String? = payeeHint,
) {
    // A receipt that says nothing only adds its photo; anything read makes this another entry.
    if (listOfNotNull(amountMinor, payeeHint, date, unmatchedNote).isNotEmpty()) state.unlinkReplacedEntry()
    amountMinor?.let { state.transactionAmount = state.formatAmount(it) }
    if (isIncome) state.transactionType = INCOME
    date?.let { state.transactionDate = it }
    val payees = mobileSession.payeeRecords.mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
    val payee = matchSharedPayee(payeeHint, payees)
    if (payee == null) {
        if (unmatchedNote != null && state.transactionNotes.isBlank()) state.transactionNotes = unmatchedNote.take(MAX_NOTES)
        return
    }
    state.newTransactionPayeeId = payee.first
    state.transactionPayee = payee.second
    mobileSession.budgetEdits.suggestedCategoryForPayee(state.selectedBudgetId, payee.first)?.let { categoryId ->
        mobileSession.categoryRecords.firstOrNull { it.recordId == categoryId }?.recordName()?.let { name ->
            state.newTransactionCategoryId = categoryId
            state.transactionCategory = name
        }
    }
}
