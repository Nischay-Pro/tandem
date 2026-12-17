package app.tandemforactual.data.store

import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.planning.CountingPlan
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * The summary Tandem leaves for widgets that run outside the app, as JSON with amounts already formatted: this month's
 * totals and expense category balances, or only the budget's name while app lock, privacy mode or encryption protect it.
 * Net worth and spending are counted under [plan], as the app counts them.
 */
suspend fun widgetSnapshotJson(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    plan: CountingPlan,
    text: WidgetSnapshotText,
    format: (Long, BudgetDisplaySettings?) -> String,
): String {
    val budget = widgetBudget(preferences)
    val summary = budget?.takeUnless { it.amountsHidden }?.let { budgetWidgetSummary(repository, preferences, todayIso) }
    val categories = budget?.takeUnless { it.amountsHidden }?.let { widgetCategoryChoices(repository, preferences, todayIso) }.orEmpty()
    return buildJsonObject {
        put("version", 1)
        put("month", todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH))
        put(
            "state",
            when {
                budget == null -> "none"
                budget.locked -> "locked"
                budget.amountsHidden -> "hidden"
                else -> "ready"
            },
        )
        budget?.let { put("budgetName", it.name ?: text.budget) }
        if (summary != null) {
            putAmounts(summary, categories, text, format)
            putExtras(repository, preferences, todayIso, plan, text, format)
        }
    }.toString()
}

/** Net worth, bills due soon and this month's spending, for the widgets that show them. */
private suspend fun JsonObjectBuilder.putExtras(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    plan: CountingPlan,
    text: WidgetSnapshotText,
    format: (Long, BudgetDisplaySettings?) -> String,
) {
    netWorthWidgetSummary(repository, preferences, todayIso, plan)?.let { worth ->
        val total = worth.netWorthMinor ?: 0L
        putJsonObject("netWorth") {
            put("total", format(total, worth.displaySettings))
            put("negative", total < 0)
            put("assets", format(worth.assetsMinor ?: 0L, worth.displaySettings))
            put("debts", format(worth.debtsMinor ?: 0L, worth.displaySettings))
            if (worth.missingRates.isNotEmpty()) put("missingRates", text.missingRates(worth.missingRates.joinToString()))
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
    monthlySpendingWidgetSummary(repository, preferences, todayIso, plan)?.let { spending ->
        val settings = spending.displaySettings
        val compared = text.compared(spending.spentMinor, spending.lastMonthSpentMinor) { format(it, settings) }
        putJsonObject("spending") {
            spending.spentMinor?.let { put("spent", format(it, settings)) }
            put("compared", compared)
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

/** "$90.00 less than this time last month", or just "Spent this month" when there's nothing to compare with. */
internal suspend fun WidgetSnapshotText.compared(
    spentMinor: Long?,
    lastMonthMinor: Long?,
    format: (Long) -> String,
): String {
    val change = spendingChangeMinor(spentMinor, lastMonthMinor) ?: return spentThisMonth
    val difference = format(kotlin.math.abs(change))
    return if (change > 0) moreThanLastMonth(difference) else lessThanLastMonth(difference)
}

/** The month's totals and category balances; an overspent category says "over" so it never relies on colour alone. */
private suspend fun JsonObjectBuilder.putAmounts(
    summary: BudgetWidgetSummary,
    categories: List<WidgetCategory>,
    text: WidgetSnapshotText,
    format: (Long, BudgetDisplaySettings?) -> String,
) {
    val settings = summary.displaySettings
    val balances =
        categories.map { category ->
            val amount = format(kotlin.math.abs(category.balanceMinor), settings)
            if (category.balanceMinor < 0) text.over(amount) else amount
        }
    summary.readyToAssignMinor?.let {
        put("readyToAssign", format(it, settings))
        put("readyToAssignNegative", it < 0)
    }
    if (summary.tracking) put("readyLabel", text.savedThisMonth)
    summary.spentMinor?.let { put("spent", format(it, settings)) }
    putJsonArray("categories") {
        categories.zip(balances).forEach { (category, balance) ->
            addJsonObject {
                put("id", category.id)
                put("name", category.name)
                put("group", category.groupName)
                put("amount", format(category.balanceMinor, settings))
                put("text", balance)
                put("overspent", category.balanceMinor < 0)
            }
        }
    }
}
