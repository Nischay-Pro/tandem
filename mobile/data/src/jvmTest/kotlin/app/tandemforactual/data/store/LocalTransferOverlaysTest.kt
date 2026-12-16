package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalTransferOverlaysTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun deletingOneSideOfATransferHidesBothAtOnceAndDiscardBringsThemBack() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", transferPair())
                val before = repository.observeAccountBalances(BUDGET, "2026-12-31").first()
                assertEquals(mapOf("checking" to -1000L, "savings" to 1000L), before)

                repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))

                assertEquals(emptyMap(), repository.observeAccountBalances(BUDGET, "2026-12-31").first())
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)

                repository.discardWrite("op-del")

                assertFalse(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)
                assertEquals(1000L, repository.readAccountBalance(BUDGET, "savings"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aCommittedTransferDeleteRecordsTheOtherSideAsDeleted() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", transferPair())
                repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))
                repository.claimNextWrite(BUDGET)

                repository.markWriteCommitted("op-del", null)

                val partner = assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID))
                assertTrue(partner.remoteDeleted)
                assertFalse(partner.localDeleted)
                assertEquals(0L, repository.readAccountBalance(BUDGET, "savings"))
            } finally {
                database.close()
            }
        }

    @Test
    fun deletingBothSidesKeepsTheOtherSideDeletedWhenOneDeleteIsDiscarded() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", transferPair())
                repository.enqueueWrite(delete("op-out", OUT_ID, OUT_JSON))
                repository.enqueueWrite(delete("op-in", IN_ID, IN_JSON))

                repository.discardWrite("op-out")

                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)
                assertEquals(-1000L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aSplitLineOnTheOtherSideOrAMissingPartnerIsLeftAlone() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val childJson = """{"id":"$IN_ID","amount":1000,"transferId":"$OUT_ID","isChild":true}"""
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = OUT_ID, bodyJson = OUT_JSON, amountMinor = -1000L),
                        transaction(recordId = IN_ID, bodyJson = childJson, accountId = "savings", amountMinor = 1000L),
                        transaction(recordId = "lonely", bodyJson = """{"id":"lonely","amount":5}""", amountMinor = 5L),
                        transaction(recordId = "plain", bodyJson = """{"id":"plain","amount":7}""", amountMinor = 7L),
                    ),
                )

                repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))
                repository.enqueueWrite(delete("op-gone", "lonely", """{"id":"lonely","transferId":"nowhere"}"""))
                repository.enqueueWrite(delete("op-plain", "plain", """{"id":"plain","amount":7}"""))

                assertFalse(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)
                assertEquals(1000L, repository.readAccountBalance(BUDGET, "savings"))
            } finally {
                database.close()
            }
        }

    private fun transferPair(): List<RemoteBudgetRecord> =
        listOf(
            transaction(recordId = OUT_ID, bodyJson = OUT_JSON, amountMinor = -1000L),
            transaction(recordId = IN_ID, bodyJson = IN_JSON, accountId = "savings", amountMinor = 1000L),
        )

    private fun delete(
        operationId: String,
        recordId: String,
        baseJson: String,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "key-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = recordId,
        action = LocalWriteAction.DELETE,
        baseRevision = "revision-1",
        baseSnapshotJson = baseJson,
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 101L,
    )

    private companion object {
        const val OUT_ID = "transfer-out"
        const val IN_ID = "transfer-in"
        const val OUT_JSON =
            """{"id":"transfer-out","account":"checking","date":"2026-10-01","amount":-1000,"transferId":"transfer-in"}"""
        const val IN_JSON =
            """{"id":"transfer-in","account":"savings","date":"2026-10-01","amount":1000,"transferId":"transfer-out"}"""
    }
}
