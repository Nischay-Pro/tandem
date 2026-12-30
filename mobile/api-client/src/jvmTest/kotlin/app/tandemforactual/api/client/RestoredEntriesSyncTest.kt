package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetChangePage
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.activityMonthSums
import app.tandemforactual.data.store.applyChangePage
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.isWaitingDelete
import app.tandemforactual.data.store.ownTransactionEdits
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What this device deleted and something later brought back shows again after the next sync. */
class RestoredEntriesSyncTest {
    @Test
    fun aRemovedSplitLineShowsAgainAfterTheEditIsUndone() =
        withApp {
            val id = createSplit()
            val lines = shownLines(id)
            val whole = shownCount()

            update(id, "subtransactions" to JsonArray(listOf(lines[0].line(), lines[1].line(-2_800))))
            assertEquals(2, shownLines(id).size)
            undoLatest()

            assertEquals(listOf(-3_500L, -1_800L, -1_000L), shownLines(id).map { it.amountMinor })
            assertEquals(whole, shownCount())
        }

    @Test
    fun aLineRestoredByAnotherDeviceShowsAtTheNextSync() =
        withApp {
            val id = createSplit()
            val lines = shownLines(id)
            val whole = shownCount()
            update(id, "subtransactions" to JsonArray(listOf(lines[0].line(), lines[1].line(-2_800))))

            restoreElsewhere()
            coordinator.synchronize(GROUP)

            assertEquals(3, shownLines(id).size)
            assertEquals(whole, shownCount())
        }

    @Test
    fun aDeletedSplitShowsWithItsLinesAgainAfterTheDeleteIsUndone() =
        withApp {
            val id = createSplit()
            val whole = shownCount()

            delete(id)
            assertEquals(whole - 4, shownCount())
            undoLatest()

            assertEquals(3, shownLines(id).size)
            assertEquals(whole, shownCount())
        }

    @Test
    fun aDeletedEntryShowsAgainAfterTheDeleteIsUndone() =
        withApp {
            val id = create("account" to json(checking), "amount" to json(-2_500), "date" to json(DATE))
            val whole = shownCount()

            delete(id)
            undoLatest()

            assertEquals(whole, shownCount())
        }

    @Test
    fun theOtherSideOfATransferShowsAgainAfterTheEditThatRemovedItIsUndone() =
        withApp {
            val id =
                create(
                    "account" to json(checking),
                    "amount" to json(-2_500),
                    "date" to json(DATE),
                    "payee" to json(savingsPayee),
                )
            val whole = shownCount()

            update(id, "payee" to JsonPrimitive(null as String?))
            assertEquals(whole - 1, shownCount())
            undoLatest()

            assertEquals(whole, shownCount())
        }

    @Test
    fun aCopyThatStillHidesARestoredLineRecoversAtTheNextSync() =
        withApp {
            val id = createSplit()
            val whole = shownCount()
            val line = shownLines(id).last()
            cache.budgetRecordDao().put(line.copy(localDeleted = true))

            coordinator.synchronize(GROUP)

            assertEquals(whole, shownCount())
        }

    @Test
    fun aHiddenLineThatIsAliveStaysInTheSplitEditorAndOnlyAWaitingDeleteLeavesIt() =
        withApp {
            val id = createSplit()
            val line = shownLines(id).last()
            cache.budgetRecordDao().put(line.copy(localDeleted = true))

            assertFalse(repository.isWaitingDelete(GROUP, line.recordId))
            enqueue(line.recordId, LocalWriteAction.DELETE, emptyMap())

            assertTrue(repository.isWaitingDelete(GROUP, line.recordId))
        }

    @Test
    fun theFiguresAreRightOnceTheRestoredLineShows() =
        withApp {
            val id = createSplit()
            val lines = shownLines(id)
            val spent = repository.activityMonthSums(GROUP, "2026-11")

            update(id, "subtransactions" to JsonArray(listOf(lines[0].line(), lines[1].line(-2_800))))
            undoLatest()

            assertEquals(-6_300L, shownLines(id).sumOf { it.amountMinor ?: 0 })
            assertEquals(spent, repository.activityMonthSums(GROUP, "2026-11"))
        }

    @Test
    fun aDeleteStillWaitingStaysHiddenWhenTheServerStateArrives() =
        withApp {
            val split = createSplit()
            val lines = shownLines(split)
            val plain = create("account" to json(checking), "amount" to json(-900), "date" to json(DATE))
            val transfer =
                create("account" to json(checking), "amount" to json(-700), "date" to json(DATE), "payee" to json(savingsPayee))
            val whole = shownCount()

            enqueue(split, LocalWriteAction.UPDATE, mapOf("subtransactions" to JsonArray(listOf(lines[0].line(), lines[1].line(-2_800)))))
            enqueue(plain, LocalWriteAction.DELETE, emptyMap())
            enqueue(transfer, LocalWriteAction.DELETE, emptyMap())
            val hidden = shownCount()
            assertEquals(whole - 4, hidden)
            val state = checkNotNull(cache.budgetSyncStateDao().find(GROUP))
            val cursor = checkNotNull(state.cursor)
            val server = remote.readSnapshot(GROUP, null).records.map { BudgetChange.Upsert(it.copy(generation = state.generation)) }
            repository.applyChangePage(BudgetChangePage(GROUP, state.generation, cursor, cursor, server))

            assertEquals(hidden, shownCount())
        }

    private fun withApp(block: suspend App.() -> Unit): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                client.signInWithPassword("https://budget.example", "test", "Phone")
                val app = App(server, client, cache)
                app.coordinator.synchronize(GROUP)
                app.accounts()
                app.block()
            } finally {
                cache.closeDatabase()
                client.close()
            }
        }

    private class App(
        private val server: FakeActualServer,
        val client: TandemApiClient,
        val cache: TandemDatabase,
    ) {
        val remote = DirectBudgetSyncRemote(client)
        val repository = LocalBudgetRepository(cache) { NOW }
        val coordinator = BudgetSyncCoordinator(repository, remote)
        private var made = 0L
        lateinit var checking: String
        lateinit var savingsPayee: String

        private suspend fun records() = client.budget(GROUP).snapshot(TODAY).records

        suspend fun accounts() {
            val all = records()
            checking = all.first { it.type == "account" && it.body["name"] == json("Checking") }.id
            val savings = all.first { it.type == "account" && it.body["name"] == json("Savings") }.id
            savingsPayee = all.first { it.type == "payee" && it.body["transfer_acct"] == json(savings) }.id
        }

        suspend fun shownCount() = repository.countVisibleRecords(GROUP, "transaction")

        suspend fun shownLines(parent: String) =
            cache
                .budgetRecordDao()
                .findSplitChildren(GROUP, parent)
                .filter { !it.localDeleted && !it.remoteDeleted }
                .sortedBy { it.amountMinor }

        fun BudgetRecordEntity.line(amount: Long = checkNotNull(amountMinor)) =
            JsonObject(mapOf("id" to json(recordId), "amount" to json(amount), "notes" to json(notes.orEmpty())))

        suspend fun create(vararg fields: Pair<String, JsonElement>): String {
            val id = UUID.randomUUID().toString()
            val blank = listOf("payee", "category", "notes").associateWith { JsonPrimitive(null as String?) }
            enqueue(id, LocalWriteAction.CREATE, blank + ("cleared" to JsonPrimitive(false)) + fields)
            send()
            return id
        }

        private suspend fun send() {
            val pass = coordinator.synchronize(GROUP)
            val left = cache.outboxDao().findPending(GROUP).map { "${it.action} ${it.status} ${it.lastErrorCode} ${it.patchJson}" }
            assertEquals(1, pass.writesCommitted, left.toString())
        }

        suspend fun createSplit(): String {
            val lines =
                listOf("Groceries" to -3_500L, "Household" to -1_800L, "Pharmacy" to -1_000L).map { (notes, amount) ->
                    JsonObject(mapOf("amount" to json(amount), "notes" to json(notes)))
                }
            return create(
                "account" to json(checking),
                "amount" to json(-6_300),
                "date" to json(DATE),
                "subtransactions" to JsonArray(lines),
            )
        }

        suspend fun update(
            id: String,
            vararg patch: Pair<String, JsonElement>,
        ) {
            enqueue(id, LocalWriteAction.UPDATE, patch.toMap())
            send()
        }

        suspend fun delete(id: String) {
            enqueue(id, LocalWriteAction.DELETE, emptyMap())
            send()
        }

        suspend fun enqueue(
            id: String,
            action: LocalWriteAction,
            patch: Map<String, JsonElement>,
        ) {
            val current = cache.budgetRecordDao().find(GROUP, "transaction", id)
            val base = current?.remoteJson?.let { Json.parseToJsonElement(it).jsonObject }
            val after = JsonObject((base ?: JsonObject(mapOf("id" to json(id)))) + patch)
            repository.enqueueWrite(
                LocalWriteRequest(
                    operationId = UUID.randomUUID().toString(),
                    idempotencyKey = UUID.randomUUID().toString(),
                    budgetId = GROUP,
                    recordType = "transaction",
                    recordId = id,
                    action = action,
                    baseRevision = current?.remoteRevision,
                    baseSnapshotJson = base?.toString(),
                    patchJson = JsonObject(patch).toString(),
                    optimisticJson = after.takeUnless { action == LocalWriteAction.DELETE }?.toString(),
                    createdAtEpochMs = ++made,
                    optimisticProjection =
                        LocalRecordProjection(
                            recordDate = after.text("date"),
                            accountId = after.text("account"),
                            categoryId = after.text("category"),
                            payeeId = after.text("payee"),
                            amountMinor = after.text("amount")?.toLong(),
                            budgetMonth = null,
                        ).takeUnless { action == LocalWriteAction.DELETE },
                ),
            )
        }

        /** Another install of the app, signed in to the same server, undoes the latest change. Closing it would close the server. */
        suspend fun restoreElsewhere() {
            val other = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY })
            other.signInWithPassword("https://budget.example", "test", "Tablet")
            other.budget(GROUP).sync()
            val latest = other.budgetChangeHistory(GROUP, null).changes.first()
            other.undoBudgetChange(GROUP, latest.id, null)
            other.budget(GROUP).sync()
        }

        suspend fun undoLatest() {
            val latest = client.budgetChangeHistory(GROUP, null).changes.first()
            client.undoBudgetChange(GROUP, latest.id, null) { repository.ownTransactionEdits(GROUP, it) }
            coordinator.synchronize(GROUP)
        }

        private fun JsonObject.text(name: String) = get(name)?.jsonPrimitive?.takeUnless { it.toString() == "null" }?.content
    }

    private companion object {
        const val GROUP = "group"
        const val TODAY = "2026-11-21"
        const val DATE = "2026-11-20"
        const val NOW = 1_795_255_200_000L

        fun json(value: String) = JsonPrimitive(value)

        fun json(value: Long) = JsonPrimitive(value)

        fun json(value: Int) = JsonPrimitive(value)
    }
}
