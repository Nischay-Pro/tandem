package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.data.store.readPendingWrites
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

class DirectBudgetCategorizeTest {
    @Test
    fun categorizingATransactionUpdatesTheBudgetMonthInTheSameSync(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(client))
                coordinator.synchronize(GROUP)
                val records = client.budget(GROUP).snapshot(TODAY).records
                val checking = records.first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }.id
                val category = repository.expenseCategory()
                val id = "tandem:${UUID.randomUUID()}"
                repository.enqueueWrite(createUncategorized(id, checking))
                val created = coordinator.synchronize(GROUP)
                val spentBefore = repository.categoryMonth(category, "spent")
                val balanceBefore = repository.categoryMonth(category, "balance")

                repository.enqueueWrite(categorize(repository, id, category))
                val categorized = coordinator.synchronize(GROUP)

                val spentAfter = repository.categoryMonth(category, "spent")
                val balanceAfter = repository.categoryMonth(category, "balance")
                val actualMonth =
                    client
                        .budget(GROUP)
                        .snapshot(TODAY)
                        .records
                        .first { it.type == "budget-month" && it.id == DATE.take(7) }
                        .body
                val details =
                    "category=$category created=$created categorized=$categorized " +
                        "spent=$spentBefore->$spentAfter balance=$balanceBefore->$balanceAfter " +
                        "cachedTransaction=${repository.findRecord(GROUP, "transaction", id)?.remoteJson} " +
                        "writes=${repository.readPendingWrites(GROUP).map { it.status }} " +
                        "cachedRow=${repository.monthGroups().flatMap { it.categories() }.first { it.str("id") == category }} " +
                        "actualRow=${actualMonth.groups().flatMap { it.categories() }.first { it.str("id") == category }}"
                assertEquals(
                    listOf(1L, 1L, spentBefore - AMOUNT, balanceBefore - AMOUNT),
                    listOf(created.writesCommitted.toLong(), categorized.writesCommitted.toLong(), spentAfter, balanceAfter),
                    details,
                )
            } finally {
                cache.closeDatabase()
            }
        }

    private fun createUncategorized(
        id: String,
        account: String,
    ): LocalWriteRequest {
        val operationId = UUID.randomUUID().toString()
        return LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = operationId,
            budgetId = GROUP,
            recordType = "transaction",
            recordId = id,
            action = LocalWriteAction.CREATE,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson =
                buildJsonObject {
                    put("account", account)
                    put("amount", -AMOUNT)
                    put("date", DATE)
                    put("payee", null as String?)
                    put("category", null as String?)
                    put("notes", null as String?)
                    put("cleared", false)
                }.toString(),
            optimisticJson =
                buildJsonObject {
                    put("id", id)
                    put("account", account)
                    put("amount", -AMOUNT)
                    put("date", DATE)
                }.toString(),
            createdAtEpochMs = 1L,
            optimisticProjection = LocalRecordProjection(DATE, account, null, null, -AMOUNT, null),
        )
    }

    private suspend fun categorize(
        repository: LocalBudgetRepository,
        id: String,
        category: String,
    ): LocalWriteRequest {
        val current =
            checkNotNull(repository.findRecord(GROUP, "transaction", id)) {
                "the created transaction isn't cached; writes: ${repository.readPendingWrites(
                    GROUP,
                ).map { "${it.status}:${it.lastErrorCode}" }}"
            }
        val base = Json.parseToJsonElement(checkNotNull(current.remoteJson) { "the created transaction has no synced body" }).jsonObject
        val operationId = UUID.randomUUID().toString()
        return LocalWriteRequest(
            operationId = operationId,
            idempotencyKey = operationId,
            budgetId = GROUP,
            recordType = "transaction",
            recordId = id,
            action = LocalWriteAction.UPDATE,
            baseRevision = current.remoteRevision,
            baseSnapshotJson = current.remoteJson,
            patchJson = buildJsonObject { put("category", category) }.toString(),
            optimisticJson = JsonObject(base + ("category" to JsonPrimitive(category))).toString(),
            createdAtEpochMs = 2L,
            optimisticProjection = LocalRecordProjection(DATE, current.accountId, category, null, -AMOUNT, null),
        )
    }

    private suspend fun LocalBudgetRepository.monthGroups(): List<JsonObject> {
        val json = checkNotNull(findRecord(GROUP, "budget-month", DATE.take(7))?.remoteJson) { "the cache has no ${DATE.take(7)} month" }
        return Json.parseToJsonElement(json).jsonObject.groups()
    }

    private fun JsonObject.groups() = checkNotNull(this["categoryGroups"]).jsonArray.map { it.jsonObject }

    private fun JsonObject.str(name: String) = this[name]?.jsonPrimitive?.content

    private fun JsonObject.flag(name: String) = this[name]?.jsonPrimitive?.booleanOrNull == true

    private fun JsonObject.categories() = checkNotNull(this["categories"]).jsonArray.map { it.jsonObject }

    /** A visible category in a visible expense group, so the month lists its spent and balance. */
    private suspend fun LocalBudgetRepository.expenseCategory(): String =
        monthGroups()
            .filter { !it.flag("is_income") && !it.flag("hidden") }
            .flatMap { it.categories() }
            .first { !it.flag("hidden") && "spent" in it }
            .getValue("id")
            .jsonPrimitive.content

    private suspend fun LocalBudgetRepository.categoryMonth(
        category: String,
        field: String,
    ): Long {
        val row = monthGroups().flatMap { it.categories() }.first { it["id"]?.jsonPrimitive?.content == category }
        return checkNotNull(row[field]?.jsonPrimitive?.longOrNull) { "$field of $category is missing from the month: $row" }
    }

    private companion object {
        const val GROUP = "group"
        const val TODAY = "2026-11-21"
        const val DATE = "2026-11-20"
        const val AMOUNT = 1234L
    }
}
