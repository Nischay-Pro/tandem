@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.data.planning.ForeignAmountNote
import app.tandemforactual.data.planning.ForeignFeeSplit
import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.data.planning.foreignTransactionFeeMinor
import app.tandemforactual.data.planning.notesWithForeignAmount
import app.tandemforactual.data.planning.parseForeignAmountNote
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.foreignFeeTerms
import app.tandemforactual.ui.core.format.storedHundredths
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.foreign_fee_label
import app.tandemforactual.ui.generated.resources.foreign_fee_title
import org.jetbrains.compose.resources.stringResource

/** A transaction's foreign transaction fee as the editor first holds it, for [ForeignAmountEntry]. */
internal data class ForeignFeeEntry(
    val minor: Long = 0L,
    val text: String? = null,
    val label: String? = null,
    val fixed: Boolean = false,
    val split: ForeignFeeSplit = ForeignFeeSplit.UNSET,
)

/** The card's foreign transaction fee on [converted] (the account's minor units) for spending, in hundredths; zero for anything else. */
internal fun ForeignAmountEntry.cardFeeMinor(
    converted: Long?,
    account: TransactionCurrency,
    transactionType: String,
): Long {
    val card = cardFee?.takeIf { it.charges } ?: return 0L
    if (converted == null || converted <= 0L || transactionType != SPENDING) return 0L
    val percent = foreignTransactionFeeMinor(converted, card.percentBasisPoints, 0L)
    return (storedHundredths(percent, account.digits) ?: 0L) + card.flatMinor
}

/** Whether the editor shows the fee: there is one, or the card charges one on spending. */
internal fun ForeignAmountEntry.showsFee(transactionType: String): Boolean =
    feeMinor > 0L || (cardFee?.charges == true && transactionType == SPENDING)

/** The note kept with the transaction: the foreign amount at [rate], and the fee with its name. */
internal fun ForeignAmountEntry.foreignNote(
    foreign: String,
    rate: String,
    account: TransactionCurrency,
): ForeignAmountNote = ForeignAmountNote(foreign, amountMinor, rate, account.code, feeMinor, feeLabel ?: defaultFeeLabel)

/** The person typed the fee; the amount charged follows, and the card's terms no longer change it. */
internal fun ForeignAmountEntry.typeFee(
    text: String,
    state: AppState,
    account: TransactionCurrency,
) {
    feeText = text
    feeMinor = state.parseAmountMinorUnits(text)?.coerceAtLeast(0L) ?: 0L
    feeFixed = true
    applyTo(state, account)
}

/** The person renamed the fee for this transaction. */
internal fun ForeignAmountEntry.typeFeeLabel(
    text: String,
    state: AppState,
) {
    val label = text.take(MAX_FEE_LABEL_LENGTH)
    feeLabel = label
    val note = parseForeignAmountNote(state.transactionNotes) ?: return
    state.transactionNotes = notesWithForeignAmount(state.transactionNotes, note.copy(feeLabel = label))
}

/** How this transaction records the fee: its own choice, else the card's. */
internal val ForeignAmountForm.feeSplit: ForeignFeeSplit
    get() = entry.splitOverride.takeIf { it != ForeignFeeSplit.UNSET } ?: entry.cardFee?.split ?: ForeignFeeSplit.UNSET

/** The fee's usual name, such as “Foreign transaction fee · 3%”. */
@Composable
internal fun defaultForeignFeeLabel(
    state: AppState,
    card: ForeignTransactionFee?,
    currency: String,
): String {
    val title = stringResource(Res.string.foreign_fee_title)
    val terms = card?.let { state.foreignFeeTerms(it, currency) }.orEmpty()
    return if (terms.isEmpty()) title else stringResource(Res.string.foreign_fee_label, title, terms)
}

/** Works the foreign transaction fee out again when its terms, its name, the account or the transaction type change. */
@Composable
internal fun ForeignFeeEffect(
    state: AppState,
    form: ForeignAmountForm,
) {
    val entry = form.entry
    val account = form.account
    LaunchedEffect(entry, entry.cardFee, entry.defaultFeeLabel, account, state.transactionType) {
        if (!entry.feeFixed && entry.foreignTo(account) != null) entry.applyTo(state, account)
    }
}

private const val MAX_FEE_LABEL_LENGTH = 80
