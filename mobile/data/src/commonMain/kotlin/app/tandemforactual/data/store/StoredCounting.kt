package app.tandemforactual.data.store

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedFlows
import app.tandemforactual.data.counting.CountedNetWorth
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.accountClass
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingWindow
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.resolveAccountKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A budget on this device read for counting under its [plan], so widgets, watches and the assistant count as every screen does. */
class StoredCounting(
    val book: CountingBook,
    val currency: CountingCurrency,
    val plan: CountingPlan,
    val categoryNames: Map<String, String>,
) {
    /** Money in and out over [monthId]'s period under the plan's month start, up to [today] while it runs. */
    fun flows(
        monthId: String,
        today: String,
    ): CountedFlows = Counting.flows(book, countingWindow(monthId, plan.monthStart, today), currency, plan.options)

    /** Net worth at the end of [today], split into what the counted accounts hold and owe. */
    fun netWorth(today: String): CountedNetWorth = Counting.netWorthHistory(book, listOf(today), today, currency, plan.options).single()
}

/** [budgetId] as this device holds it, with edits not yet synced, read for counting under [plan]. */
suspend fun storedCounting(
    repository: LocalBudgetRepository,
    budgetId: String,
    plan: CountingPlan,
): StoredCounting {
    val accounts = repository.findRecords(budgetId, "account")
    val categories = repository.findRecords(budgetId, "category")
    val sources =
        countingSources(categories, repository.findRecords(budgetId, "category-group"), repository.findRecords(budgetId, "payee"), accounts)
    val budgetCurrency = repository.readBudgetDisplaySettings(budgetId)?.currencyCode
    val currencies = budgetCurrency?.let { code -> plan.accountCurrencies.filterValues { it != code } }.orEmpty()
    val rows = repository.database.budgetRecordDao().findSearchableTransactions(budgetId)
    val book = countingBook(rows, sources, accountClassesOf(accounts, plan.chosenKinds, plan.linkedKinds), currencies)
    val names = categories.mapNotNull { record -> record.displayName?.takeIf { it.isNotBlank() }?.let { record.recordId to it } }.toMap()
    return StoredCounting(book, CountingCurrency(budgetCurrency.orEmpty(), plan.rates), plan, names)
}

/** [month] with what was spent counted by [flows], as every screen counts it; what was budgeted and is left stays the sheet's. */
fun PeriodMonth.countedBy(flows: CountedFlows): PeriodMonth =
    copy(spentMinor = flows.spendingMinor, categories = categories.map { it.copy(spentMinor = flows.spendingByCategory[it.id] ?: 0L) })

/** The budget's records as the plain JSON counting reads, each with its id. */
fun countingSources(
    categories: List<BudgetRecordEntity>,
    groups: List<BudgetRecordEntity>,
    payees: List<BudgetRecordEntity>,
    accounts: List<BudgetRecordEntity>,
): CountingSources = CountingSources(emptyList(), categories.bodies(), groups.bodies(), payees.bodies(), accounts.bodies())

/** Each account's class from its kind: the person's choice, else what planning links to it, else a guess from its names. */
fun accountClassesOf(
    accounts: List<BudgetRecordEntity>,
    chosenKinds: Map<String, AccountKind>,
    linkedKinds: Map<String, AccountKind>,
): Map<String, AccountClass> =
    accounts.associate { record ->
        val body = record.body()
        val name = record.displayName?.takeIf { it.isNotBlank() }.orEmpty()
        val kind =
            resolveAccountKind(
                chosenKinds[record.recordId],
                name,
                body?.text("official_name"),
                body?.text("type"),
                linkedKinds[record.recordId],
            )
        record.recordId to kind.kind.accountClass
    }

private fun List<BudgetRecordEntity>.bodies(): List<JsonObject> =
    map { record -> JsonObject((record.body() ?: JsonObject(emptyMap())) + ("id" to JsonPrimitive(record.recordId))) }

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
