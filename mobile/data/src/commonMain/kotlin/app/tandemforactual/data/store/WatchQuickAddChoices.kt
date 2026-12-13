package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualAmounts
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

internal suspend fun quickAddChoices(
    repository: LocalBudgetRepository,
    budgetId: String,
    preferences: Map<String, String>,
    settings: BudgetDisplaySettings?,
    recent: List<BudgetRecordEntity>,
    payeeNames: Map<String, String>,
    all: List<WatchMonthCategory>,
    shown: List<WatchMonthCategory>,
): WatchQuickAdd {
    val lastUsed = preferences["lastTransactionAccountId"].orEmpty()
    val accounts =
        repository
            .findRecords(budgetId, "account")
            .mapNotNull { record -> record.json()?.takeUnless { it.flag("closed") || it.flag("offbudget") } }
            .mapNotNull { account -> account.text("id")?.let { WatchChoice(it, account.text("name") ?: it) } }
            .sortedBy { if (it.id == lastUsed) 0 else 1 }
            .take(ACCOUNT_COUNT)
    val shownIds = shown.map { it.id }.toSet()
    return WatchQuickAdd(
        open = true,
        fractionDigits = (settings?.currencyFractionDigits ?: ActualAmounts.DECIMALS).coerceIn(0, ActualAmounts.DECIMALS),
        accounts = accounts,
        payees = recent.mapNotNull { it.payeeId?.let(payeeNames::get) }.distinct().take(PAYEE_COUNT),
        recentCategories =
            recent
                .mapNotNull { it.categoryId }
                .distinct()
                .filterNot(shownIds::contains)
                .mapNotNull { id -> all.firstOrNull { it.id == id }?.let { WatchChoice(it.id, it.name) } }
                .take(RECENT_CATEGORY_COUNT),
    )
}

private const val ACCOUNT_COUNT = 4

private const val PAYEE_COUNT = 5

private const val RECENT_CATEGORY_COUNT = 3

private fun BudgetRecordEntity.json(): JsonObject? =
    (localJson ?: remoteJson)?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }

private fun JsonObject.flag(name: String): Boolean = (this[name] as? JsonPrimitive)?.booleanOrNull == true

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
