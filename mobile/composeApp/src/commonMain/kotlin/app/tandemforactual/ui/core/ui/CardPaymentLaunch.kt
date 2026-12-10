package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A card payment asked for away from the card's screen; the card's Payment readiness opens it once the screen shows. */
internal object CardPaymentLaunch {
    var accountId by mutableStateOf<String?>(null)
}

/** Open on-budget cards that owe something, the ones a payment can go to. */
internal fun payableCards(rows: List<CardReadinessRow>): List<CardReadinessRow> =
    rows.filter { !it.account.offBudget && (it.account.balanceMinor ?: 0) < 0 }
