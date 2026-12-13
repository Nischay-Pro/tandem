package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.actual.CardPayment
import app.tandemforactual.data.actual.CardPaymentCandidate
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.session.nextDueDate

/** Where a suggested card payment amount comes from. */
internal enum class CardPaymentChoice { STATEMENT, BALANCE, SET_ASIDE }

internal data class CardPaymentSuggestion(
    val choice: CardPaymentChoice,
    val amountMinor: Long,
)

/**
 * The amounts worth paying: what's left of the latest statement, the whole balance, and what the budget has set aside
 * for the card's spending. Nothing to pay is left out, and an amount already offered isn't offered again.
 */
internal fun cardPaymentSuggestions(
    statementMinor: Long?,
    owedMinor: Long,
    setAsideMinor: Long?,
): List<CardPaymentSuggestion> =
    listOfNotNull(
        statementMinor?.let { CardPaymentSuggestion(CardPaymentChoice.STATEMENT, it) },
        CardPaymentSuggestion(CardPaymentChoice.BALANCE, owedMinor),
        setAsideMinor?.let { CardPaymentSuggestion(CardPaymentChoice.SET_ASIDE, it) },
    ).filter { it.amountMinor > 0 }.distinctBy { it.amountMinor }

/** The existing transaction the sheet names: the card's own payment first, else the paying account's. */
internal fun CardPaymentMatches.shown(): CardPaymentCandidate? = card ?: funding

/**
 * The payment to record, or null while it can't be made. Matches are kept only when the person wants them and they still
 * fit the chosen card, account and amount.
 */
internal fun cardPayment(
    cardId: String,
    fundingId: String,
    amountMinor: Long?,
    date: String,
    matches: CardPaymentMatches?,
    useMatches: Boolean,
): CardPayment? {
    val amount = amountMinor?.takeIf { it > 0 } ?: return null
    if (date.isBlank() || !areDistinctAccounts(cardId, fundingId)) return null
    val kept = matches?.takeIf { useMatches }
    return CardPayment(
        cardId,
        fundingId,
        amount,
        date,
        kept?.card?.takeIf { it.accountId == cardId && it.amount == amount }?.id,
        kept?.funding?.takeIf { it.accountId == fundingId && it.amount == -amount }?.id,
    )
}

private fun areDistinctAccounts(
    cardId: String,
    fundingId: String,
): Boolean = fundingId.isNotBlank() && cardId.isNotBlank() && cardId != fundingId

/** Where a quick date to pay on comes from. */
internal enum class CardPaymentDateChoice { TODAY, DUE }

/** When the card's next payment is due: from its statements when it has a closing day, else from its due day alone. */
internal fun cardPaymentDueDate(
    terms: DebtTerms?,
    latest: CardStatement?,
    cycle: CardCycle?,
    today: String,
): String? {
    val dueDay = terms?.dueDay ?: return null
    return if (terms.statementCloseDay != null) nextCardDue(latest, cycle, dueDay, today) else nextDueDate(dueDay, today)
}

/** Today, then the card's due date when it's known and still ahead, as the quick dates to pay on. */
internal fun cardPaymentDates(
    today: String,
    due: String?,
): List<Pair<CardPaymentDateChoice, String>> =
    listOfNotNull(
        CardPaymentDateChoice.TODAY to today,
        due?.takeIf { it > today }?.let { CardPaymentDateChoice.DUE to it },
    )
