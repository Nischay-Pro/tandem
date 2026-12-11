package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.ForeignTransactionFee
import app.tandemforactual.ui.core.state.AppState

/** A percentage in basis points as typed, such as 300 as “3%” and 275 as “2.75%”. */
internal fun foreignFeePercentText(basisPoints: Int): String {
    val fraction = (basisPoints % 100).toString().padStart(2, '0').trimEnd('0')
    return if (fraction.isEmpty()) "${basisPoints / 100}%" else "${basisPoints / 100}.$fraction%"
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
