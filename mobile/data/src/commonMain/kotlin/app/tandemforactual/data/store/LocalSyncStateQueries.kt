package app.tandemforactual.data.store

import app.tandemforactual.data.actual.DEFAULT_UPCOMING_LENGTH
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.planning.SUNDAY
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

suspend fun LocalBudgetRepository.readSyncState(budgetId: String): BudgetSyncStateEntity? = database.budgetSyncStateDao().find(budgetId)

/** Lists local snapshots with a completed sync checkpoint, newest successful sync first. */
suspend fun LocalBudgetRepository.findCachedBudgetIds(): List<String> =
    database.budgetSyncStateDao().findCachedBudgets().map {
        it.budgetId
    }

/** Checks for any financial cache or outbox rows, including a snapshot that is still being staged. */
suspend fun LocalBudgetRepository.hasAnyLocalBudgetData(): Boolean = database.budgetSyncStateDao().hasAnyBudgetData()

suspend fun LocalBudgetRepository.readBudgetDisplaySettings(budgetId: String): BudgetDisplaySettings? =
    budgetDisplaySettings(database.budgetRecordDao().find(budgetId, "budget-settings", "display"))

/** The budget's display settings each time a sync changes them, such as an experimental feature turned on in Actual. */
fun LocalBudgetRepository.observeBudgetDisplaySettings(budgetId: String): Flow<BudgetDisplaySettings?> =
    observeRecord(budgetId, "budget-settings", "display").map(::budgetDisplaySettings)

private fun budgetDisplaySettings(record: BudgetRecordEntity?): BudgetDisplaySettings? =
    record?.remoteJson?.let { body ->
        runCatching {
            val settings = Json.parseToJsonElement(body).jsonObject
            BudgetDisplaySettings(
                currencyCode = settings.displayString("currencyCode") ?: return@runCatching null,
                currencySymbol = settings.displayString("currencySymbol") ?: return@runCatching null,
                currencyFractionDigits = settings.displayInt("currencyFractionDigits") ?: return@runCatching null,
                numberFormat = settings.displayString("numberFormat"),
                hideFraction = settings.displayBoolean("hideFraction"),
                currencySymbolPosition = settings.displayString("currencySymbolPosition"),
                currencySpaceBetweenAmountAndSymbol = settings.displayBoolean("currencySpaceBetweenAmountAndSymbol"),
                budgetType = settings.displayString("budgetType")?.takeIf { it == "tracking" } ?: "envelope",
                enabledFlags = settings["enabledFlags"]?.jsonArray?.mapTo(mutableSetOf()) { it.jsonPrimitive.content }.orEmpty(),
                firstDayOfWeekIdx = settings.displayInt("firstDayOfWeekIdx") ?: SUNDAY,
                upcomingLength = settings.displayString(UPCOMING_LENGTH_SETTING) ?: DEFAULT_UPCOMING_LENGTH,
            )
        }.getOrNull()
    }

/** Capture this before requesting a remote snapshot and pass it back to [applyFullSnapshot]. */
suspend fun LocalBudgetRepository.readSyncCheckpoint(budgetId: String): BudgetSyncCheckpoint? {
    requireIdentifier(budgetId, "budgetId")
    return database.budgetSyncStateDao().find(budgetId)?.let { BudgetSyncCheckpoint(it.generation, it.cursor) }
}

/** A successful local snapshot remains usable when its sync cursor needs to be rebuilt. */
suspend fun LocalBudgetRepository.hasCachedSnapshot(budgetId: String): Boolean {
    requireIdentifier(budgetId, "budgetId")
    val state = database.budgetSyncStateDao().find(budgetId) ?: return false
    return state.generation.isNotBlank() && state.lastSyncedAtEpochMs != null
}
