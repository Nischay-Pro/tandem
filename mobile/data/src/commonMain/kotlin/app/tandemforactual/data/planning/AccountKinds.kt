package app.tandemforactual.data.planning

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What an account is. Actual no longer stores this, so Tandem keeps the person's choice as planning data. */
enum class AccountKind(
    val key: String,
    val label: String,
    val owesMoney: Boolean,
) {
    BANK("bank", "Bank account", false),
    SAVINGS("savings", "Savings", false),
    CREDIT_CARD("credit_card", "Credit card", true),
    CASH("cash", "Cash", false),
    INVESTMENT("investment", "Investment", false),
    RETIREMENT("retirement", "Retirement", false),
    CRYPTO("crypto", "Crypto", false),
    LOAN("loan", "Loan", true),
    MORTGAGE("mortgage", "Mortgage", true),
    OTHER("other", "Other", false),
    ;

    /** Whether the account can hold stocks and funds, so it can track holdings and coins don't make it Crypto. */
    val holdsInvestments: Boolean get() = this == INVESTMENT || this == RETIREMENT

    companion object {
        fun fromKey(key: String?): AccountKind? = entries.firstOrNull { it.key == key }
    }
}

/** A credit card's network, as the person picked it; never read from card numbers. [iconSlug] names its bundled mark. */
enum class CardNetwork(
    val key: String,
    val label: String,
    val iconSlug: String,
) {
    VISA("visa", "Visa", "visa"),
    MASTERCARD("mastercard", "Mastercard", "mastercard"),
    AMEX("amex", "American Express", "american-express"),
    DISCOVER("discover", "Discover", "discover"),
    JCB("jcb", "JCB", "jcb"),
    DINERS("diners", "Diners Club", "diners-club"),
    ;

    companion object {
        fun fromKey(key: String?): CardNetwork? = entries.firstOrNull { it.key == key }
    }
}

/** The kind the person chose for one Actual account, and a credit card's network. */
data class AccountKindChoice(
    val accountId: String,
    val kind: AccountKind,
    val network: CardNetwork? = null,
) {
    val id: String get() = id(accountId)

    fun toJson(): JsonObject =
        jsonOf(
            "accountId" to JsonPrimitive(accountId),
            "kind" to JsonPrimitive(kind.key),
            "network" to (network?.let { JsonPrimitive(it.key) } ?: JsonNull),
        )

    companion object {
        const val TYPE = "planning.account_kind"

        fun id(accountId: String) = "kind:$accountId"

        fun fromJson(body: JsonObject): AccountKindChoice? {
            val accountId = body.text("accountId")?.takeIf { it.isNotBlank() } ?: return null
            val kind = AccountKind.fromKey(body.text("kind")) ?: return null
            return AccountKindChoice(accountId, kind, CardNetwork.fromKey(body.text("network")))
        }
    }
}

/** An account's kind as shown: the person's choice, else a guess they haven't confirmed. */
data class ResolvedAccountKind(
    val kind: AccountKind,
    val chosen: Boolean,
)

fun resolveAccountKind(
    chosen: AccountKind?,
    name: String,
    officialName: String? = null,
    storedType: String? = null,
    linked: AccountKind? = null,
): ResolvedAccountKind {
    if (chosen != null) return ResolvedAccountKind(chosen, chosen = true)
    val guess = guessAccountKind(name, officialName, storedType)
    val kept = linked?.takeUnless { it == AccountKind.CRYPTO && guess?.holdsInvestments == true }
    return ResolvedAccountKind(kept ?: guess ?: AccountKind.OTHER, chosen = false)
}

/** [accountId]'s kind from its Actual record [body] and [name]: the person's choice, else what planning links to it, else a guess. */
fun accountKindOf(
    accountId: String,
    body: JsonObject?,
    name: String,
    chosenKinds: Map<String, AccountKind>,
    linkedKinds: Map<String, AccountKind>,
): ResolvedAccountKind =
    resolveAccountKind(chosenKinds[accountId], name, body?.text("official_name"), body?.text("type"), linkedKinds[accountId])

/**
 * The kinds Tandem works out from planning: [AccountKind.RETIREMENT] for an account linked to a pension plan, else
 * [AccountKind.CRYPTO] for one holding coins but no stocks or funds. The person's own choice still wins over these.
 */
fun linkedAccountKinds(
    retirementAccountIds: Collection<String>,
    cryptoAccountIds: Collection<String>,
    holdingAccountIds: Collection<String>,
): Map<String, AccountKind> =
    (cryptoAccountIds - holdingAccountIds.toSet()).associateWith { AccountKind.CRYPTO } +
        retirementAccountIds.associateWith { AccountKind.RETIREMENT }

/**
 * A best guess at an account's kind from what Actual has: a type left by older versions or bank links, the bank's
 * own name for a linked account, then the name the person gave it. Null when nothing hints at one.
 */
fun guessAccountKind(
    name: String,
    officialName: String? = null,
    storedType: String? = null,
): AccountKind? = kindFromType(storedType) ?: kindFromName(officialName) ?: kindFromName(name)

private fun kindFromType(type: String?): AccountKind? =
    when (
        type
            ?.trim()
            ?.lowercase()
            ?.replace('-', ' ')
            ?.replace('_', ' ')
    ) {
        "checking", "chequing", "depository", "bank" -> AccountKind.BANK
        "savings", "saving" -> AccountKind.SAVINGS
        "credit", "credit card" -> AccountKind.CREDIT_CARD
        "cash" -> AccountKind.CASH
        "investment", "brokerage" -> AccountKind.INVESTMENT
        "retirement", "pension" -> AccountKind.RETIREMENT
        "crypto", "cryptocurrency" -> AccountKind.CRYPTO
        "loan", "debt" -> AccountKind.LOAN
        "mortgage" -> AccountKind.MORTGAGE
        else -> null
    }

private val NAME_HINTS: List<Pair<Set<String>, AccountKind>> =
    listOf(
        setOf("mortgage", "heloc") to AccountKind.MORTGAGE,
        setOf("loan", "loans", "debt", "lease") to AccountKind.LOAN,
        setOf("401k", "403b", "457b", "ira", "roth", "rrsp", "sipp", "pension", "superannuation", "retirement") to AccountKind.RETIREMENT,
        setOf("credit", "card", "visa", "mastercard", "amex") to AccountKind.CREDIT_CARD,
        setOf("crypto", "cryptocurrency", "bitcoin", "btc", "ethereum", "eth") to AccountKind.CRYPTO,
        setOf("savings", "saving", "isa", "deposit", "emergency") to AccountKind.SAVINGS,
        setOf("investment", "investments", "brokerage", "tfsa", "stocks") to AccountKind.INVESTMENT,
        setOf("cash", "wallet") to AccountKind.CASH,
        setOf("checking", "chequing", "current", "everyday", "bank", "debit") to AccountKind.BANK,
    )

private fun kindFromName(name: String?): AccountKind? {
    val words =
        name
            .orEmpty()
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .toSet()
    return NAME_HINTS.firstOrNull { (hints, _) -> hints.any(words::contains) }?.second
}
