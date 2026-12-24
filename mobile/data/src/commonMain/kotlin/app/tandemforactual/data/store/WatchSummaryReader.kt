package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.data.calendar.CivilCalendar
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.monthStartOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private const val RECENT_DAYS = 30
private const val BILL_COUNT = 3
private const val TRANSACTION_COUNT = 3

/** The names the watch summary falls back on, in the device language. */
class WatchSummaryText(
    val budget: String,
    val noPayee: String,
)

/** [watchSummary] as the JSON the phone hands to the watch. */
suspend fun watchSummaryJson(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    nowEpochMs: Long,
    opened: Boolean,
    text: WatchSummaryText,
    format: (Long, BudgetDisplaySettings?) -> String,
): String = encodeWatchSummary(watchSummary(repository, preferences, todayIso, nowEpochMs, opened, text, format))

/** The watch summary for the open budget, holding no more than the watch's state allows. */
suspend fun watchSummary(
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    todayIso: String,
    nowEpochMs: Long,
    opened: Boolean,
    text: WatchSummaryText,
    format: (Long, BudgetDisplaySettings?) -> String,
): WatchSummary {
    val state = watchState(preferences, opened)
    val quickAddOpen = watchQuickAddOpen(preferences, state)
    val budgetId = sharedBudgetId(preferences).orEmpty()
    val name = preferences["selectedBudget"]?.takeIf(String::isNotBlank) ?: text.budget
    if (state == WatchState.NONE) return WatchSummary(state, nowEpochMs)
    if (state == WatchState.LOCKED) {
        return WatchSummary(
            state,
            nowEpochMs,
            budgetId,
            name,
            quickAdd = WatchQuickAdd(quickAddOpen),
            lockedByAppLock = watchWaitsForUnlock(preferences),
        )
    }
    val settings = repository.readBudgetDisplaySettings(budgetId)
    val amounts = state == WatchState.READY
    val money = { minor: Long -> format(minor, settings).takeIf { amounts } }
    val month = monthBody(repository, budgetId, todayIso)
    val all = month?.let(::watchMonthCategories).orEmpty()
    val shown = watchShownCategories(all, preferences, budgetId)
    val payeeNames = payeeNames(repository, budgetId)
    val recent = recentTransactions(repository, budgetId, ActualDates.addDays(todayIso, -RECENT_DAYS))
    val allowance = month?.long("totalBalance")?.let { dailyAllowance(it, todayIso, monthStartOf(preferences)) }
    val glance = WatchSettings.from(preferences)
    val built =
        WatchSummary(
            state = state,
            generatedAtEpochMs = nowEpochMs,
            budgetId = budgetId,
            budgetName = name,
            syncedAtEpochMs = repository.readSyncState(budgetId)?.lastSyncedAtEpochMs,
            leftToSpend = month?.long("totalBalance")?.let(money),
            leftToSpendNegative = (month?.long("totalBalance") ?: 0) < 0,
            toBudget = month?.long("toBudget")?.let(money),
            toBudgetNegative = (month?.long("toBudget") ?: 0) < 0,
            perDay = allowance?.let { money(it.perDayMinor) },
            daysLeft = allowance?.daysLeft,
            perDayFirst = glance.perDayFirst,
            nextBillOnGlance = glance.nextBillOnGlance,
            categoriesOnGlance = glance.categoriesOnGlance,
            categories =
                shown.map { category ->
                    val lines = if (amounts) recent.filter { it.categoryId == category.id }.take(TRANSACTION_COUNT) else emptyList()
                    watchCategory(category, money, lines.map { it.toWatch(payeeNames, text.noPayee, money) })
                },
            bills =
                upcomingBills(repository, budgetId, todayIso).take(BILL_COUNT).map { bill ->
                    WatchBill(bill.name, bill.date, bill.amountMinor?.let { money(kotlin.math.abs(it)) })
                },
            quickAdd =
                if (quickAddOpen) {
                    quickAddChoices(repository, budgetId, preferences, settings, recent, payeeNames, all, shown)
                } else {
                    WatchQuickAdd(open = false)
                },
        )
    return if (preferences["privacyModeEnabled"] == "true" && preferences["privacyMaskNames"] == "true") built.withoutNames() else built
}

/** Categories the watch can pin, from this month of the open budget. */
suspend fun watchCategoryChoices(
    repository: LocalBudgetRepository,
    budgetId: String,
    todayIso: String,
): List<WatchMonthCategory> = monthBody(repository, budgetId, todayIso)?.let(::watchMonthCategories).orEmpty()

private suspend fun recentTransactions(
    repository: LocalBudgetRepository,
    budgetId: String,
    fromDate: String,
): List<BudgetRecordEntity> =
    repository
        .findRecords(budgetId, "transaction", fromDate = fromDate)
        .filter { !it.isParent && !it.localDeleted && it.transfer != true }
        .sortedByDescending { it.recordDate.orEmpty() }

private suspend fun payeeNames(
    repository: LocalBudgetRepository,
    budgetId: String,
): Map<String, String> =
    repository
        .findRecords(budgetId, "payee")
        .filter { it.json()?.text("transfer_acct").isNullOrBlank() }
        .mapNotNull { record -> (record.displayName ?: record.json()?.text("name"))?.let { record.recordId to it } }
        .toMap()

private fun BudgetRecordEntity.toWatch(
    payeeNames: Map<String, String>,
    noPayee: String,
    money: (Long) -> String?,
) = WatchTransaction(
    payee = payeeId?.let(payeeNames::get) ?: noPayee,
    amount = money(amountMinor ?: 0).orEmpty(),
    date = recordDate.orEmpty(),
)

private suspend fun monthBody(
    repository: LocalBudgetRepository,
    budgetId: String,
    todayIso: String,
): JsonObject? = repository.queuedBudgetMonth(budgetId, todayIso.take(CivilCalendar.MONTH_TEXT_LENGTH))

private fun BudgetRecordEntity.json(): JsonObject? =
    (localJson ?: remoteJson)?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull
