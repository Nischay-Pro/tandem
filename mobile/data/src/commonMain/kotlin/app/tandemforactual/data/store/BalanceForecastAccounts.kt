package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ACCOUNT_GROUP_FIELD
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

internal val ACCOUNT_FILTER_FIELDS = setOf("account", ACCOUNT_GROUP_FIELD)

/** [account] as [condition] reads it: itself, or its group's id and name for a filter on account groups. */
internal fun FormulaBudget.filtered(
    account: JsonObject,
    condition: JsonObject,
): JsonObject {
    if (condition.field("field") != ACCOUNT_GROUP_FIELD) return account
    val group = account.field("account_group_id")
    return JsonObject(mapOf("id" to JsonPrimitive(group), "name" to JsonPrimitive(accountGroupNames[group])))
}

/** `expandAccountGroupConditions`: each account group filter as the accounts it takes in, which the forecast filters by. */
internal fun FormulaBudget.expandAccountGroups(conditions: JsonArray): JsonArray =
    JsonArray(
        conditions.map { element ->
            val condition = element as? JsonObject
            if (condition?.field("field") != ACCOUNT_GROUP_FIELD) return@map element
            val ids = accounts.filter { accountMatches(filtered(it, condition), condition) }.map { JsonPrimitive(it.field("id")) }
            JsonObject(mapOf("field" to JsonPrimitive("account"), "op" to JsonPrimitive("oneOf"), "value" to JsonArray(ids)))
        },
    )

/** `matchesAccountCondition`: one account filter against an account, its name compared in lower case. */
private fun accountMatches(
    account: JsonObject,
    condition: JsonObject,
): Boolean {
    val id = account.field("id")
    val name = account.field("name").orEmpty().lowercase()
    val value = condition["value"]
    val single = (value as? JsonPrimitive)?.contentOrNull
    val text = single.orEmpty()
    val list = (value as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return when (condition.field("op")) {
        "is" -> id == single
        "isNot" -> id != single
        "oneOf" -> id in list
        "notOneOf" -> id !in list
        "contains" -> text.lowercase() in name
        "doesNotContain" -> text.lowercase() !in name
        "matches" -> nameMatches(name, text)
        "onBudget" -> account.flag("offbudget") != true
        else -> account.flag("offbudget") == true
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
