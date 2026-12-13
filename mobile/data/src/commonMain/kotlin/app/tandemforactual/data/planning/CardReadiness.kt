package app.tandemforactual.data.planning

enum class CardStatus { CLEAR, COVERED, CARRYING, UNKNOWN }

/**
 * How ready a credit card is to be paid. [coveredMinor] is cash already set aside in funded categories and
 * [carriedMinor] is debt no category covers; both are null when the budget can't tell them apart.
 */
data class CardReadiness(
    val owedMinor: Long,
    val coveredMinor: Long?,
    val carriedMinor: Long?,
    val monthlyInterestMinor: Long?,
) {
    val status: CardStatus
        get() =
            when {
                owedMinor == 0L -> CardStatus.CLEAR
                carriedMinor == null -> CardStatus.UNKNOWN
                carriedMinor > 0 -> CardStatus.CARRYING
                else -> CardStatus.COVERED
            }

    operator fun plus(other: CardReadiness) =
        CardReadiness(
            owedMinor + other.owedMinor,
            coveredMinor?.let { mine -> other.coveredMinor?.let { mine + it } },
            carriedMinor?.let { mine -> other.carriedMinor?.let { mine + it } },
            listOfNotNull(monthlyInterestMinor, other.monthlyInterestMinor).takeIf { it.isNotEmpty() }?.sum(),
        )
}

object CardReadinessMath {
    /** A year's rate in basis points, spread over its months. */
    private const val BASIS_POINT_MONTHS = WHOLE_BASIS_POINTS.toLong() * MONTHS_PER_YEAR

    /**
     * Follows Actual's credit card guide: in an envelope budget every purchase from a funded category is covered, and
     * debt carried over sits in the card's own debt category as a negative balance. Without that category only a card
     * paid in full each month is known to be covered. Amounts are in the budget's currency.
     */
    fun readiness(
        balanceMinor: Long,
        envelope: Boolean,
        debtCategoryBalanceMinor: Long?,
        terms: DebtTerms?,
        today: String,
    ): CardReadiness {
        val owed = (-balanceMinor).coerceAtLeast(0)
        val paysInFull = terms?.paysInFull == true
        val carried =
            when {
                !envelope -> null
                debtCategoryBalanceMinor != null -> (-debtCategoryBalanceMinor).coerceIn(0, owed)
                paysInFull -> 0L
                else -> null
            }
        val interestOn = carried ?: if (paysInFull) 0L else owed
        val interest = terms?.let { aprOn(it, today) }?.let { monthlyInterest(interestOn, it) }
        return CardReadiness(owed, carried?.let { owed - it }, carried, interest)
    }

    /** The promotional rate while it lasts, otherwise the card's APR. */
    fun aprOn(
        terms: DebtTerms,
        today: String,
    ): Int? {
        val promo = terms.promoAprBasisPoints?.takeIf { terms.promoEndsOn?.let { today < it } == true }
        return promo ?: terms.aprBasisPoints
    }

    /** A month's interest on [balanceMinor] at [aprBasisPoints], rounded to the minor unit. */
    fun monthlyInterest(
        balanceMinor: Long,
        aprBasisPoints: Int,
    ): Long = (balanceMinor.coerceAtLeast(0) * aprBasisPoints + BASIS_POINT_MONTHS / 2) / BASIS_POINT_MONTHS

    fun total(cards: List<CardReadiness>): CardReadiness = cards.fold(CardReadiness(0, 0, 0, null), CardReadiness::plus)
}
