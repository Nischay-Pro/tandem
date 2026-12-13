package app.tandemforactual.ui.feature.transactions.components

import app.tandemforactual.data.planning.convertAtRate
import app.tandemforactual.data.planning.notesWithForeignAmount
import app.tandemforactual.data.planning.rateFromCharged
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.parseAmountMinorUnits

internal fun rateKeyFor(
    foreign: String,
    account: String,
    date: String,
): String = "$foreign>$account@$date"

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

/** Looks the rate up again, replacing one the person typed. */
internal fun ForeignAmountEntry.lookUpAgain() {
    origin = RateOrigin.NONE
    rateKey = ""
    lookupRequests++
}

private const val MAX_RATE_LENGTH = 20
