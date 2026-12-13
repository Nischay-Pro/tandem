package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.planning.CardReadiness
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.state.LiveAccountSummary

/** One card's readiness in the budget's currency, or the currency that has no rate to get there. */
internal data class CardReadinessRow(
    val account: LiveAccountSummary,
    val terms: DebtTerms?,
    val readiness: CardReadiness?,
    val missingRate: String? = null,
    val envelope: Boolean = true,
)
