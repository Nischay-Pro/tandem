package app.tandemforactual.ui.core.automation

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_wallet_amount
import app.tandemforactual.ui.generated.resources.automation_wallet_card
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull

/**
 * Which account each Apple Wallet card's payments go to, per budget, so a tap-to-pay automation that only knows the
 * card's name lands in the right account. Kept in the app preferences as `{budgetId: {card: accountId}}`.
 */
object WalletCards {
    const val PREFERENCE = "walletCardAccounts"

    fun decode(text: String?): Map<String, Map<String, String>> {
        val root = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyMap()
        return root
            .mapNotNull { (budgetId, cards) ->
                val pairs =
                    (cards as? JsonObject)?.mapNotNull { (card, account) ->
                        (account as? JsonPrimitive)?.contentOrNull?.let { card to it }
                    }
                pairs?.takeIf { it.isNotEmpty() }?.let { budgetId to it.toMap() }
            }.toMap()
    }

    fun encode(cards: Map<String, Map<String, String>>): String =
        buildJsonObject {
            cards.filterValues { it.isNotEmpty() }.forEach { (budgetId, accounts) ->
                put(budgetId, buildJsonObject { accounts.forEach { (card, account) -> put(card, JsonPrimitive(account)) } })
            }
        }.toString()

    /** The account [card] is mapped to in [budgetId], matching the card's name without regard to case or spacing. */
    fun accountFor(
        cards: Map<String, Map<String, String>>,
        budgetId: String,
        card: String?,
    ): String? {
        val name = card?.let(::cardKey)?.takeIf(String::isNotEmpty) ?: return null
        return cards[budgetId]?.entries?.firstOrNull { cardKey(it.key) == name }?.value
    }

    /** [cards] with [card] mapped to [accountId] in [budgetId], or unmapped when [accountId] is null. */
    fun withCard(
        cards: Map<String, Map<String, String>>,
        budgetId: String,
        card: String,
        accountId: String?,
    ): Map<String, Map<String, String>> {
        val kept = cards[budgetId].orEmpty().filterKeys { cardKey(it) != cardKey(card) }
        val next = if (accountId == null || card.isBlank()) kept else kept + (card.trim() to accountId)
        return cards - budgetId + (budgetId to next)
    }

    private fun cardKey(card: String): String = card.trim().replace(WHITESPACE, " ").lowercase()
}

/** What a tap-to-pay automation adds: the Wallet amount as money out, in the account linked to [card], at [merchant]. */
fun cardPaymentInput(
    preferences: Map<String, String>,
    budgetId: String,
    amount: String?,
    merchant: String?,
    card: String?,
): AutomationTransactionInput {
    val plain =
        walletAmountText(amount)
            ?: throw AutomationException(AutomationErrorCode.AMOUNT, uiText(Res.string.automation_wallet_amount))
    val account =
        WalletCards.accountFor(WalletCards.decode(preferences[WalletCards.PREFERENCE]), budgetId, card)
            ?: throw AutomationException(AutomationErrorCode.ACCOUNT, uiText(Res.string.automation_wallet_card))
    return AutomationTransactionInput(
        amount = plain,
        payee = merchant,
        account = account,
        amountFormat = AutomationAmountFormat.PLAIN,
    )
}

private val WHITESPACE = Regex("""\s+""")
private val AMOUNT_CHARACTERS = Regex("""[^0-9.,]""")

/**
 * A Wallet automation's amount, such as "$4.50", "1.234,56 €" or "₹1,234", as money-out plain text like "-4.50". The
 * last separator is the decimal mark only when one or two digits follow it; null when there's no amount.
 */
fun walletAmountText(text: String?): String? {
    val kept = text?.replace(AMOUNT_CHARACTERS, "")?.trim('.', ',').orEmpty()
    if (kept.none(Char::isDigit)) return null
    val mark = kept.indexOfLast { it == '.' || it == ',' }
    val fraction = if (mark >= 0) kept.substring(mark + 1) else ""
    val decimal = mark >= 0 && fraction.length in 1..2
    val whole = (if (decimal) kept.substring(0, mark) else kept).filter(Char::isDigit).trimStart('0').ifEmpty { "0" }
    val amount = if (decimal) "$whole.$fraction" else whole
    return if (amount.all { it == '0' || it == '.' }) null else "-$amount"
}
