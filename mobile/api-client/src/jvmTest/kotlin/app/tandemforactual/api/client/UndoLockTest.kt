package app.tandemforactual.api.client

import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Undo while the server is slow to answer: other saves go ahead, and the undo still sees them. */
class UndoLockTest {
    private var reason: ReadOnlyReason? = null

    private class Undoing(
        val server: FakeActualServer,
        val client: TandemApiClient,
        val budget: ActualDirectBudget,
        val entry: String,
        val change: String,
        scope: CoroutineScope,
    ) : CoroutineScope by scope {
        suspend fun body() = checkNotNull(budget.transactionRecord(entry)).body

        suspend fun note() = body()["notes"]

        /** A save that only touches the device. */
        suspend fun save(
            operation: String,
            note: String,
        ) = withTimeout(TIMEOUT) {
            budget.submit(operation, entry, "update", notes(note), body())
        }

        suspend fun awaitSync(after: Int) = withTimeout(TIMEOUT) { while (server.syncCalls <= after) delay(POLL) }
    }

    private fun undoing(block: suspend Undoing.() -> Unit): Unit =
        runBlocking(Dispatchers.Default) {
            val server = FakeActualServer()
            val client =
                TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { TODAY }, writeLock = WriteLock { reason })
            try {
                client.signInWithPassword("https://budget.example", "test", "Phone")
                val budget = client.budget("group").also { it.sync() }
                val entry =
                    budget
                        .snapshot(TODAY)
                        .records
                        .first { it.type == "transaction" && it.body.isPlain() }
                        .id
                val base = checkNotNull(budget.transactionRecord(entry)).body
                budget.submit("first", entry, "update", notes("Farmers market"), base)
                val change = budget.changeHistory(1).single().id
                Undoing(server, client, budget, entry, change, this).block()
            } finally {
                client.close()
            }
        }

    @Test
    fun savesDoNotWaitForAnUndoStuckOnTheServer() =
        undoing {
            val before = CompletableDeferred<Unit>()
            val after = CompletableDeferred<Unit>()
            server.syncGate = before
            val calls = server.syncCalls
            val undo = async { client.undoBudgetChange("group", change, null) }
            awaitSync(calls)

            save("second", "Market stall")
            server.syncGate = after
            before.complete(Unit)
            awaitSync(calls + 1)
            withTimeout(TIMEOUT) { budget.transactionRecord(entry) }
            save("third", "Corner shop")
            after.complete(Unit)

            // The save made while the server was silent came first, so the undo leaves it alone.
            assertEquals(1, undo.await().skipped)
            assertEquals(JsonPrimitive("Corner shop"), note())
        }

    @Test
    fun anUndoWritesNothingWhenEditingIsLockedWhileItWaits() =
        undoing {
            val gate = CompletableDeferred<Unit>()
            server.syncGate = gate
            val calls = server.syncCalls
            val undo = async { runCatching { budget.undoChange(change, { emptySet() }) { emptyList() } } }
            awaitSync(calls)

            reason = ReadOnlyReason.LOCKED
            gate.complete(Unit)

            assertFailsWith<BudgetReadOnlyException> { undo.await().getOrThrow() }
            assertEquals(JsonPrimitive("Farmers market"), note())
        }

    @Test
    fun theDeviceHistoryNeedsNoServerAndFetchingDoes() =
        undoing {
            server.unreachableHosts += "budget.example"

            assertEquals(change, client.deviceChangeHistory("group", null).newest())
            assertEquals(client.deviceChangeHistory("group", null), client.budgetChangeHistory("group", null))
            assertFailsWith<TandemApiException> { client.fetchBudgetChanges("group", null) }

            server.unreachableHosts.clear()
            client.fetchBudgetChanges("group", null)
            assertEquals(change, client.deviceChangeHistory("group", null).newest())
        }

    private companion object {
        const val TODAY = "2026-11-21"
        const val TIMEOUT = 5_000L
        const val POLL = 5L

        fun BudgetChangeHistory.newest() = changes.first().id

        fun notes(text: String) = JsonObject(mapOf("notes" to JsonPrimitive(text)))

        fun JsonObject.isPlain() =
            this["isParent"] != JsonPrimitive(true) &&
                this["isChild"] != JsonPrimitive(true) &&
                this["reconciled"] != JsonPrimitive(true) &&
                this["transferId"]?.let { it.toString() == "null" } != false
    }
}
