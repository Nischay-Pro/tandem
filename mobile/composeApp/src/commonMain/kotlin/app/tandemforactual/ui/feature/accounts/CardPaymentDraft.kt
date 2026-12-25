package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.CardPaymentMatches
import app.tandemforactual.ui.core.state.readSaved

/** Which card is being paid, from where, how much, and whether an existing payment is taken over. */
internal class CardPaymentDraft {
    var cardId by mutableStateOf("")
    var fundingId by mutableStateOf("")
    var amountText by mutableStateOf("")
    var date by mutableStateOf("")
    var matches by mutableStateOf<CardPaymentMatches?>(null)
    var useMatches by mutableStateOf(true)
    var started = false

    /** Whether the look for a payment bank sync already added has run for what is entered; Pay waits for it. */
    var lookedUp by mutableStateOf(false)

    companion object {
        val Saver: Saver<CardPaymentDraft, Any> =
            Saver(
                save = { listOf(it.cardId, it.fundingId, it.amountText, it.date, it.useMatches, it.started) },
                restore = { saved ->
                    readSaved(saved) {
                        val draft = CardPaymentDraft()
                        draft.cardId = string()
                        draft.fundingId = string()
                        draft.amountText = string()
                        draft.date = string()
                        draft.useMatches = bool()
                        draft.started = bool()
                        draft
                    }
                },
            )
    }

    fun start(
        cardId: String,
        sources: List<Pair<String, String>>,
        today: String,
    ) {
        this.cardId = cardId
        fundingId = sources.firstOrNull()?.first.orEmpty()
        amountText = ""
        date = today
        matches = null
        useMatches = true
    }
}
