package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class CreatedRecordIdsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aWriteSavedAfterTheCreateFinishedGoesOutWithTheRealIds() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.replaceBudgetMutationQueue(
                    listOf(
                        create("create-payee", "CREATE_PAYEE", "local-payee-1"),
                        create("create-category", "CREATE_CATEGORY", "local-category-1"),
                        create("create-account", "CREATE_ACCOUNT", "local-account-1"),
                        create("create-other", "CREATE_PAYEE", "local-payee-2"),
                    ),
                    "{}",
                )
                repository.remapPendingPayeeReferences(BUDGET, "local-payee-1", "payee-real")
                repository.remapPendingCategoryReferences(BUDGET, "local-category-1", "category-real")
                repository.remapPendingAccountReferences(BUDGET, "local-account-1", "account-real")

                assertEquals(
                    mapOf(
                        "local-payee-1" to "payee-real",
                        "local-category-1" to "category-real",
                        "local-account-1" to "account-real",
                    ),
                    repository.createdRecordIds(),
                )
                val patch = """{"payee":"local-payee-1","category":"local-category-1","account":"local-account-1"}"""
                repository.enqueueWrite(
                    updateRequest(
                        patch = patch,
                        optimistic = """{"id":"txn-1","payee":"local-payee-1"}""",
                        projection =
                            LocalRecordProjection("2026-10-01", "local-account-1", "local-category-1", "local-payee-1", 1200L, null),
                    ),
                )

                val queued = checkNotNull(database.outboxDao().find("op-1"))
                assertEquals("""{"payee":"payee-real","category":"category-real","account":"account-real"}""", queued.patchJson)
                assertEquals("""{"id":"txn-1","payee":"payee-real"}""", queued.optimisticJson)
                assertEquals("payee-real", queued.optimisticPayeeId)
                assertEquals("category-real", queued.optimisticCategoryId)
                assertEquals("account-real", queued.optimisticAccountId)
            } finally {
                database.close()
            }
        }

    @Test
    fun aScheduleActionSavedAfterTheCreateFinishedGoesOutWithTheRealPayee() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.replaceBudgetMutationQueue(listOf(create("create-payee", "CREATE_PAYEE", "local-payee-1")), "{}")
                repository.remapPendingPayeeReferences(BUDGET, "local-payee-1", "payee-real")

                repository.enqueueScheduleAction(
                    LocalScheduleActionOutboxItem(
                        operationId = "schedule-edit",
                        budgetId = BUDGET,
                        scheduleId = "schedule-1",
                        action = "edit",
                        payloadJson = """{"fields":{"payeeId":"local-payee-1"}}""",
                        createdAtEpochMs = 100L,
                    ),
                )

                assertEquals("""{"fields":{"payeeId":"payee-real"}}""", database.outboxDao().find("schedule-edit")?.patchJson)
            } finally {
                database.close()
            }
        }

    @Test
    fun writesWithNoTemporaryIdAreLeftAlone() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(patch = """{"payee":"market"}"""))
                repository.replaceBudgetMutationQueue(listOf(create("create-payee", "CREATE_PAYEE", "local-payee-1")), "{}")
                assertEquals(emptyMap(), repository.createdRecordIds())
                assertEquals("""{"payee":"local-payee-1"}""", repository.withCreatedIds("""{"payee":"local-payee-1"}"""))
                repository.remapPendingPayeeReferences(BUDGET, "local-payee-1", "payee-real")

                assertEquals("""{"payee":"market"}""", database.outboxDao().find("op-1")?.patchJson)
                assertEquals("""{"amount":5}""", repository.withCreatedIds("""{"amount":5}"""))
                assertEquals("""{"payee":"payee-real"}""", repository.withCreatedIds("""{"payee":"local-payee-1"}"""))
            } finally {
                database.close()
            }
        }

    @Test
    fun aBatchReadsTheCreatedIdsOnceAndAPlainWriteNotAtAll() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 200L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf("txn-1", "txn-2", "txn-3").map { transaction(it) })
                repository.replaceBudgetMutationQueue(
                    listOf(
                        create("create-payee", "CREATE_PAYEE", "local-payee-1"),
                        create("create-group", "CREATE_CATEGORY_GROUP", "local-group-1"),
                    ),
                    "{}",
                )
                repository.remapPendingPayeeReferences(BUDGET, "local-payee-1", "payee-real")
                repository.rememberCreatedId(BUDGET, CreatedRecordKind.GROUP, "local-group-1", "group-real")
                assertEquals("group-real", repository.createdRecordIds()["local-group-1"])

                val before = repository.createdIdReads
                repository.enqueueWrite(
                    updateRequest(operationId = "plain", idempotencyKey = "plain", recordId = "txn-3", patch = """{"amount":1}"""),
                )
                assertEquals(emptyMap(), repository.createdIdsAmong(listOf("txn-3", null)))
                assertEquals(before, repository.createdIdReads)
                assertEquals("payee-real", repository.createdIdsAmong(listOf(null, "local-payee-1"))["local-payee-1"])

                repository.enqueueWrites(
                    listOf("txn-1", "txn-2").map { id ->
                        updateRequest(
                            operationId = "op-$id",
                            idempotencyKey = "key-$id",
                            recordId = id,
                            patch = """{"payee":"local-payee-1"}""",
                        )
                    },
                )

                assertEquals(before + 2, repository.createdIdReads)
                assertEquals("""{"payee":"payee-real"}""", database.outboxDao().find("op-txn-1")?.patchJson)
                assertEquals("""{"payee":"payee-real"}""", database.outboxDao().find("op-txn-2")?.patchJson)
            } finally {
                database.close()
            }
        }

    private fun create(
        operationId: String,
        action: String,
        recordId: String,
    ) = LocalBudgetMutationOutboxItem(operationId, BUDGET, action, recordId, "{}", 50L)
}
