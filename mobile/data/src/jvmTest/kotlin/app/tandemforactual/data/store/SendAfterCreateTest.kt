package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SendAfterCreateTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun aWriteIsNotClaimedWhileACreateIsStillWaitingHoweverLateItWasQueued() =
        runBlocking<Unit> {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(patch = """{"payee":"local-payee-1"}"""))
                assertNotNull(repository.claimNextWrite(BUDGET))
                repository.returnWriteToQueue("op-1", "network")
                repository.replaceBudgetMutationQueue(listOf(create("create-payee", "CREATE_PAYEE", "local-payee-1")), "{}")

                assertNull(repository.claimNextWrite(BUDGET))

                repository.replaceBudgetMutationQueue(emptyList(), "{}")
                assertNotNull(repository.claimNextWrite(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun aWriteBackInTheQueueKeepsNoTemporaryIdOfWhatWasCreatedWhileItWasOut() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(
                    updateRequest(
                        patch = TEMPORARY_PATCH,
                        projection =
                            LocalRecordProjection("2026-10-01", "local-account-1", "local-category-1", "local-payee-1", 1200L, null),
                    ),
                )
                assertNotNull(repository.claimNextWrite(BUDGET))
                repository.replaceBudgetMutationQueue(
                    listOf(
                        create("create-payee", "CREATE_PAYEE", "local-payee-1"),
                        create("create-category", "CREATE_CATEGORY", "local-category-1"),
                        create("create-account", "CREATE_ACCOUNT", "local-account-1"),
                        create("create-group", "CREATE_CATEGORY_GROUP", "local-group-1"),
                    ),
                    "{}",
                )
                repository.remapPendingPayeeReferences(BUDGET, "local-payee-1", "payee-real")
                repository.remapPendingCategoryReferences(BUDGET, "local-category-1", "category-real")
                repository.remapPendingAccountReferences(BUDGET, "local-account-1", "account-real")
                repository.rememberCreatedId(BUDGET, CreatedRecordKind.GROUP, "local-group-1", "group-real")
                assertEquals(TEMPORARY_PATCH, sentPatch(database))

                val queued = repository.returnWriteToQueue("op-1", "network")

                assertEquals("queued", queued.status)
                assertEquals(REAL_PATCH, queued.patchJson)
                assertEquals("payee-real", queued.optimisticPayeeId)
                assertEquals("category-real", queued.optimisticCategoryId)
                assertEquals("account-real", queued.optimisticAccountId)
            } finally {
                database.close()
            }
        }

    @Test
    fun aCreateWaitingOnReviewHoldsOnlyAQueuedWriteThatNamesExactlyItsId() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(transaction()))
                repository.enqueueWrite(updateRequest(patch = """{"payee":"local-payee-10"}"""))
                repository.replaceBudgetMutationQueue(listOf(create("create-payee", "CREATE_PAYEE", "local-payee-1")), "{}")
                val outbox = database.outboxDao()
                outbox.put(checkNotNull(outbox.find("create-payee")).copy(status = "uncertain"))

                assertFalse(repository.hasPendingRecordCreate(BUDGET))

                outbox.put(checkNotNull(outbox.find("op-1")).copy(patchJson = """{"payee":"local-payee-1"}"""))
                assertTrue(repository.hasPendingRecordCreate(BUDGET))

                outbox.put(checkNotNull(outbox.find("op-1")).copy(status = "uncertain"))
                assertFalse(repository.hasPendingRecordCreate(BUDGET))
            } finally {
                database.close()
            }
        }

    private suspend fun sentPatch(database: app.tandemforactual.data.database.TandemDatabase): String? =
        database.outboxDao().find("op-1")?.patchJson

    private fun create(
        operationId: String,
        action: String,
        recordId: String,
    ) = LocalBudgetMutationOutboxItem(operationId, BUDGET, action, recordId, "{}", 50L)
}

private const val TEMPORARY_PATCH =
    """{"payee":"local-payee-1","category":"local-category-1","account":"local-account-1","group":"local-group-1"}"""
private const val REAL_PATCH =
    """{"payee":"payee-real","category":"category-real","account":"account-real","group":"local-group-1"}"""
