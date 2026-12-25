package app.tandemforactual.data.store

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedCategory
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
import app.tandemforactual.data.planning.SpendingInsights
import app.tandemforactual.data.planning.TrendBaseline
import app.tandemforactual.data.planning.TrendReport
import app.tandemforactual.data.planning.accountKindOf
import app.tandemforactual.data.queued.WaitingEdits
import app.tandemforactual.data.queued.waitingGroupOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A budget on this device read for counting under its [plan], so widgets, watches and the assistant count as every
 * screen does. [book] already reads the [waiting] edits as synced.
 */
class StoredCounting(
    val book: CountingBook,
    val currency: CountingCurrency,
    val plan: CountingPlan,
    val categoryNames: Map<String, String>,
    val waiting: WaitingEdits,
) {
    /** Money in and out over [monthId]'s period under the plan's month start, up to [today] while it runs. */
    fun flows(
        monthId: String,
        today: String,
    ): CountedFlows = Counting.flows(book, countingWindow(monthId, plan.monthStart, today), currency, plan.options)

    /** Spending in [monthId]'s period against [baseline], seen from [today], as Spending trends counts it. */
    fun trends(
        monthId: String,
        baseline: TrendBaseline,
        today: String,
    ): TrendReport = SpendingInsights.countedTrends(book, currency, plan.options, plan.monthStart, monthId, baseline, today)

    /** Net worth as Actual's account balances count it, every row whatever its date, split into what the counted accounts hold and owe. */
    fun netWorth(today: String): CountedNetWorth = Counting.netWorth(book, today, currency, plan.options)
}

/** [budgetId] as this device holds it, with edits not yet synced, budget edits included, read for counting under [plan]. */
suspend fun storedCounting(
    repository: LocalBudgetRepository,
    budgetId: String,
    plan: CountingPlan,
): StoredCounting {
    val accounts = repository.findRecords(budgetId, "account")
    val categories = repository.findRecords(budgetId, "category")
    val sources =
        countingSources(categories, repository.findRecords(budgetId, "category-group"), repository.findRecords(budgetId, "payee"), accounts)
    val budgetCurrency = repository.readBudgetDisplaySettings(budgetId)?.currencyCode?.ifEmpty { null } ?: plan.deviceCurrency
    val currencies = plan.accountCurrencies.filterValues { it != budgetCurrency }
    val transactions = repository.readCountedTransactions(budgetId, sources.payees, null)
    val synced = countingBook(sources, accountClassesOf(accounts, plan.chosenKinds, plan.linkedKinds), currencies, transactions)
    val edits = repository.queuedBudgetEdits(budgetId)
    val waiting = WaitingEdits(edits, waitingGroupOf(synced.categories.values.groupOf(), edits), repository.waitingActivityTotal(budgetId))
    val book = waiting.book(synced)
    val names =
        categories
            .filter { it.recordId !in waiting.categoryIds }
            .mapNotNull { record -> record.displayName?.takeIf { it.isNotBlank() }?.let { record.recordId to it } }
            .toMap()
    return StoredCounting(book, CountingCurrency(budgetCurrency, plan.rates), plan, names, waiting)
}

private fun Collection<CountedCategory>.groupOf(): Map<String, String> =
    mapNotNull { category ->
        category.groupId?.let {
            category.id to it
        }
    }.toMap()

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
        val name = record.displayName?.takeIf { it.isNotBlank() }.orEmpty()
        record.recordId to accountKindOf(record.recordId, record.body(), name, chosenKinds, linkedKinds).kind.accountClass
    }

private fun List<BudgetRecordEntity>.bodies(): List<JsonObject> =
    map { record -> JsonObject((record.body() ?: JsonObject(emptyMap())) + ("id" to JsonPrimitive(record.recordId))) }
