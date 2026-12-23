package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Actual's own counting with months starting on the 1st. */
internal val ACTUAL_PLAN = CountingPlan.actual(MonthStart(1, false), "USD")

/** A record as sync stores it, its indexed columns read from [json] and [name] as its display name. */
internal fun storedRecord(
    type: String,
    id: String,
    json: String,
    name: String? = null,
): RemoteBudgetRecord {
    val body = Json.parseToJsonElement(json) as JsonObject

    fun text(key: String) = (body[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    return RemoteBudgetRecord(
        "budget",
        type,
        id,
        "r-$id",
        json,
        "g",
        recordDate = text("date"),
        accountId = text("account"),
        categoryId = text("category"),
        payeeId = text("payee"),
        amountMinor = (body["amount"] as? JsonPrimitive)?.content?.toLongOrNull(),
        displayMetadata = name?.let { BudgetRecordDisplayMetadata(it, null) },
    )
}

/** Runs [block] against an in-memory budget "budget" holding [records], its clock [now]. */
internal fun withStoredBudget(
    records: List<RemoteBudgetRecord>,
    now: () -> Long = { 1L },
    today: () -> String = { "2026-11-20" },
    block: suspend (LocalBudgetRepository) -> Unit,
) = runBlocking {
    val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
    try {
        val repository = LocalBudgetRepository(database, today = today, now = now)
        repository.applyFullSnapshot(budgetId = "budget", generation = "g", cursor = "1", expectedCheckpoint = null, records = records)
        block(repository)
    } finally {
        database.close()
    }
}

/** A budget edit waiting to sync in "budget", as the app's queue keeps it. */
internal fun queuedEdit(
    operationId: String,
    kind: String,
    itemId: String,
    payload: String? = null,
    target: String? = null,
) = LocalBudgetMutationOutboxItem(
    operationId = operationId,
    budgetId = "budget",
    action = kind,
    recordId = itemId,
    patchJson =
        buildJsonObject {
            putJsonArray("moves") {
                addJsonObject {
                    put("kind", kind)
                    put("itemId", itemId)
                    target?.let { put("targetId", it) }
                    payload?.let { put("payloadJson", it) }
                }
            }
        }.toString(),
    createdAtEpochMs = 1L,
)

/** Queues [edits] in the order given. */
internal suspend fun LocalBudgetRepository.queue(vararg edits: LocalBudgetMutationOutboxItem) =
    replaceBudgetMutationQueue(
        edits.toList(),
        buildJsonObject { putJsonArray("operationOrder") { edits.forEach { add(it.operationId) } } }.toString(),
    )
