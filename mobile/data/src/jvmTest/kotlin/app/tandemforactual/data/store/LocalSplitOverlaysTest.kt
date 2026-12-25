package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class LocalSplitOverlaysTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun splittingATransactionKeepsAccountAndClearedBalancesAccurateAndDiscardRestores() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        RemoteBudgetRecord(
                            budgetId = BUDGET,
                            recordType = "transaction",
                            recordId = "tx-1",
                            revision = "rev-1",
                            bodyJson = """{"id":"tx-1","account":"checking","date":"2026-11-20","amount":-20000,"cleared":true}""",
                            generation = GENERATION,
                            recordDate = "2026-11-20",
                            accountId = "checking",
                            amountMinor = -20_000L,
                        ),
                    ),
                )
                val splitJson =
                    """{"id":"tx-1","account":"checking","date":"2026-11-20","amount":-20000,"cleared":true,"isParent":true,""" +
                        """"subtransactions":[{"amount":-12000,"category":"cat-a","notes":"groceries"},""" +
                        """{"amount":-8000,"category":"cat-b","notes":"household"}]}"""
                repository.enqueueWrite(
                    updateWrite("op-split", "tx-1", splitJson, LocalRecordProjection("2026-11-20", "checking", null, null, -20_000L, null)),
                )
                assertEquals(-20_000L, repository.readAccountBalance(BUDGET, "checking"))
                assertEquals(-20_000L, repository.observeClearedAccountBalance(BUDGET, "checking").first())

                repository.discardWrite("op-split")
                assertEquals(-20_000L, repository.readAccountBalance(BUDGET, "checking"))
                assertEquals(0, database.budgetRecordDao().findSplitChildren(BUDGET, "tx-1").size)
            } finally {
                database.close()
            }
        }

    @Test
    fun propagatingParentClearAndAccountMoveUpdatesSplitChildrenAndDiscardRestores() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)
                val movedClearedJson =
                    """{"id":"parent-1","account":"savings","date":"2026-11-21","amount":-10000,"cleared":true,"isParent":true}"""
                repository.enqueueWrite(
                    updateWrite(
                        "op-move",
                        "parent-1",
                        movedClearedJson,
                        LocalRecordProjection("2026-11-21", "savings", null, null, -10_000L, null),
                    ),
                )
                assertEquals(0L, repository.readAccountBalance(BUDGET, "checking"))
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "savings"))
                assertEquals(-10_000L, repository.observeClearedAccountBalance(BUDGET, "savings").first())

                repository.discardWrite("op-move")
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))
                assertEquals(0L, repository.observeClearedAccountBalance(BUDGET, "checking").first())
            } finally {
                database.close()
            }
        }

    @Test
    fun unsplittingAndDeletingParentHideSyncedChildrenWithoutDoubleCounting() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)
                val unsplitJson =
                    """{"id":"parent-1","account":"checking","date":"2026-11-20","amount":-10000,"category":"cat-a","cleared":false,"isParent":false}"""
                repository.enqueueWrite(
                    updateWrite(
                        "op-unsplit",
                        "parent-1",
                        unsplitJson,
                        LocalRecordProjection("2026-11-20", "checking", "cat-a", null, -10_000L, null),
                    ),
                )
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))

                repository.discardWrite("op-unsplit")
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))

                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "op-del",
                        idempotencyKey = "idem-del",
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "parent-1",
                        action = LocalWriteAction.DELETE,
                        baseRevision = "rev-1",
                        baseSnapshotJson = PARENT_BASE_JSON,
                        patchJson = "{}",
                        optimisticJson = null,
                        createdAtEpochMs = 104L,
                        optimisticProjection = null,
                    ),
                )
                assertEquals(0L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun aDeleteKeptAgainstANewerVersionOfASplitHidesTheWholeSplitAndCommitsIt() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)
                repository.enqueueWrite(deleteSplit("op-del", "rev-1", PARENT_BASE_JSON, null))
                repository.claimNextWrite(BUDGET)
                val newer = PARENT_BASE_JSON.replace("""{"id":"parent-1",""", """{"id":"parent-1","notes":"Abschlag Strom",""")
                val remote =
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "parent-1",
                        revision = "rev-2",
                        bodyJson = newer,
                        generation = GENERATION,
                        recordDate = "2026-11-20",
                        accountId = "checking",
                        amountMinor = -10_000L,
                    )
                repository.markWriteConflict("op-del", "delete-versus-edit", remote)

                repository.enqueueWrite(deleteSplit("op-keep", "rev-2", newer, "op-del"))

                assertEquals("superseded", database.outboxDao().find("op-del")?.status)
                assertEquals(0L, repository.readAccountBalance(BUDGET, "checking"))
                repository.claimNextWrite(BUDGET)
                repository.markWriteCommitted("op-keep", null)
                assertEquals(0L, repository.readAccountBalance(BUDGET, "checking"))
                assertTrue(assertNotNull(database.budgetRecordDao().find(BUDGET, "transaction", "parent-1")).remoteDeleted)
            } finally {
                database.close()
            }
        }

    private fun deleteSplit(
        operationId: String,
        revision: String,
        baseJson: String,
        supersedes: String?,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "idem-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = "parent-1",
        action = LocalWriteAction.DELETE,
        baseRevision = revision,
        baseSnapshotJson = baseJson,
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 104L,
        optimisticProjection = null,
        supersedesConflictOperationId = supersedes,
    )

    @Test
    fun committingASplitWriteCleansUpSyntheticChildRows() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "tx-2", revision = "rev-1", amountMinor = -5_000L)),
                )
                val splitJson =
                    """{"id":"tx-2","account":"checking","date":"2026-11-20","amount":-5000,"isParent":true,""" +
                        """"subtransactions":[{"amount":-3000,"category":"cat-a"},{"amount":-2000,"category":"cat-b"}]}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -5_000L, null)
                repository.enqueueWrite(updateWrite("op-commit-split", "tx-2", splitJson, projection))
                assertEquals(2, database.budgetRecordDao().findSplitChildren(BUDGET, "tx-2").size)

                repository.claimNextWrite(BUDGET)
                repository.markWriteCommitted(
                    "op-commit-split",
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "tx-2",
                        revision = "rev-2",
                        bodyJson = """{"id":"tx-2","account":"checking","date":"2026-11-20","amount":-5000,"isParent":true}""",
                        generation = GENERATION,
                        recordDate = "2026-11-20",
                        accountId = "checking",
                        amountMinor = -5_000L,
                    ),
                )
                assertEquals(0, database.budgetRecordDao().findSplitChildren(BUDGET, "tx-2").size)
            } finally {
                database.close()
            }
        }

    @Test
    fun shrinkingALocalSplitRemovesExcessSyntheticChildOverlays() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val splitJson =
                    """{"id":"tx-local","account":"checking","date":"2026-11-20","amount":-4000,"isParent":true,""" +
                        """"subtransactions":[{"amount":-2500,"category":"cat-a"},{"amount":-1500,"category":"cat-b"}]}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -4_000L, null)
                repository.enqueueWrite(
                    LocalWriteRequest(
                        operationId = "op-create-split",
                        idempotencyKey = "idem-create-split",
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "tx-local",
                        action = LocalWriteAction.CREATE,
                        baseRevision = null,
                        baseSnapshotJson = null,
                        patchJson = splitJson,
                        optimisticJson = splitJson,
                        createdAtEpochMs = 100L,
                        optimisticProjection = projection,
                    ),
                )
                assertEquals(2, database.budgetRecordDao().findSplitChildren(BUDGET, "tx-local").size)

                val reducedSplitJson =
                    """{"id":"tx-local","account":"checking","date":"2026-11-20","amount":-4000,"isParent":true,""" +
                        """"subtransactions":[{"id":"tx-local:split:0","amount":-4000,"category":"cat-a"}]}"""
                repository.applyLocalOverlay(
                    database.budgetRecordDao(),
                    database.budgetRecordDao().find(BUDGET, "transaction", "tx-local"),
                    updateWrite("op-shrink", "tx-local", reducedSplitJson, projection),
                )
                assertEquals(1, database.budgetRecordDao().findSplitChildren(BUDGET, "tx-local").size)
                assertEquals(-4_000L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun deletingEveryPartLeavesOneTransactionUntilAPartIsBack() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)

                suspend fun isSplit() = database.budgetRecordDao().find(BUDGET, "transaction", "parent-1")?.isParent
                repository.enqueueWrite(deletePart("child-1"))
                assertEquals(true, isSplit())
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))

                repository.enqueueWrite(deletePart("child-2"))
                assertEquals(false, isSplit())
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))

                repository.discardWrite("op-child-1")
                assertEquals(true, isSplit())
                assertEquals(-10_000L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun editingASplitKeepsAPartsOwnPayeeWhateverItsTransferFlagSays() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                fun part(
                    id: String,
                    body: String,
                    payee: String?,
                ) = RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = id,
                    revision = "rev-1",
                    bodyJson = body,
                    generation = GENERATION,
                    recordDate = "2026-11-20",
                    accountId = "checking",
                    payeeId = payee,
                    amountMinor = -5_000L,
                )
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        part("parent-1", PARENT_BASE_JSON, null),
                        part("child-1", """{"id":"child-1","parentId":"parent-1","account":"checking","amount":-5000}""", null),
                        part(
                            "child-2",
                            """{"id":"child-2","parentId":"parent-1","account":"checking","payee":"to-savings","amount":-5000}""",
                            "to-savings",
                        ),
                    ),
                )
                val edited =
                    """{"id":"parent-1","account":"checking","date":"2026-11-20","amount":-10000,"isParent":true,""" +
                        """"subtransactions":[{"id":"child-1","amount":-5000,"category":"cat-a"},{"id":"child-2","amount":-5000}]}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -10_000L, null)
                repository.enqueueWrite(updateWrite("op-edit", "parent-1", edited, projection))

                val part = database.budgetRecordDao().find(BUDGET, "transaction", "child-2")
                assertEquals("to-savings", part?.payeeId)
            } finally {
                database.close()
            }
        }

    @Test
    fun searchableSplitsNameTheirPartsBeforeAndAfterActualHasThem() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val synced = """{"id":"tx-1","amount":-500,"isParent":true,"subtransactions":[{"id":"a"},{"id":"b"}]}"""
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(transaction(recordId = "tx-1", revision = "rev-1", bodyJson = synced), transaction(recordId = "plain")),
                )
                val waiting = """{"id":"tx-1","amount":-500,"isParent":true,"subtransactions":[{"id":"a"},{"amount":-1}]}"""

                suspend fun parts() =
                    repository.observeSearchableTransactions(BUDGET).first().associate { it.recordId to it.splitPartIds() }
                assertEquals(mapOf("tx-1" to listOf("a", "b"), "plain" to null), parts())

                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -500L, null)
                repository.enqueueWrite(updateWrite("op-parts", "tx-1", waiting, projection))
                assertEquals(listOf("a", "tx-1:split:1"), parts()["tx-1"])
            } finally {
                database.close()
            }
        }

    @Test
    fun theClearedBalanceCountsASplitByItsOwnTotalWhateverItsPartsAddUpTo() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }

                suspend fun cleared(account: String) = repository.observeClearedAccountBalance(BUDGET, account).first()

                fun row(
                    id: String,
                    account: String,
                    amount: Long,
                    rest: String,
                ) = transaction(
                    recordId = id,
                    revision = "rev-1",
                    bodyJson = """{"id":"$id","account":"$account","amount":$amount,"cleared":true,$rest}""",
                    accountId = account,
                    amountMinor = amount,
                )
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        row("short", "checking", -3_000L, """"isParent":true"""),
                        row("short-part", "checking", -1_900L, """"parentId":"short""""),
                        row("parent-1", "savings", -3_000L, """"isParent":true"""),
                        row("child-1", "savings", -1_900L, """"parentId":"parent-1""""),
                        row("child-2", "savings", -1_100L, """"parent_id":"parent-1""""),
                    ),
                )
                assertEquals(-3_000L, cleared("checking"))
                assertEquals(-3_000L, cleared("savings"))

                repository.enqueueWrite(deletePart("child-2"))
                assertEquals(-3_000L, cleared("savings"))
                repository.enqueueWrite(deletePart("child-1"))
                assertEquals(-3_000L, cleared("savings"))
            } finally {
                database.close()
            }
        }

    private fun deletePart(recordId: String) =
        LocalWriteRequest(
            operationId = "op-$recordId",
            idempotencyKey = "idem-$recordId",
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = recordId,
            action = LocalWriteAction.DELETE,
            baseRevision = "rev-1",
            baseSnapshotJson = """{"id":"$recordId","parentId":"parent-1"}""",
            patchJson = "{}",
            optimisticJson = null,
            createdAtEpochMs = 104L,
            optimisticProjection = null,
        )

    @Test
    fun anEditedSplitsPartsFollowActualAgainOnceItsWriteIsCommitted() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)
                val edited =
                    """{"id":"parent-1","account":"checking","date":"2026-11-20","amount":-10000,"isParent":true,"notes":"new note",""" +
                        """"subtransactions":[{"id":"child-1","amount":-6000,"category":"cat-a"},{"id":"child-2","amount":-4000}]}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -10_000L, null)
                repository.enqueueWrite(updateWrite("op-note", "parent-1", edited, projection))
                assertEquals(true, database.budgetRecordDao().find(BUDGET, "transaction", "child-2")?.localJson != null)

                repository.claimNextWrite(BUDGET)
                repository.markWriteCommitted(
                    "op-note",
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "parent-1",
                        revision = "rev-2",
                        bodyJson = PARENT_BASE_JSON,
                        generation = GENERATION,
                        recordDate = "2026-11-20",
                        accountId = "checking",
                        amountMinor = -10_000L,
                    ),
                )
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))

                suspend fun part() = checkNotNull(database.budgetRecordDao().find(BUDGET, "transaction", "child-2"))
                assertEquals(null, part().localJson)

                val elsewhere =
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = "child-2",
                        revision = "rev-2",
                        bodyJson =
                            """{"id":"child-2","parentId":"parent-1","account":"checking","amount":-4000,"payee":"other","category":"cat-z"}""",
                        generation = GENERATION,
                        recordDate = "2026-11-20",
                        accountId = "checking",
                        categoryId = "cat-z",
                        payeeId = "other",
                        amountMinor = -4_000L,
                    )
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c2", "c3", listOf(BudgetChange.Upsert(elsewhere))))
                assertEquals("other", part().payeeId)
                assertEquals("cat-z", part().categoryId)
            } finally {
                database.close()
            }
        }

    @Test
    fun aPartOverlayNothingWaitsForIsDroppedAtTheNextSyncButOneWithAWaitingWriteStays() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                seedSyncedSplit(repository)
                val dao = database.budgetRecordDao()
                val stuck = checkNotNull(dao.find(BUDGET, "transaction", "child-2"))
                dao.put(stuck.copy(localJson = """{"id":"child-2"}""", payeeId = null))
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))
                assertEquals(null, dao.find(BUDGET, "transaction", "child-2")?.localJson)

                val edited =
                    """{"id":"parent-1","account":"checking","date":"2026-11-20","amount":-10000,"isParent":true,""" +
                        """"subtransactions":[{"id":"child-1","amount":-6000,"category":"cat-a"},{"id":"child-2","amount":-4000}]}"""
                val projection = LocalRecordProjection("2026-11-20", "checking", null, null, -10_000L, null)
                repository.enqueueWrite(updateWrite("op-wait", "parent-1", edited, projection))
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c2", "c3", emptyList()))
                assertEquals(true, dao.find(BUDGET, "transaction", "child-2")?.localJson != null)
            } finally {
                database.close()
            }
        }

    @Test
    fun aLocalOnlySplitWithoutAWaitingWriteKeepsItsLinesThroughSyncs() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                val dao = database.budgetRecordDao()
                val local = { id: String, parent: String? ->
                    BudgetRecordEntity(
                        budgetId = BUDGET,
                        recordType = "transaction",
                        recordId = id,
                        remoteJson = null,
                        remoteRevision = null,
                        localJson = """{"id":"$id"}""",
                        localDeleted = false,
                        remoteDeleted = false,
                        syncGeneration = "",
                        recordDate = null,
                        accountId = null,
                        categoryId = null,
                        payeeId = null,
                        amountMinor = -100L,
                        budgetMonth = null,
                        parentId = parent,
                    )
                }
                dao.putAll(listOf(local("bill", null), local("bill:split:0", "bill"), local("bill:split:1", "bill")))
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))
                repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c2", "c3", emptyList()))
                assertEquals(2, dao.findSplitChildren(BUDGET, "bill").size)
            } finally {
                database.close()
            }
        }

    private suspend fun seedSyncedSplit(repository: LocalBudgetRepository) {
        repository.applySnapshot(
            BUDGET,
            GENERATION,
            "c1",
            listOf(
                RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = "parent-1",
                    revision = "rev-1",
                    bodyJson = PARENT_BASE_JSON,
                    generation = GENERATION,
                    recordDate = "2026-11-20",
                    accountId = "checking",
                    amountMinor = -10_000L,
                ),
                RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = "child-1",
                    revision = "rev-1",
                    bodyJson =
                        """{"id":"child-1","parentId":"parent-1","account":"checking","date":"2026-11-20","amount":-6000,"cleared":false,"isParent":false}""",
                    generation = GENERATION,
                    recordDate = "2026-11-20",
                    accountId = "checking",
                    categoryId = "cat-a",
                    amountMinor = -6_000L,
                ),
                RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = "transaction",
                    recordId = "child-2",
                    revision = "rev-1",
                    bodyJson =
                        """{"id":"child-2","parentId":"parent-1","account":"checking","date":"2026-11-20","amount":-4000,"cleared":false,"isParent":false}""",
                    generation = GENERATION,
                    recordDate = "2026-11-20",
                    accountId = "checking",
                    categoryId = "cat-b",
                    amountMinor = -4_000L,
                ),
            ),
        )
    }

    private fun updateWrite(
        operationId: String,
        recordId: String,
        optimisticJson: String,
        projection: LocalRecordProjection,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "idem-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = recordId,
        action = LocalWriteAction.UPDATE,
        baseRevision = "rev-1",
        baseSnapshotJson = PARENT_BASE_JSON,
        patchJson = optimisticJson,
        optimisticJson = optimisticJson,
        createdAtEpochMs = 101L,
        optimisticProjection = projection,
    )

    companion object {
        private const val PARENT_BASE_JSON =
            """{"id":"parent-1","account":"checking","date":"2026-11-20","amount":-10000,"cleared":false,"isParent":true}"""
    }
}
