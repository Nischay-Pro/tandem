package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.actual.createPayee
import app.tandemforactual.data.actual.deletePayee
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.store.BudgetChange
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncTransportException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteOperationStatus
import app.tandemforactual.data.store.budgetWrites
import app.tandemforactual.data.store.bulkIdempotencyKey
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.importBudgetWrites
import app.tandemforactual.data.store.removeBudget
import app.tandemforactual.data.store.unsentWrites
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class DirectBudgetSyncRemoteTest {
    @Test
    fun syncsTheMobileCacheIncrementally(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val remote = DirectBudgetSyncRemote(client)
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val coordinator = BudgetSyncCoordinator(repository, remote)
                val first = coordinator.synchronize("group")
                assertTrue(first.fullSnapshotApplied)
                assertTrue(repository.countVisibleRecords("group", "transaction") > 0)
                val quiet = coordinator.synchronize("group")
                assertFalse(quiet.fullSnapshotApplied)
                assertEquals(0, quiet.changesApplied)

                val budget = client.budget("group")
                val checking =
                    budget
                        .snapshot("2026-11-21")
                        .records
                        .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                        .id
                val id = UUID.randomUUID().toString()
                repository.enqueueWrite(outboxTransaction(id, checking))
                assertEquals(1, coordinator.synchronize("group").writesCommitted)
                val record = checkNotNull(remote.readTransaction("group", id, null))
                assertEquals(-1234L, record.projection.amountMinor)
                assertNull(remote.readTransaction("group", "missing", null))

                client.edit("group") { it.createPayee("Changed in Actual") }
                val changed = coordinator.synchronize("group")
                assertFalse(changed.fullSnapshotApplied)
                assertTrue(changed.changesApplied >= 1)
                val made =
                    budget
                        .snapshot("2026-11-21")
                        .records
                        .first {
                            it.type == "payee" &&
                                it.body["name"] == JsonPrimitive("Changed in Actual")
                        }.id
                client.edit("group") { it.deletePayee(made) }
                assertTrue(coordinator.synchronize("group").changesApplied >= 1)

                budget.locked {
                    budget.db.execute("DELETE FROM tandem_projection")
                    budget.db.execute("INSERT OR REPLACE INTO tandem_prefs (id, value) VALUES ('projectionCursor', '1')")
                }
                assertTrue(coordinator.synchronize("group").fullSnapshotApplied)
                assertTrue(remote.readSnapshot("group", null).records.isNotEmpty())
                server.syncFailure = "file-has-reset"
                assertFailsWith<TandemApiException> { coordinator.synchronize("group") }
            } finally {
                cache.closeDatabase()
            }
        }

    @Test
    fun skipsTheProjectionUntilTheBudgetChanges(): Unit =
        runBlocking {
            val server = FakeActualServer()
            var today = "2026-11-21"
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { today })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val remote = DirectBudgetSyncRemote(client)
            val budget = client.budget("group")
            val full = remote.readSnapshotPage("group", null, null, null, null, 100_000, null)
            val generation = full.generation

            val calls = server.syncCalls
            val quiet = remote.readChanges("group", generation, full.cursor, null, null)
            assertEquals(1, server.syncCalls - calls)
            assertFalse(quiet.resetRequired)
            assertEquals(full.cursor, quiet.nextCursor)
            assertTrue(quiet.changes.isEmpty())
            assertNull(quiet.displaySettings)

            client.edit("group") { it.createPayee("Fresh payee") }
            val added = remote.readChanges("group", generation, quiet.nextCursor, null, null)
            assertFalse(added.resetRequired)
            assertTrue(added.nextCursor.toLong() > full.cursor.toLong())
            assertNotNull(added.displaySettings)
            val payee =
                added.changes
                    .filterIsInstance<BudgetChange.Upsert>()
                    .single { it.record.bodyJson.contains("Fresh payee") }
                    .record.recordId
            assertEquals(served(remote.readSnapshot("group", null)), servedRows(budget))
            assertTrue(remote.readChanges("group", generation, added.nextCursor, null, null).changes.isEmpty())

            client.edit("group") { it.deletePayee(payee) }
            val removed = remote.readChanges("group", generation, added.nextCursor, null, null)
            assertTrue(removed.changes.isNotEmpty())
            assertEquals(served(remote.readSnapshot("group", null)), servedRows(budget))

            today = "2026-11-22"
            assertNotNull(remote.readChanges("group", generation, removed.nextCursor, null, null).displaySettings)
            assertTrue(remote.readChanges("group", generation, "1", null, null).resetRequired)
            assertTrue(remote.readChanges("group", "other", removed.nextCursor, null, null).resetRequired)
        }

    private fun servedRows(budget: ActualDirectBudget) =
        budget.db.query("SELECT type, id, revision FROM tandem_projection").associate {
            (it["type"] as String to it["id"] as String) to it["revision"] as String
        }

    private fun served(snapshot: app.tandemforactual.data.store.RemoteBudgetSnapshot) =
        snapshot.records.associate { (it.recordType to it.recordId) to it.revision }

    private suspend fun pagedCheckingAccount(remote: DirectBudgetSyncRemote): String {
        val first = remote.readSnapshotPage("group", null, null, null, null, 5, null)
        assertTrue(first.hasMore)
        val second = remote.readSnapshotPage("group", first.generation, first.cursor, first.nextAfterType, first.nextAfterId, 5, null)
        assertEquals(first.records.size, second.records.size)
        assertTrue(second.records.none { it in first.records })
        val moved = remote.readSnapshotPage("group", first.generation, "stale", first.nextAfterType, first.nextAfterId, 5, null)
        assertTrue(moved.resetRequired)
        assertTrue(moved.records.isEmpty())
        val lost = remote.readSnapshotPage("group", first.generation, first.cursor, "transaction", "gone", 5, null)
        assertTrue(lost.resetRequired)
        val all = remote.readSnapshotPage("group", null, null, null, null, 100_000, null)
        assertFalse(all.hasMore)
        assertNull(all.nextAfterId)
        val head = all.records.first()
        val finished = remote.readSnapshotPage("group", all.generation, all.cursor, head.recordType, head.recordId, 5, null)
        assertTrue(finished.resetRequired)

        return all.records.first { it.recordType == "account" && it.bodyJson.contains("\"Checking\"") }.recordId
    }

    private suspend fun createsUpdatesAndDeletes(
        remote: DirectBudgetSyncRemote,
        checking: String,
    ): String {
        val id = UUID.randomUUID().toString()
        val created =
            remote.submitOperation(
                op(
                    "CREATE",
                    id,
                    """{"account":"$checking","amount":-500,"date":"2026-11-19","payee":null,"category":null,"notes":null,"cleared":false}""",
                ),
                null,
            )
        assertEquals(RemoteOperationStatus.COMMITTED, created.status)
        val base = remote.readTransaction("group", id, null)!!.bodyJson
        assertEquals(
            RemoteOperationStatus.COMMITTED,
            remote.submitOperation(op("UPDATE", id, """{"amount":-700}""", base), null).status,
        )
        val stale = remote.submitOperation(op("UPDATE", id, """{"amount":-900}""", base), null)
        assertEquals(RemoteOperationStatus.CONFLICT, stale.status)
        assertEquals("transaction-conflict", stale.errorCode)
        val invalid =
            assertFailsWith<BudgetSyncRemoteException> {
                remote.submitOperation(op("UPDATE", "missing", """{"amount":-1}"""), null)
            }
        assertEquals("invalid_request", invalid.errorCode)
        assertTrue(invalid.isDefinitiveClientError)
        assertEquals(
            RemoteOperationStatus.CONFLICT,
            remote.submitOperation(op("UPDATE", "missing", """{"amount":-1}""", base), null).status,
        )
        val rejected =
            remote.submitOperation(
                op(
                    "CREATE",
                    UUID.randomUUID().toString(),
                    """{"account":"missing","amount":-5,"date":"2026-11-19","payee":null,"category":null,"notes":null,"cleared":false}""",
                ),
                null,
            )
        assertEquals(RemoteOperationStatus.REJECTED, rejected.status)
        assertEquals(
            RemoteOperationStatus.COMMITTED,
            remote.submitOperation(op("DELETE", id, "{}", remote.readTransaction("group", id, null)!!.bodyJson), null).status,
        )
        return id
    }

    private suspend fun holdsWritesUntilOnline(
        server: FakeActualServer,
        remote: DirectBudgetSyncRemote,
        checking: String,
    ) {
        val pendingId = UUID.randomUUID().toString()
        val pending =
            op(
                "CREATE",
                pendingId,
                """{"account":"$checking","amount":-42,"date":"2026-11-19","payee":null,"category":null,"notes":null,"cleared":false}""",
            )
        server.syncFailure = "token-expired"
        val awaiting = assertFailsWith<BudgetSyncRemoteException> { remote.submitOperation(pending, null) }
        assertTrue(awaiting.awaitingUpload)
        assertTrue(awaiting.isRetryableBeforeSubmission)
        assertFalse(awaiting.isDefinitiveClientError)
        val rejectedOffline =
            remote.submitOperation(
                op(
                    "CREATE",
                    UUID.randomUUID().toString(),
                    """{"account":"missing","amount":-5,"date":"2026-11-19","payee":null,"category":null,"notes":null,"cleared":false}""",
                ),
                null,
            )
        assertEquals(RemoteOperationStatus.REJECTED, rejectedOffline.status)
        server.syncFailure = null
        assertEquals(RemoteOperationStatus.COMMITTED, remote.submitOperation(pending, null).status)
        assertEquals(-42L, remote.readTransaction("group", pendingId, null)!!.projection.amountMinor)
    }

    private fun op(
        action: String,
        recordId: String,
        patch: String,
        base: String? = null,
        budgetId: String = "group",
        recordType: String = "transaction",
    ) = OutboxOperationEntity(
        UUID.randomUUID().toString(),
        UUID.randomUUID().toString(),
        budgetId,
        recordType,
        recordId,
        action,
        null,
        base,
        patch,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        "queued",
        0,
        null,
        null,
        1L,
        1L,
    )

    @Test
    fun learnsACategoryOnlyFromFormSavesSentOnTheirOwn(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val remote = DirectBudgetSyncRemote(client)
            val budget = client.budget("group")
            val records = budget.snapshot("2026-11-21").records
            val checking = records.first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }.id
            val groceries = records.first { it.type == "category" && it.body["name"] == JsonPrimitive("Groceries") }.id
            val bakery = client.edit("group") { it.createPayee("Harbour Bakery") }

            fun entry(
                day: Int,
                teaches: Boolean,
                key: String = UUID.randomUUID().toString(),
            ) = op(
                "CREATE",
                UUID.randomUUID().toString(),
                """{"account":"$checking","amount":-850,"date":"2026-11-0$day","payee":"$bakery","category":"$groceries",""" +
                    """"notes":null,"cleared":false${if (teaches) ""","teaches_categories":true""" else ""}}""",
            ).copy(idempotencyKey = key)

            suspend fun learnedRules() = budget.locked { budget.db.query("SELECT id FROM rules WHERE tombstone = 0").size }

            remote.submitOperation(entry(1, teaches = false), null)
            remote.submitOperation(entry(2, teaches = true, key = bulkIdempotencyKey("group-edit", UUID.randomUUID().toString())), null)
            remote.submitOperation(entry(3, teaches = false), null)
            val before = learnedRules()
            remote.submitOperation(entry(4, teaches = true), null)

            assertEquals(before + 1, learnedRules())
        }

    @Test
    fun sendsAnAddThatWasQueuedAsItsWholeRecord(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val remote = DirectBudgetSyncRemote(client)
            val checking = pagedCheckingAccount(remote)
            val id = UUID.randomUUID().toString()
            val record =
                """{"id":"$id","account":"$checking","amount":-500,"date":"2026-11-19","payee":null,"category":null,"notes":"edited",""" +
                    """"cleared":true,"reconciled":null,"importedPayee":"Harbour Bakery","schedule":null,"transferId":null,""" +
                    """"isParent":false,"subtransactions":[]}"""

            assertEquals(RemoteOperationStatus.COMMITTED, remote.submitOperation(op("CREATE", id, record), null).status)

            val sent = BudgetSyncJson.parseJsonObject(remote.readTransaction("group", id, null)!!.bodyJson)
            assertEquals(JsonPrimitive("edited"), sent["notes"])
            assertEquals(JsonPrimitive(true), sent["cleared"])
            assertEquals(JsonPrimitive("Harbour Bakery"), sent["importedPayee"])
            assertTrue(sent["payee"] is JsonPrimitive && sent["payee"] != JsonNull)
        }

    @Test
    fun appliesOutboxOperationsAndPagesSnapshots(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val client = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val remote = DirectBudgetSyncRemote(client)
            val checking = pagedCheckingAccount(remote)
            val id = createsUpdatesAndDeletes(remote, checking)
            holdsWritesUntilOnline(server, remote, checking)
            listOf(op("MOVE", id, "{}"), op("CREATE", id, "{}", recordType = "payee"), op("CREATE", id, "[]")).forEach { refused ->
                val failure = assertFailsWith<BudgetSyncTransportException> { remote.submitOperation(refused, null) }
                assertIs<TandemApiException>(failure.cause)
            }

            client.budget("group").closeNow()
            files.open("group")!!.apply { execute("UPDATE tandem_direct_sync SET group_id = 'other'") }.close()
            val reopened = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
            reopened.signInWithPassword("https://budget.example", "test", "Phone")
            assertFailsWith<Exception> { reopened.budget("group") }
            val defaults = TandemApiClient()
            assertEquals(10, defaults.today().length)
        }

    @Test
    fun uncertainWritesResolveFromTheOutcomeStoredInTheBudget(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val remote = DirectBudgetSyncRemote(client)
                val coordinator = BudgetSyncCoordinator(repository, remote)
                coordinator.synchronize("group")
                val checking =
                    client
                        .budget("group")
                        .snapshot("2026-11-21")
                        .records
                        .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                        .id

                suspend fun uncertain(
                    account: String,
                    apply: Boolean,
                ): String {
                    val id = UUID.randomUUID().toString()
                    val patch =
                        """{"account":"$account","amount":-300,"date":"2026-11-20","payee":null,"category":null,"notes":null,"cleared":false}"""
                    val request =
                        LocalWriteRequest(
                            operationId = UUID.randomUUID().toString(),
                            idempotencyKey = UUID.randomUUID().toString(),
                            budgetId = "group",
                            recordType = "transaction",
                            recordId = id,
                            action = LocalWriteAction.CREATE,
                            baseRevision = null,
                            baseSnapshotJson = null,
                            patchJson = patch,
                            optimisticJson = """{"id":"$id","account":"$account","amount":-300,"date":"2026-11-20"}""",
                            createdAtEpochMs = 1L,
                            optimisticProjection =
                                app.tandemforactual.data.store
                                    .LocalRecordProjection("2026-11-20", account, null, null, -300, null),
                        )
                    val entry = repository.enqueueWrite(request).operation
                    if (apply) remote.submitOperation(entry, null)
                    cache.outboxDao().put(entry.copy(status = "uncertain"))
                    return id
                }
                val applied = uncertain(checking, apply = true)
                val neverApplied = uncertain(checking, apply = false)
                val rejected = uncertain("missing", apply = true)

                val result = coordinator.synchronize("group")

                assertEquals(2, result.writesCommitted)
                assertEquals(1, result.writesRejected)
                val statuses = repository.budgetWrites("group").associate { it.recordId to it.status }
                assertEquals("committed", statuses[applied])
                assertEquals("committed", statuses[neverApplied])
                assertEquals("rejected", statuses[rejected])
                val ids =
                    client
                        .budget("group")
                        .snapshot("2026-11-21")
                        .records
                        .filter { it.type == "transaction" }
                        .map { it.id }
                assertEquals(1, ids.count { it == applied })
                assertEquals(1, ids.count { it == neverApplied })
            } finally {
                cache.closeDatabase()
            }
        }

    @Test
    fun editsQueuedBeforeAResetReplayOnceAgainstTheFreshDownload(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
                val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(client))
                coordinator.synchronize("group")
                val checking =
                    client
                        .budget("group")
                        .snapshot("2026-11-21")
                        .records
                        .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                        .id

                fun create(id: String) =
                    LocalWriteRequest(
                        operationId = UUID.randomUUID().toString(),
                        idempotencyKey = UUID.randomUUID().toString(),
                        budgetId = "group",
                        recordType = "transaction",
                        recordId = id,
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshotJson = null,
                        patchJson =
                            buildJsonObject {
                                put("account", checking)
                                put("amount", -500)
                                put("date", "2026-11-20")
                                put("payee", null as String?)
                                put("category", null as String?)
                                put("notes", id)
                                put("cleared", false)
                            }.toString(),
                        optimisticJson =
                            buildJsonObject {
                                put("id", id)
                                put("account", checking)
                                put("amount", -500)
                                put("date", "2026-11-20")
                            }.toString(),
                        createdAtEpochMs = 1L,
                        optimisticProjection =
                            app.tandemforactual.data.store.LocalRecordProjection(
                                recordDate = "2026-11-20",
                                accountId = checking,
                                categoryId = null,
                                payeeId = null,
                                amountMinor = -500,
                                budgetMonth = null,
                            ),
                    )
                val uploaded = UUID.randomUUID().toString()
                val waiting = UUID.randomUUID().toString()
                repository.enqueueWrite(create(uploaded))
                assertEquals(1, coordinator.synchronize("group").writesCommitted)
                repository.enqueueWrite(create(waiting))
                val sent = repository.budgetWrites("group").first { it.recordId == uploaded }
                cache.outboxDao().put(sent.copy(status = "uncertain"))

                client.retireBudget("group")
                val replay = repository.unsentWrites("group")
                repository.removeBudget("group")
                repository.importBudgetWrites(replay)
                assertEquals(2, coordinator.synchronize("group").writesCommitted)

                val ids =
                    client
                        .budget("group")
                        .snapshot("2026-11-21")
                        .records
                        .filter { it.type == "transaction" }
                        .map { it.id }
                assertEquals(1, ids.count { it == uploaded })
                assertEquals(1, ids.count { it == waiting })
            } finally {
                cache.closeDatabase()
            }
        }

    @Test
    fun backgroundSyncAndTheAppShareOneBudgetFileSafely(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val app = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
            val background = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" })
            app.signInWithPassword("https://budget.example", "test", "Phone")
            background.signInWithPassword("https://budget.example", "test", "Phone")
            app.budget("group").sync()
            background.edit("group") { it.createPayee("From background") }
            app.edit("group") { it.createPayee("From the app") }
            background.edit("group") { it.createPayee("Background again") }
            app.budget("group").sync()
            val names =
                app
                    .budget("group")
                    .snapshot("2026-11-21")
                    .records
                    .filter { it.type == "payee" }
                    .map { it.body["name"] }
            assertTrue(JsonPrimitive("From background") in names)
            assertTrue(JsonPrimitive("Background again") in names)
        }

    @Test
    fun theAppAndBackgroundSyncCanWriteToOneBudgetAtTheSameTime(): Unit =
        runBlocking(Dispatchers.Default) {
            val server = FakeActualServer()
            val files = TempBudgetFiles()
            val clients = List(3) { TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }) }
            clients.forEach { it.signInWithPassword("https://budget.example", "test", "Phone") }
            clients.first().budget("group").sync()
            val names = List(45) { "Payee $it" }
            names
                .mapIndexed { index, name ->
                    val client = clients[index % clients.size]
                    async {
                        client.edit("group") { it.createPayee(name) }
                        if (index % 5 == 0) client.budget("group").sync()
                    }
                }.forEach { it.await() }
            clients.forEach { it.budget("group").sync() }
            val other = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            other.signInWithPassword("https://budget.example", "test", "Tablet")
            val budget = other.budget("group").also { it.sync() }
            val payees =
                budget
                    .snapshot("2026-11-21")
                    .records
                    .filter { it.type == "payee" }
                    .map { it.body["name"] }
            names.forEach { name -> assertEquals(1, payees.count { it == JsonPrimitive(name) }, name) }
        }

    @Test
    fun aDueBankSyncIsClaimedOncePerInterval(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val preferences =
                    app.tandemforactual.data.store
                        .AppPreferencesStore(cache)
                val checking =
                    client
                        .budget("group")
                        .snapshot("2026-11-21")
                        .records
                        .first { it.type == "account" && it.body["name"] == JsonPrimitive("Checking") }
                        .id
                val now = System.currentTimeMillis()
                assertFalse(client.claimDueBankSync("group", null, preferences, now), "automatic syncing is off")
                client.setBudgetBankSyncInterval("group", 60, null)
                client.edit("group") { it.linkBankAccount(checking, "simpleFin", "SF-1", "org", "Credit Union") }
                assertTrue(client.claimDueBankSync("group", null, preferences, now))
                assertFalse(client.claimDueBankSync("group", null, preferences, now + 30 * 60_000), "a failed attempt waits")
                assertTrue(client.claimDueBankSync("group", null, preferences, now + 61 * 60_000))
            } finally {
                cache.closeDatabase()
            }
        }

    @Test
    fun backsUpTheWholeBudgetSoActualCanImportIt(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = TandemApiClient(http = server.http, budgetFiles = TempBudgetFiles(), today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")
            client.budget("group").sync()
            val planning = """{"format":"tandem-planning-backup","version":1,"records":[]}"""
            val plain = client.budgetBackup("group", null, "Household", planning, passphrase = null).bytes
            val opened =
                openBackupBytes(plain, null)
            opened as app.tandemforactual.data.planning.OpenedBackup.Contents
            assertEquals(emptyList(), opened.planningRecords)
            assertEquals("group" to "Household", opened.budgetId to opened.budgetName)
            assertTrue(opened.metadataJson!!.contains(""""budgetName":"Household""""))
            val copy =
                kotlin.io.path
                    .createTempFile(suffix = ".sqlite")
                    .toFile()
                    .apply { writeBytes(opened.database!!) }
            val restored =
                app.tandemforactual.data.actual.ActualDatabase(
                    androidx.sqlite.driver.bundled
                        .BundledSQLiteDriver()
                        .open(copy.path),
                )
            val live =
                client
                    .budget("group")
                    .snapshot("2026-11-21")
                    .records
                    .count { it.type == "transaction" }
            assertEquals(live.toLong(), restored.first("SELECT count(*) AS n FROM v_transactions")!!["n"])
            restored.close()
            copy.delete()

            val sealed = client.budgetBackup("group", null, "Household", null, passphrase = "secret").bytes
            assertEquals(
                app.tandemforactual.data.planning.OpenedBackup.WrongPassphrase,
                openBackupBytes(sealed, "nope"),
            )
            val unsealed =
                openBackupBytes(sealed, "secret") as app.tandemforactual.data.planning.OpenedBackup.Contents
            assertNull(unsealed.planningRecords)
            assertEquals("Household", unsealed.budgetName)
            assertEquals(
                "not_supported",
                assertFailsWith<TandemApiException> {
                    TandemApiClient().budgetBackup("group", null, "x", null, null)
                }.errorCode,
            )
        }
}

private fun outboxTransaction(
    id: String,
    checking: String,
): LocalWriteRequest =
    LocalWriteRequest(
        operationId = UUID.randomUUID().toString(),
        idempotencyKey = UUID.randomUUID().toString(),
        budgetId = "group",
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson =
            buildJsonObject {
                put("account", checking)
                put("amount", -1234)
                put("date", "2026-11-20")
                put("payee", null as String?)
                put("category", null as String?)
                put("notes", "from the outbox")
                put("cleared", false)
            }.toString(),
        optimisticJson =
            buildJsonObject {
                put("id", id)
                put("account", checking)
                put("amount", -1234)
                put("date", "2026-11-20")
                put("notes", "from the outbox")
            }.toString(),
        createdAtEpochMs = 1L,
        optimisticProjection =
            app.tandemforactual.data.store.LocalRecordProjection(
                recordDate = "2026-11-20",
                accountId = checking,
                categoryId = null,
                payeeId = null,
                amountMinor = -1234,
                budgetMonth = null,
            ),
    )
