package app.tandemforactual.data.store

import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * `resolveForecastAccounts`: the accounts a forecast covers, each with every transaction in it added up. [picked] are the
 * accounts the card chose, or null for all of them. Account filters narrow them further when they decide on their own
 * which transactions count: with no other filters, or when every filter must match.
 */
internal fun forecastAccounts(
    picked: List<String>?,
    conditions: JsonArray,
    conditionsOp: String?,
    budget: FormulaBudget,
    balances: Map<String?, Long>,
): List<ForecastAccount> {
    val all = conditions.mapNotNull { it as? JsonObject }
    val byAccount = all.filter { it.field("field") == "account" }
    val restricts = byAccount.isNotEmpty() && (byAccount.size == all.size || conditionsOp != "or")
    return budget.accounts
        .filter { account -> picked?.contains(account.field("id")) ?: true }
        .filter { account ->
            val matches = byAccount.map { accountMatches(account, it) }
            !restricts || if (conditionsOp == "or") matches.any { it } else matches.all { it }
        }.map { account ->
            val id = account.field("id").orEmpty()
            ForecastAccount(id, account.flag("offbudget") == true, balances[id] ?: 0L)
        }
}

/** `matchesAccountCondition`: one account filter against an account, its name compared in lower case. */
private fun accountMatches(
    account: JsonObject,
    condition: JsonObject,
): Boolean {
    val id = account.field("id")
    val name = account.field("name").orEmpty().lowercase()
    val value = condition["value"]
    val text = (value as? JsonPrimitive)?.contentOrNull.orEmpty()
    val list = (value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return when (condition.field("op")) {
        "is" -> id == text
        "isNot" -> id != text
        "oneOf" -> id in list
        "notOneOf" -> id !in list
        "contains" -> text.lowercase() in name
        "doesNotContain" -> text.lowercase() !in name
        "matches" -> nameMatches(name, text)
        "onBudget" -> account.flag("offbudget") != true
        "offBudget" -> account.flag("offbudget") == true
        else -> false
    }
}

private fun nameMatches(
    name: String,
    pattern: String,
): Boolean =
    try {
        Regex(pattern).containsMatchIn(name)
    } catch (_: IllegalArgumentException) {
        false
    }
