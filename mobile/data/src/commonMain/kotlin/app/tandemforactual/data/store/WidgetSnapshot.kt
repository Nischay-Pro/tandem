package app.tandemforactual.data.store

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The summary Tandem leaves for widgets that run outside the app, as JSON with amounts already formatted: this month's
 * totals and expense category balances, or only the budget's name while app lock, privacy mode or encryption protect it.
 */
suspend fun widgetSnapshotJson(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    format: (Long, BudgetDisplaySettings?) -> String,
): String {
    val budget = widgetBudget(preferences)
    val summary = budget?.takeUnless { it.amountsHidden }?.let { budgetWidgetSummary(repository, preferences, todayIso) }
    val categories = budget?.takeUnless { it.amountsHidden }?.let { widgetCategoryChoices(repository, preferences, todayIso) }.orEmpty()
    return buildJsonObject {
        put("version", 1)
        put("month", todayIso.take(7))
        put(
            "state",
            when {
                budget == null -> "none"
                budget.locked -> "locked"
                budget.amountsHidden -> "hidden"
                else -> "ready"
            },
        )
        budget?.let { put("budgetName", it.name) }
        if (summary != null) {
            putAmounts(summary, categories, format)
            putExtras(repository, preferences, todayIso, format)
        }
    }.toString()
}

/** Net worth, bills due soon and this month's spending, for the widgets that show them. */
private suspend fun JsonObjectBuilder.putExtras(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    format: (Long, BudgetDisplaySettings?) -> String,
) {
    netWorthWidgetSummary(repository, preferences, todayIso)?.let { worth ->
        val total = worth.netWorthMinor ?: 0L
        putJsonObject("netWorth") {
            put("total", format(total, worth.displaySettings))
            put("negative", total < 0)
            put("assets", format(worth.assetsMinor ?: 0L, worth.displaySettings))
            put("debts", format(worth.debtsMinor ?: 0L, worth.displaySettings))
        }
    }
    val bills = upcomingBillsWidgetSummary(repository, preferences, todayIso)
    putJsonArray("bills") {
        bills?.bills.orEmpty().forEach { bill ->
            addJsonObject {
                put("id", bill.key)
                put("name", bill.name)
                put("date", bill.date)
                bill.amountMinor?.let { put("amount", format(kotlin.math.abs(it), bills?.displaySettings)) }
            }
        }
    }
    monthlySpendingWidgetSummary(repository, preferences, todayIso)?.let { spending ->
        val settings = spending.displaySettings
        putJsonObject("spending") {
            spending.spentMinor?.let { put("spent", format(it, settings)) }
            put("compared", spendingComparisonText(spending.spentMinor, spending.lastMonthSpentMinor) { format(it, settings) })
            putJsonArray("top") {
                spending.topCategories.forEach { category ->
                    addJsonObject {
                        put("name", category.name)
                        put("amount", format(category.spentMinor, settings))
                    }
                }
            }
        }
    }
    putAccounts(repository, preferences, todayIso, format)
}

/** Every open account's balance, for the account balances widget to show the ones picked. */
private suspend fun JsonObjectBuilder.putAccounts(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    format: (Long, BudgetDisplaySettings?) -> String,
) {
    val ids = widgetAccountChoices(repository, preferences).orEmpty().map(WidgetAccount::id)
    val summary = accountBalancesWidgetSummary(repository, preferences, todayIso, ids)
    putJsonArray("accounts") {
        summary?.accounts.orEmpty().forEach { account ->
            addJsonObject {
                put("id", account.id)
                put("name", account.name)
                put("balance", format(account.balanceMinor, summary?.displaySettings))
                put("negative", account.balanceMinor < 0)
            }
        }
    }
}

/** A category's balance as widgets show it: overspending says "over" so it never relies on colour alone. */
fun categoryBalanceText(
    balanceMinor: Long,
    format: (Long) -> String,
): String = if (balanceMinor < 0) "${format(-balanceMinor)} over" else format(balanceMinor)

private fun JsonObjectBuilder.putAmounts(
    summary: BudgetWidgetSummary,
    categories: List<WidgetCategory>,
    format: (Long, BudgetDisplaySettings?) -> String,
) {
    val settings = summary.displaySettings
    summary.readyToAssignMinor?.let {
        put("readyToAssign", format(it, settings))
        put("readyToAssignNegative", it < 0)
    }
    if (summary.tracking) put("readyLabel", summary.headline)
    summary.spentMinor?.let { put("spent", format(it, settings)) }
    putJsonArray("categories") {
        categories.forEach { category ->
            addJsonObject {
                put("id", category.id)
                put("name", category.name)
                put("group", category.groupName)
                put("amount", format(category.balanceMinor, settings))
                put("text", categoryBalanceText(category.balanceMinor) { format(it, settings) })
                put("overspent", category.balanceMinor < 0)
            }
        }
    }
}
