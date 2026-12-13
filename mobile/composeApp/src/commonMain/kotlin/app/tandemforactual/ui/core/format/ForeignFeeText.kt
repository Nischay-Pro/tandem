package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.ui.core.format.NumberUnits.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.state.AppState

/** A percentage in basis points as typed, such as 300 as “3%” and 275 as “2.75%”. */
internal fun foreignFeePercentText(basisPoints: Int): String {
    val fraction = (basisPoints % BASIS_POINTS_PER_PERCENT).toString().padStart(2, '0').trimEnd('0')
    return if (fraction.isEmpty()) "${basisPoints / BASIS_POINTS_PER_PERCENT}%" else "${basisPoints / BASIS_POINTS_PER_PERCENT}.$fraction%"
}

/** A card's foreign transaction fee terms, such as “3% + $0.50”; empty when it charges nothing. */
internal fun AppState.foreignFeeTerms(
    card: ForeignTransactionFee,
    currency: String?,
): String =
    listOfNotNull(
        foreignFeePercentText(card.percentBasisPoints).takeIf { card.percentBasisPoints > 0 },
        formatAccountMoney(card.flatMinor, currency).takeIf { card.flatMinor > 0 },
    ).joinToString(" + ")
