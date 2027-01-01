package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.ReportConditions
import app.tandemforactual.data.formula.ReportTransaction
import app.tandemforactual.data.formula.field
import app.tandemforactual.data.formula.flag
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Which transfers an Age of Money card counts, as Actual's card picks them. Transfers to and from off-budget accounts
 * always count and transfers between on-budget accounts don't, as they only move money within the budget. When the card
 * filters by account, a transfer whose other side is an on-budget account the filter leaves out counts too: from the
 * filtered accounts' view, that money leaves or arrives.
 */
internal class AgeOfMoneyTransfers(
    private val budget: FormulaBudget,
    meta: DashboardReportMeta,
) {
    private val outside = counterpartOutside(budget, meta.conditions, meta.conditionsOp)

    fun counts(transaction: ReportTransaction): Boolean {
        val counterpart = budget.transferAccount(transaction.payee) ?: return true
        return counterpart.offBudget() || outside?.invoke(counterpart) == true
    }
}

private typealias AccountTest = (JsonObject) -> Boolean

/** True for a counterpart account the card's account filters leave out, or null when they can't be turned around. */
private fun counterpartOutside(
    budget: FormulaBudget,
    conditions: JsonArray,
    op: String?,
): AccountTest? {
    val accountConditions = conditions.mapNotNull { it as? JsonObject }.filter { it.field("field") in ACCOUNT_FILTER_FIELDS }
    if (accountConditions.isEmpty()) return null
    val negations =
        accountConditions.map { condition ->
            val test = leftOut(condition, budget.release) ?: return null
            accountTest { test(budget.filtered(it, condition)) }
        }
    return if (op == "or") {
        accountTest { account -> negations.all { it(account) } }
    } else {
        accountTest { account -> negations.any { it(account) } }
    }
}

/** The opposite of one account condition, tested on the counterpart account, or null for one Actual can't reverse. */
private fun leftOut(
    condition: JsonObject,
    release: ActualRelease,
): AccountTest? {
    val value = condition["value"]
    val text = (value as? JsonPrimitive)?.contentOrNull
    return when (condition.field("op")) {
        "is" -> accountTest { it.field("id") != text }
        "isNot" -> accountTest { it.field("id") == text }
        "oneOf" -> idIn(value, expected = false)
        "notOneOf" -> idIn(value, expected = true)
        "onBudget" -> accountTest { it.offBudget() }
        "offBudget" -> accountTest { !it.offBudget() }
        "contains" -> nameLike(value, release, expected = false)
        "doesNotContain" -> nameLike(value, release, expected = true)
        else -> null
    }
}

private fun idIn(
    value: JsonElement?,
    expected: Boolean,
): AccountTest? {
    val ids = (value as? JsonArray)?.mapTo(HashSet<String?>()) { (it as? JsonPrimitive)?.contentOrNull } ?: return null
    return accountTest { (it.field("id") in ids) == expected }
}

private fun nameLike(
    value: JsonElement?,
    release: ActualRelease,
    expected: Boolean,
): AccountTest? {
    val typed = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
    val search = if (release.literalWildcards) ReportConditions.literalText(typed) else typed
    return accountTest { ReportConditions.like(it.field("name"), search) == expected }
}

private fun accountTest(test: AccountTest): AccountTest = test

private fun JsonObject.offBudget(): Boolean = flag("offbudget") == true
