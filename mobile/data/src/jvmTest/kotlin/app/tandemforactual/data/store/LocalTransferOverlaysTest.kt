package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.queued.WaitingEdits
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
                val before = repository.observeAccountBalances(BUDGET).first()
                assertEquals(mapOf("checking" to -1000L, "savings" to 1000L), before)

                repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))

                assertEquals(emptyMap(), repository.observeAccountBalances(BUDGET).first())
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)

                repository.discardWrite("op-del")

                assertFalse(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)
                assertEquals(1000L, repository.readAccountBalance(BUDGET, "savings"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteKeptAgainstANewerVersionOfATransferHidesAndDeletesBothSides() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", transferPair())
                repository.enqueueWrite(delete("op-del", OUT_ID, OUT_JSON))
                repository.claimNextWrite(BUDGET)
                val newer = OUT_JSON.replace("""{"id":"transfer-out",""", """{"id":"transfer-out","notes":"Umbuchung Rücklage",""")
                repository.markWriteConflict(
                    "op-del",
                    "delete-versus-edit",
                    transaction(recordId = OUT_ID, revision = "revision-2", bodyJson = newer, amountMinor = -1000L),
                )

                repository.enqueueWrite(
                    delete("op-keep", OUT_ID, newer).copy(baseRevision = "revision-2", supersedesConflictOperationId = "op-del"),
                )

                assertEquals(emptyMap(), repository.observeAccountBalances(BUDGET).first())
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).localDeleted)
                repository.claimNextWrite(BUDGET)
                repository.markWriteCommitted("op-keep", null)
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", IN_ID)).remoteDeleted)
                assertEquals(0L, repository.readAccountBalance(BUDGET, "savings"))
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

    @Test
    fun aWaitingEditIsATransferWhenItsPayeeIsAnotherAccount() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val synced =
                    listOf(
                        listRecord("payee", "to-savings", """{"id":"to-savings","transfer_acct":"savings"}"""),
                        listRecord("payee", "shop", """{"id":"shop","transfer_acct":null}"""),
                        transaction(bodyJson = """{"id":"txn-1","amount":1000,"transferId":"other"}"""),
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", synced)

                suspend fun transferAfter(
                    operation: String,
                    payeeId: String?,
                    json: String = """{"id":"txn-1","amount":1200,"transferId":"other"}""",
                ): Boolean? {
                    val projection = checkNotNull(updateRequest().optimisticProjection).copy(payeeId = payeeId)
                    repository.enqueueWrite(updateRequest(operation, "key-$operation", optimistic = json, projection = projection))
                    val written = database.budgetRecordDao().find(BUDGET, "transaction", "txn-1")?.transfer
                    repository.applySnapshot(BUDGET, GENERATION, "c-$operation", synced)
                    assertEquals(written, database.budgetRecordDao().find(BUDGET, "transaction", "txn-1")?.transfer)
                    repository.discardWrite(operation)
                    return written
                }

                assertEquals(true, transferAfter("op-1", "to-savings", """{"id":"txn-1","amount":1200}"""))
                assertEquals(false, transferAfter("op-2", "shop"))
                assertEquals(false, transferAfter("op-3", null))
                assertEquals(true, transferAfter("op-4", "not-on-this-device"))
                val split = """{"id":"txn-1","amount":1200,"subtransactions":[{"amount":700},{"amount":500}]}"""
                assertEquals(false, transferAfter("op-5", "to-savings", split))
            } finally {
                database.close()
            }
        }

    @Test
    fun uncategorizedTransfersWaitForACategoryOnlyWhenTheyLeaveTheBudget() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                fun moved(
                    id: String,
                    payeeId: String?,
                    categoryId: String? = null,
                    transferId: String? = "\"other\"",
                ) = transaction(
                    recordId = id,
                    bodyJson = """{"id":"$id","transferId":$transferId}""",
                    payeeId = payeeId,
                    categoryId = categoryId,
                )
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        listRecord("account", "savings", """{"id":"savings","offbudget":false}"""),
                        listRecord("account", "brokerage", """{"id":"brokerage","offbudget":true}"""),
                        listRecord("payee", "to-savings", """{"id":"to-savings","transfer_acct":"savings"}"""),
                        listRecord("payee", "to-brokerage", """{"id":"to-brokerage","transfer_acct":"brokerage"}"""),
                        moved("saved", "to-savings"),
                        moved("invested", "to-brokerage"),
                        moved("sorted", "to-brokerage", "food"),
                        moved("saved-unlinked", "to-savings", transferId = null),
                        moved("invested-unlinked", "to-brokerage", transferId = null),
                        moved("no-payee", null),
                    ),
                )

                assertEquals(
                    setOf("invested", "invested-unlinked", "no-payee"),
                    repository.findUncategorizedTransactions(BUDGET).map { it.recordId }.toSet(),
                )
                assertEquals(3, attentionCount(repository, BUDGET))
            } finally {
                database.close()
            }
        }

    private fun listRecord(
        type: String,
        id: String,
        json: String,
    ) = RemoteBudgetRecord(BUDGET, type, id, "revision-$id", json, GENERATION)

    @Test
    fun reportsReadATransferFromItsLinkUntilAChangeIsWaiting() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                fun row(
                    id: String,
                    rest: String,
                ) = transaction(recordId = id, bodyJson = """{"id":"$id","amount":1000,"date":"2026-10-01",$rest}""")
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        listRecord("payee", "to-savings", """{"id":"to-savings","transfer_acct":"savings"}"""),
                        listRecord("payee", "shop", """{"id":"shop"}"""),
                        row("unlinked", """"payee":"to-savings""""),
                        row("linked", """"payee":"to-savings","transferId":"other""""),
                        row("now-transfer", """"payee":"shop""""),
                        row("now-purchase", """"payee":"to-savings","transferId":"other""""),
                    ),
                )

                suspend fun repay(
                    id: String,
                    payeeId: String,
                    rest: String,
                ) = repository.enqueueWrite(
                    updateRequest(
                        "op-$id",
                        "key-$id",
                        id,
                        optimistic = """{"id":"$id","amount":1000,"date":"2026-10-01","payee":"$payeeId"$rest}""",
                        projection = checkNotNull(updateRequest().optimisticProjection).copy(payeeId = payeeId),
                    ),
                )
                repay("now-transfer", "to-savings", "")
                repay("now-purchase", "shop", ""","transferId":"other"""")

                val budget = repository.readFormulaBudget(BUDGET, "2026-10-02", WaitingEdits(), ActualRelease.newest)
                val transfers = budget.transactions.associate { it.id to it.transfer }
                assertEquals(
                    mapOf<String?, Boolean>(
                        "unlinked" to false,
                        "linked" to true,
                        "now-transfer" to true,
                        "now-transfer-transfer" to true,
                        "now-purchase" to false,
                    ),
                    transfers,
                )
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
