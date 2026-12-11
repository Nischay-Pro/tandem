package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.convertAtRate
import app.tandemforactual.data.planning.currencyMinorDigits
import app.tandemforactual.data.planning.exchangeRate
import app.tandemforactual.data.planning.notesWithForeignAmount
import app.tandemforactual.data.planning.parseForeignAmountNote
import app.tandemforactual.data.planning.rateFromCharged
import app.tandemforactual.ui.core.format.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.budgetCurrencyCode
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.format.typedAmountDigits
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.design.inputs.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.design.inputs.transactionAmountInputMagnitude
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_largest_amount

/** The currency the transaction's account is kept in, and how many decimals its amounts are saved with. */
internal data class TransactionCurrency(
    val code: String,
    val digits: Int,
)

internal fun TandemMobileSession.transactionCurrency(state: AppState): TransactionCurrency {
    val budget = state.budgetCurrencyCode
    val account = planning.accountCurrencies[state.newTransactionAccountId] ?: budget
    val digits = if (account == budget) state.amountFractionDigits else typedAmountDigits(currencyMinorDigits(account))
    return TransactionCurrency(account, digits)
}

/** Where the rate in the editor came from. */
internal enum class RateOrigin { NONE, FETCHED, SAVED, TYPED, CHARGED, KEPT }

/** How looking up a rate went, so the editor can say why the person has to type it. */
internal enum class RateLookup { IDLE, LOADING, OFF, OFFLINE, FAILED }

/**
 * An amount typed in another currency than the account's: the typed amount in that currency's minor units, the rate
 * as typed or found, and where the rate came from. The transaction's own amount and notes follow from it.
 */
internal class ForeignAmountEntry(
    currency: String? = null,
    amountMinor: Long = 0L,
    rateText: String = "",
    origin: RateOrigin = RateOrigin.NONE,
    rateKey: String = "",
    rateDate: String = "",
    foundRate: String = "",
    foundOrigin: RateOrigin = RateOrigin.NONE,
    fee: ForeignFeeEntry = ForeignFeeEntry(),
) {
    var currency by mutableStateOf(currency)
    var amountMinor by mutableStateOf(amountMinor)
    var rateText by mutableStateOf(rateText)
    var origin by mutableStateOf(origin)

    /** The currencies and day the fetched or saved rate is for. */
    var rateKey by mutableStateOf(rateKey)

    /** The day the fetched or saved rate is from. */
    var rateDate by mutableStateOf(rateDate)

    /** The fetched or saved rate for [rateKey], kept so the person can go back to it after typing their own. */
    var foundRate by mutableStateOf(foundRate)
    var foundOrigin by mutableStateOf(foundOrigin)
    var lookup by mutableStateOf(RateLookup.IDLE)
    var lookupRequests by mutableStateOf(0)
    var pickerOpen by mutableStateOf(false)

    /** Whether the editor is asking the person for the rate, and whether a save was stopped for lack of one. */
    var rateRequested by mutableStateOf(false)
    var saveBlocked by mutableStateOf(false)

    /** The foreign transaction fee the card adds, in the hundredths Actual stores, in the account's currency. */
    var feeMinor by mutableStateOf(fee.minor)

    /** The fee as the person typed it; null shows [feeMinor]. */
    var feeText by mutableStateOf(fee.text)

    /** The fee's name as the person typed it; null uses [defaultFeeLabel]. */
    var feeLabel by mutableStateOf(fee.label)

    /** True once the fee was typed or kept from the saved transaction, so the card's terms no longer set it. */
    var feeFixed by mutableStateOf(fee.fixed)

    /** How this transaction records the fee; [ForeignFeeSplit.UNSET] follows the card. */
    var splitOverride by mutableStateOf(fee.split)

    /** The card's terms and the fee's usual name, read by the form on each composition. */
    var cardFee: ForeignTransactionFee? = null
    var defaultFeeLabel: String = ""

    val digits: Int get() = currencyMinorDigits(currency.orEmpty())

    fun foreignTo(account: TransactionCurrency): String? = currency?.takeIf { it != account.code }

    companion object {
        val Saver: Saver<ForeignAmountEntry, Any> =
            listSaver(
                save = {
                    listOf(
                        it.currency,
                        it.amountMinor,
                        it.rateText,
                        it.origin.name,
                        it.rateKey,
                        it.rateDate,
                        it.foundRate,
                        it.foundOrigin.name,
                        it.feeMinor,
                        it.feeText,
                        it.feeLabel,
                        it.feeFixed,
                        it.splitOverride.name,
                    )
                },
                restore = {
                    ForeignAmountEntry(
                        it[0] as String?,
                        it[1] as Long,
                        it[2] as String,
                        RateOrigin.valueOf(it[3] as String),
                        it[4] as String,
                        it[5] as String,
                        it[6] as String,
                        RateOrigin.valueOf(it[7] as String),
                        ForeignFeeEntry(
                            it[8] as Long,
                            it[9] as String?,
                            it[10] as String?,
                            it[11] as Boolean,
                            ForeignFeeSplit.valueOf(it[12] as String),
                        ),
                    )
                },
            )

        /** The entry for a transaction whose notes may already hold an amount in another currency. */
        fun fromNotes(notes: String): ForeignAmountEntry =
            parseForeignAmountNote(notes)?.let { note ->
                val fee = ForeignFeeEntry(note.feeMinor, label = note.feeLabel.takeIf { it.isNotEmpty() }, fixed = true)
                ForeignAmountEntry(note.currency, note.amountMinor, note.rate, RateOrigin.KEPT, fee = fee)
            } ?: ForeignAmountEntry()
    }
}

@Composable
internal fun rememberForeignAmountEntry(
    state: AppState,
    vararg keys: Any?,
): ForeignAmountEntry = rememberSaveable(*keys, saver = ForeignAmountEntry.Saver) { ForeignAmountEntry.fromNotes(state.transactionNotes) }

internal fun rateKeyFor(
    foreign: String,
    account: String,
    date: String,
): String = "$foreign>$account@$date"

/** Sets the transaction's amount from the foreign amount and rate, and keeps both in its notes. */
internal fun ForeignAmountEntry.applyTo(
    state: AppState,
    account: TransactionCurrency,
) {
    val foreign = foreignTo(account)
    if (foreign == null) {
        state.transactionNotes = notesWithForeignAmount(state.transactionNotes, null)
        return
    }
    val rate = exchangeRate(rateText)
    val converted = rate?.let { convertAtRate(amountMinor, digits, it, account.digits) }
    if (!feeFixed) {
        feeMinor = cardFeeMinor(converted, account, state.transactionType)
        feeText = null
    }
    val hundredths =
        converted
            ?.let { storedHundredths(it, account.digits) }
            ?.let { it + feeMinor }
            ?.takeIf { it <= MAX_TRANSACTION_AMOUNT_MINOR_UNITS }
    state.transactionAmount = state.formatAmount(hundredths ?: 0L)
    val complete = rate != null && hundredths != null && amountMinor > 0
    val note = rate?.takeIf { complete }?.let { foreignNote(foreign, it, account) }
    state.transactionNotes = notesWithForeignAmount(state.transactionNotes, note)
}

/** The person typed the rate. */
internal fun ForeignAmountEntry.typeRate(
    text: String,
    state: AppState,
    account: TransactionCurrency,
) {
    rateText = text.take(MAX_RATE_LENGTH)
    origin = RateOrigin.TYPED
    lookup = RateLookup.IDLE
    applyTo(state, account)
}

/** The person typed the amount their account was charged; the rate follows from it. */
internal fun ForeignAmountEntry.typeCharged(
    text: String,
    state: AppState,
    account: TransactionCurrency,
) {
    state.transactionAmount = text
    val foreign = foreignTo(account) ?: return
    val charged = state.parseAmountMinorUnits(text)?.let { convertAtRate(it - feeMinor, STORED_AMOUNT_DIGITS, "1", account.digits) }
    val rate = charged?.let { rateFromCharged(amountMinor, digits, it, account.digits) }
    origin = RateOrigin.CHARGED
    lookup = RateLookup.IDLE
    if (rate != null) rateText = rate
    val note = rate?.let { foreignNote(foreign, it, account) }
    state.transactionNotes = notesWithForeignAmount(state.transactionNotes, note)
}

/** A rate fetched or saved for [key], used unless the person typed one meanwhile. */
internal fun ForeignAmountEntry.useRate(
    rate: String,
    found: RateOrigin,
    key: String,
    date: String,
) {
    foundRate = rate
    foundOrigin = found
    rateKey = key
    rateDate = date
    if (origin == RateOrigin.TYPED || origin == RateOrigin.CHARGED || origin == RateOrigin.KEPT) return
    rateText = rate
    origin = found
}

/** Goes back to the fetched or saved rate after the person typed their own, and converts the amount with it again. */
internal fun ForeignAmountEntry.useFoundRate(
    state: AppState,
    account: TransactionCurrency,
) {
    if (foundOrigin == RateOrigin.NONE) return
    rateText = foundRate
    origin = foundOrigin
    lookup = RateLookup.IDLE
    applyTo(state, account)
}

/** Forgets the fetched or saved rate, which no longer fits the transaction. */
internal fun ForeignAmountEntry.forgetFoundRate() {
    foundRate = ""
    foundOrigin = RateOrigin.NONE
    rateKey = ""
    rateDate = ""
}

/** Switches the amount to [code], keeping the number typed so far; the card's foreign transaction fee applies again. */
internal fun ForeignAmountEntry.choose(
    code: String,
    state: AppState,
    account: TransactionCurrency,
) {
    pickerOpen = false
    val typed = if (foreignTo(account) != null) amountMinor to digits else domesticAmount(state, account) to account.digits
    val next = code.takeIf { it != account.code }
    if (next == currency) return
    currency = next
    feeFixed = false
    feeLabel = null
    amountMinor = rescaled(typed.first, typed.second, digits)
    rateText = ""
    origin = RateOrigin.NONE
    forgetFoundRate()
    lookup = RateLookup.IDLE
    lookupRequests++
    if (next == null) {
        state.transactionAmount =
            state.formatAmount(storedHundredths(rescaled(typed.first, typed.second, account.digits), account.digits) ?: 0L)
    }
    applyTo(state, account)
}

/** Looks the rate up again, replacing one the person typed. */
internal fun ForeignAmountEntry.lookUpAgain() {
    origin = RateOrigin.NONE
    rateKey = ""
    lookupRequests++
}

/** What the keypad types into while the amount is in another currency. */
internal fun ForeignAmountEntry.amountTarget(
    state: AppState,
    account: TransactionCurrency,
): AmountTarget =
    AmountTarget(
        digits,
        read = { amountMinor },
        write = {
            amountMinor = transactionAmountInputMagnitude(it)
            if (origin == RateOrigin.CHARGED) origin = RateOrigin.TYPED
            applyTo(state, account)
        },
        largestAmountMessage = {
            uiText(
                Res.string.transactions_largest_amount,
                "${currency.orEmpty()} ${state.formatForeignAmount(MAX_TRANSACTION_AMOUNT_MINOR_UNITS, digits)}",
            )
        },
    )

/** [minorUnits] with [digits] decimals, grouped and with the decimal separator the budget uses. */
internal fun AppState.formatForeignAmount(
    minorUnits: Long,
    digits: Int,
): String {
    var scale = 1L
    repeat(digits) { scale *= 10 }
    val whole = formatInteger(minorUnits / scale)
    if (digits == 0) return whole
    val separator = formatAmount(1).firstOrNull { !it.isDigit() } ?: '.'
    return "$whole$separator${(minorUnits % scale).toString().padStart(digits, '0')}"
}

private fun domesticAmount(
    state: AppState,
    account: TransactionCurrency,
): Long =
    transactionAmountInputMagnitude(state.parseAmountMinorUnits(state.transactionAmount))
        .let { convertAtRate(it, STORED_AMOUNT_DIGITS, "1", account.digits) ?: 0L }

private fun rescaled(
    amountMinor: Long,
    fromDigits: Int,
    toDigits: Int,
): Long = transactionAmountInputMagnitude(convertAtRate(amountMinor, fromDigits, "1", toDigits))

private const val MAX_RATE_LENGTH = 20
