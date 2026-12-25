package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class LocalReferenceRemapsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun remapPendingCategoryReferencesRewritesMatchingQueuedTransactionsOnly() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-remap", categoryId = "temporary-category"),
                        transaction(recordId = "txn-keep", categoryId = "other-category"),
                    ),
                )
                repository.queueReference(
                    "remap",
                    "txn-remap",
                    "category",
                    "temporary-category",
                    PROJECTION.copy(categoryId = "temporary-category"),
                )
                repository.queueReference("keep", "txn-keep", "category", "other-category", PROJECTION.copy(categoryId = "other-category"))

                assertEquals(
                    1,
                    repository.remapPendingCategoryReferences(
                        BUDGET,
                        "temporary-category",
                        "actual-category",
                    ),
                )
                val remapped = repository.findWrite("op-remap")
                assertNotNull(remapped)
                assertEquals("""{"category":"actual-category"}""", remapped.patchJson)
                assertEquals(
                    """{"id":"txn-remap","amount":1200,"category":"actual-category"}""",
                    remapped.optimisticJson,
                )
                assertEquals("actual-category", remapped.optimisticCategoryId)
                assertEquals(
                    "actual-category",
                    repository.findRecord(BUDGET, "transaction", "txn-remap")?.categoryId,
                )
                val unchanged = repository.findWrite("op-keep")
                assertNotNull(unchanged)
                assertEquals("""{"category":"other-category"}""", unchanged.patchJson)
                assertEquals("other-category", unchanged.optimisticCategoryId)
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingPayeeReferencesRewritesTheSplitLinesTheirRowsAndWritesNotYetSent() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                val lines =
                    """[{"amount":-2500,"category":"food","payee":"temporary-payee"},""" +
                        """{"amount":-1500,"category":"food","payee":"market"}]"""
                val split =
                    """{"id":"txn-split","account":"checking","date":"2026-11-20","amount":-4000,"isParent":true,""" +
                        """"subtransactions":$lines}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -4_000L, null)
                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "op-split",
                        idempotencyKey = "key-split",
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "txn-split",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshotJson = null,
                        patchJson = split,
                        optimisticJson = split,
                        createdAtEpochMs = 100L,
                        optimisticProjection = projection,
                    ),
                )
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find("op-split")).copy(status = "uncertain"))

                assertEquals(1, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))

                val rewritten = checkNotNull(outbox.find("op-split"))
                val expected = lines.replace("temporary-payee", "actual-payee")
                assertEquals(expected, linesOf(rewritten.patchJson))
                assertEquals(expected, linesOf(checkNotNull(rewritten.optimisticJson)))
                val children = database.budgetRecordDao().findSplitChildren(BUDGET, "txn-split").sortedBy { it.recordId }
                assertEquals(listOf("actual-payee", "market"), children.map { it.payeeId })
                assertEquals(true, children.first().localJson?.contains("actual-payee"))
                assertEquals(0, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingCategoryReferencesRewritesSplitPartsAndLeavesTheSplitUncategorized() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction(recordId = "txn-split", categoryId = null)))
                val lines = """[{"category":"food","amount":4000},{"category":"temporary-category","amount":6000},"odd"]"""
                repository.enqueueWrite(
                    updateRequest(
                        operationId = "op-split",
                        idempotencyKey = "key-split",
                        recordId = "txn-split",
                        patch = """{"subtransactions":$lines}""",
                        optimistic = """{"id":"txn-split","amount":10000,"subtransactions":$lines}""",
                        projection = PROJECTION.copy(categoryId = null),
                    ),
                )

                assertEquals(1, repository.remapPendingCategoryReferences(BUDGET, "temporary-category", "food"))

                val remapped = assertNotNull(repository.findWrite("op-split"))
                val expected = """[{"category":"food","amount":4000},{"category":"food","amount":6000},"odd"]"""
                assertEquals("""{"subtransactions":$expected}""", remapped.patchJson)
                assertEquals("""{"id":"txn-split","amount":10000,"subtransactions":$expected}""", remapped.optimisticJson)
                assertEquals(null, repository.findRecord(BUDGET, "transaction", "txn-split")?.categoryId)
                assertEquals(0, repository.remapPendingCategoryReferences(BUDGET, "temporary-category", "food"))
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingPayeeReferencesRewritesQueuedTransactionsAfterOfflinePayeeCreate() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-payee", payeeId = "temporary-payee"),
                        transaction(recordId = "txn-other-payee", payeeId = "other-payee"),
                    ),
                )
                repository.queueReference(
                    "payee-remap",
                    "txn-payee",
                    "payee",
                    "temporary-payee",
                    PROJECTION.copy(payeeId = "temporary-payee"),
                )
                repository.queueReference(
                    "other-payee",
                    "txn-other-payee",
                    "payee",
                    "other-payee",
                    PROJECTION.copy(payeeId = "other-payee"),
                )

                assertEquals(1, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))

                val remapped = repository.findWrite("op-payee-remap")
                assertNotNull(remapped)
                assertEquals("""{"payee":"actual-payee"}""", remapped.patchJson)
                assertEquals("""{"id":"txn-payee","amount":1200,"payee":"actual-payee"}""", remapped.optimisticJson)
                assertEquals("actual-payee", remapped.optimisticPayeeId)
                assertEquals("actual-payee", repository.findRecord(BUDGET, "transaction", "txn-payee")?.payeeId)
                assertEquals("other-payee", repository.findWrite("op-other-payee")?.optimisticPayeeId)
            } finally {
                database.close()
            }
        }

    @Test
    fun saveLocalPayeeCreatesAndUpdatesTheLocalPayeeRecord() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }

                repository.saveLocalPayee(BUDGET, "temporary-payee", "Corner Market")
                val created = assertNotNull(repository.findRecord(BUDGET, "payee", "temporary-payee"))
                assertEquals("""{"id":"temporary-payee","name":"Corner Market"}""", created.localJson)
                assertEquals("Corner Market", created.displayName)
                assertFalse(created.localDeleted)
                assertFalse(created.remoteDeleted)

                repository.saveLocalPayee(BUDGET, "temporary-payee", "Corner Market Grocery")
                val updated = assertNotNull(repository.findRecord(BUDGET, "payee", "temporary-payee"))
                assertEquals("""{"id":"temporary-payee","name":"Corner Market Grocery"}""", updated.localJson)
                assertEquals("Corner Market Grocery", updated.displayName)
            } finally {
                database.close()
            }
        }

    private fun payeeRecord(
        name: String,
        revision: String,
    ) = RemoteBudgetRecord(
        budgetId = BUDGET,
        recordType = "payee",
        recordId = "payee-1",
        revision = revision,
        bodyJson = """{"id":"payee-1","name":"$name"}""",
        generation = GENERATION,
    )

    @Test
    fun aChangePageRenamesAPayeeCreatedOnThisDevice() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")

                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))
                assertEquals("Pay56A", repository.findRecord(BUDGET, "payee", "payee-1")?.displayName)

                val page = BudgetChangePage(BUDGET, GENERATION, "c2", "c3", listOf(BudgetChange.Upsert(payeeRecord("Pay56AC", "r2"))))
                repository.applyChangePage(page)
                val renamed = assertNotNull(repository.findRecord(BUDGET, "payee", "payee-1"))
                assertEquals("Pay56AC", renamed.displayName)
                assertEquals(null, renamed.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun aPayeeThatIsAlreadyStaleHealsOnTheNextSyncEvenWhenItsRecordIsUnchanged() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(payeeRecord("Pay56AC", "r2")))
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")
                assertEquals("Pay56A", repository.findRecord(BUDGET, "payee", "payee-1")?.displayName)

                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))
                val healed = assertNotNull(repository.findRecord(BUDGET, "payee", "payee-1"))
                assertEquals("Pay56AC", healed.displayName)
                assertEquals(null, healed.localJson)

                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")
                repository.applySnapshot(BUDGET, GENERATION, "c3", listOf(payeeRecord("Pay56AC", "r2")))
                assertEquals("Pay56AC", repository.findRecord(BUDGET, "payee", "payee-1")?.displayName)
            } finally {
                database.close()
            }
        }

    @Test
    fun aPayeeCreatedHereAndDeletedOnTheServerGoesAwayWithAChangePage() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")
                val page = BudgetChangePage(BUDGET, GENERATION, "c1", "c2", listOf(BudgetChange.Delete(BUDGET, "payee", "payee-1", "r2")))
                repository.applyChangePage(page)

                val gone = assertNotNull(repository.findRecord(BUDGET, "payee", "payee-1"))
                assertEquals(null, gone.localJson)
                assertEquals(null, gone.displayName)
                assertEquals(true, gone.remoteDeleted)
            } finally {
                database.close()
            }
        }

    @Test
    fun aPayeeCreatedHereAndMissingFromTheNextSnapshotGoesAway() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(payeeRecord("Pay56A", "r1")))
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")
                repository.applySnapshot(BUDGET, GENERATION, "c2", emptyList())

                val gone = assertNotNull(repository.findRecord(BUDGET, "payee", "payee-1"))
                assertEquals(null, gone.localJson)
                assertEquals(true, gone.remoteDeleted)
            } finally {
                database.close()
            }
        }

    @Test
    fun aBlankServerNameLeavesNoDisplayName() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(payeeRecord("Pay56A", "r1")))
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")
                repository.applySnapshot(BUDGET, GENERATION, "c2", listOf(payeeRecord("  ", "r2")))

                assertEquals(null, repository.findRecord(BUDGET, "payee", "payee-1")?.displayName)
            } finally {
                database.close()
            }
        }

    @Test
    fun aPayeeStaysVisibleWhileItsRecordHasNotComeBack() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                repository.saveLocalPayee(BUDGET, "payee-1", "Pay56A")

                repository.applySnapshot(BUDGET, GENERATION, "c2", emptyList())
                val kept = assertNotNull(repository.findRecord(BUDGET, "payee", "payee-1"))
                assertEquals("Pay56A", kept.displayName)
                assertEquals("""{"id":"payee-1","name":"Pay56A"}""", kept.localJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingAccountReferencesRewritesQueuedTransactionsAfterOfflineAccountCreate() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "txn-account", accountId = "temporary-account")),
                )
                repository.queueReference(
                    "account-remap",
                    "txn-account",
                    "account",
                    "temporary-account",
                    PROJECTION.copy(accountId = "temporary-account", payeeId = null),
                )

                assertEquals(1, repository.remapPendingAccountReferences(BUDGET, "temporary-account", "actual-account"))

                val remapped = repository.findWrite("op-account-remap")
                assertNotNull(remapped)
                assertEquals("""{"account":"actual-account"}""", remapped.patchJson)
                assertEquals("""{"id":"txn-account","amount":1200,"account":"actual-account"}""", remapped.optimisticJson)
                assertEquals("actual-account", remapped.optimisticAccountId)
                assertEquals("actual-account", repository.findRecord(BUDGET, "transaction", "txn-account")?.accountId)
            } finally {
                database.close()
            }
        }

    @Test
    fun remapPendingPayeeReferencesRewritesQueuedSchedulesAndRejectsAnUnreadableOne() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }

                fun schedule(
                    id: String,
                    payload: String,
                ) = LocalScheduleActionOutboxItem(id, BUDGET, "schedule-$id", "create", payload, 100L)
                repository.enqueueScheduleAction(schedule("a", """{"fields":{"payeeId":"temporary-payee","name":"Rent"}}"""))
                repository.enqueueScheduleAction(schedule("b", """{"fields":{"payeeId":"other-payee"}}"""))
                repository.enqueueScheduleAction(schedule("c", """{"fields":{"name":"No payee"}}"""))
                repository.enqueueScheduleAction(schedule("d", "not json"))
                repository.enqueueScheduleAction(
                    LocalScheduleActionOutboxItem(
                        "e",
                        "other-budget",
                        "schedule-e",
                        "create",
                        """{"fields":{"payeeId":"temporary-payee"}}""",
                        100L,
                    ),
                )

                assertEquals(1, repository.remapPendingPayeeReferences(BUDGET, "temporary-payee", "actual-payee"))

                assertEquals(
                    """{"fields":{"payeeId":"actual-payee","name":"Rent"}}""",
                    assertNotNull(database.outboxDao().find("a")).patchJson,
                )
                assertEquals(
                    """{"fields":{"payeeId":"temporary-payee"}}""",
                    assertNotNull(database.outboxDao().find("e")).patchJson,
                )
                assertEquals("queued", assertNotNull(database.outboxDao().find("b")).status)
                assertEquals("queued", assertNotNull(database.outboxDao().find("c")).status)
                val unreadable = assertNotNull(database.outboxDao().find("d"))
                assertEquals("rejected", unreadable.status)
                assertEquals(UNREADABLE_SCHEDULE_ACTION, unreadable.lastErrorCode)
            } finally {
                database.close()
            }
        }

    private suspend fun LocalBudgetRepository.queueReference(
        name: String,
        recordId: String,
        field: String,
        value: String,
        projection: LocalRecordProjection,
    ) {
        enqueueWrite(
            updateRequest(
                operationId = "op-$name",
                idempotencyKey = "key-$name",
                recordId = recordId,
                patch = """{"$field":"$value"}""",
                optimistic = """{"id":"$recordId","amount":1200,"$field":"$value"}""",
                projection = projection,
            ),
        )
    }
}

private val PROJECTION = LocalRecordProjection("2026-10-01", "checking", "food", "market", 1200L, null)

private fun linesOf(json: String): String {
    val body = Json.parseToJsonElement(json).jsonObject
    return body.getValue("subtransactions").toString()
}
