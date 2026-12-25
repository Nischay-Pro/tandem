package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class LocalBudgetQueriesTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun accountBalanceThroughADateCountsQueuedEditsButNotLaterRows() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(amountMinor = -200L),
                        transaction(recordId = "txn-2", date = "2026-12-01", amountMinor = 900L),
                    ),
                )
                repository.enqueueWrite(createRequest(amountMinor = -50L))

                assertEquals(-250L, repository.observeAccountBalanceThrough(BUDGET, "checking", "2026-11-25").first())
                assertEquals(650L, repository.observeAccountBalanceThrough(BUDGET, "checking", "2026-12-31").first())
                assertEquals(0L, repository.observeAccountBalanceThrough(BUDGET, "missing-account", "2026-12-31").first())
                assertEquals(-250L, repository.readAccountBalance(BUDGET, "checking", "2026-11-25"))
                assertEquals(650L, repository.readAccountBalance(BUDGET, "checking"))
            } finally {
                database.close()
            }
        }

    @Test
    fun clearedAccountBalanceAggregatesOnlyVisibleClearedTransactions() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(bodyJson = """{"id":"txn-1","amount":-200,"cleared":true}""", amountMinor = -200L),
                        transaction(
                            recordId = "txn-2",
                            bodyJson = """{"id":"txn-2","amount":500,"cleared":false}""",
                            amountMinor = 500L,
                        ),
                    ),
                )

                assertEquals(-200L, repository.observeClearedAccountBalance(BUDGET, "checking").first())
                assertEquals(0L, repository.observeClearedAccountBalance(BUDGET, "missing-account").first())
            } finally {
                database.close()
            }
        }

    @Test
    fun clearedAccountBalanceCountsEveryClearedTransactionEverAsActualDoes() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        cleared("opening", "2020-01-01", 8_000L, """"startingBalance":true,"cleared":true"""),
                        cleared("old-spend", "2021-06-30", -2_500L, """"cleared":true"""),
                        cleared("future-spend", "2099-12-31", -500L, """"cleared":true"""),
                        cleared("atm-in", "2026-12-05", 6_000L, """"cleared":false,"transferId":"atm-out""""),
                        cleared("split", "2026-12-06", -900L, """"cleared":true,"isParent":true"""),
                        cleared("split-a", "2026-12-06", -400L, """"cleared":true,"isChild":true,"parentId":"split""""),
                        cleared("split-b", "2026-12-06", -500L, """"cleared":true,"isChild":true,"parentId":"split""""),
                    ),
                )

                assertEquals(4_100L, repository.observeClearedAccountBalance(BUDGET, "checking").first())
                assertEquals(10_100L, repository.readAccountBalance(BUDGET, "checking", "2099-12-31"))
            } finally {
                database.close()
            }
        }

    private fun cleared(
        id: String,
        date: String,
        amount: Long,
        flags: String,
    ) = transaction(recordId = id, date = date, amountMinor = amount, bodyJson = """{"id":"$id","amount":$amount,$flags}""")

    @Test
    fun findRecordsByIdsBatchesLargeSelectionsAndReturnsOnlyVisibleRows() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val records = (0 until 405).map { index -> transaction(recordId = "txn-$index") }
                repository.applySnapshot(BUDGET, GENERATION, "c1", records)

                val selectedIds = records.map { it.recordId } + listOf("txn-1", "missing")
                val found = repository.findRecordsByIds(BUDGET, "transaction", selectedIds)

                assertEquals(405, found.size)
                assertEquals(records.map { it.recordId }.toSet(), found.map { it.recordId }.toSet())
                assertTrue(repository.findRecordsByIds(BUDGET, "transaction", emptyList()).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun searchableTransactionProjectionUsesCachedColumnsForRemoteAndLocalRecords() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(
                            recordId = "remote",
                            bodyJson =
                                """{"cleared":true,"reconciled":true,"approved":true,"matched":false,"transfer_id":"other","notes":"remote note","is_parent":true}""",
                        ),
                    ),
                )

                assertEquals(
                    listOf("remote", "2026-10-01", "checking", "food", "market", 1000L, "remote note", true, true, true, false, true, true),
                    repository.onlySearchable().columns(),
                )

                repository.enqueueWrite(
                    updateRequest(
                        recordId = "remote",
                        optimistic =
                            """{"id":"remote","cleared":false,"reconciled":false,"approved":false,"matched":true,"isTransfer":false,"notes":"local note","isParent":false}""",
                    ),
                )
                assertEquals(
                    listOf("local note", false, false, false, true, false, false),
                    repository.onlySearchable().columns().drop(FIRST_DETAIL_COLUMN),
                )

                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c2",
                    listOf(transaction(recordId = "remote", bodyJson = """{"isParent":true}""")),
                )
                assertEquals(false, repository.onlySearchable().isParent)

                repository.enqueueWrite(createRequest(optimistic = """{"id":"txn-local","amount":1200,"isParent":true}"""))
                assertEquals(
                    true,
                    repository
                        .observeSearchableTransactions(BUDGET)
                        .first()
                        .single { it.recordId == "txn-local" }
                        .isParent,
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun tagUsageFromNotesWithAHashEqualsTagUsageOfEveryTransaction() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val notes =
                    listOf("Weekly shop #groceries", "#groceries #family", "Bus pass", null, "Ticket #4821 for #travel", "100% done", "")
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    notes.mapIndexed { index, note ->
                        val body =
                            note?.let { """{"id":"txn-$index","amount":1000,"notes":"$it"}""" } ?: """{"id":"txn-$index","amount":1000}"""
                        transaction(recordId = "txn-$index", bodyJson = body)
                    },
                )
                repository.enqueueWrite(
                    updateRequest(recordId = "txn-2", optimistic = """{"id":"txn-2","amount":1000,"notes":"Bus pass #travel"}"""),
                )

                val everyRow = tagUsage(repository.observeSearchableTransactions(BUDGET).first().map { it.notes })
                assertEquals(mapOf("groceries" to 2, "family" to 1, "travel" to 2, "4821" to 1), everyRow)
                assertEquals(everyRow, tagUsage(repository.observeNotesWithHash(BUDGET).first()))
                assertEquals(4, repository.observeNotesWithHash(BUDGET).first().size)
            } finally {
                database.close()
            }
        }

    @Test
    fun importedTextCountsAreWhatReadingEveryTransactionBodyGives() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val gym = "5b0f6f3e-9d1a-4c2e-8f47-2a1c7e90b3d4"
                val shop = "c84e12aa-0b7d-45f1-9a63-d5e8f1b72c09"
                val texts =
                    listOf(
                        "\"FF CLUBS 041\"",
                        "\"FF CLUBS 041\"",
                        "\"FF CLUBS 042\"",
                        "\"  \"",
                        "\"\"",
                        "null",
                        "5",
                        "true",
                        "[\"FF\"]",
                        "{}",
                        "\"Fitness First\"",
                    )
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    texts.mapIndexed { index, text ->
                        transaction(
                            recordId = "txn-$index",
                            payeeId = gym,
                            bodyJson = """{"id":"txn-$index","amount":-4500,"importedPayee":$text}""",
                        )
                    } +
                        listOf(
                            transaction(recordId = "no-text", payeeId = gym),
                            transaction(
                                recordId = "no-payee",
                                payeeId = null,
                                bodyJson = """{"id":"no-payee","importedPayee":"FF CLUBS 041"}""",
                            ),
                        ),
                )
                database.budgetRecordDao().put(damagedTransaction(shop))
                repository.enqueueWrite(editedText("txn-2", shop, "FF CLUBS 043"))

                val read = repository.observeImportedTexts(BUDGET).first()
                val everyBody =
                    repository
                        .findRecords(BUDGET, "transaction")
                        .mapNotNull { record ->
                            val payee = record.payeeId ?: return@mapNotNull null
                            val text = ((record.body()?.get("importedPayee")) as? JsonPrimitive)?.contentOrNull
                            text?.takeIf { it.isNotBlank() }?.let { payee to it }
                        }.groupingBy { it }
                        .eachCount()
                assertTrue(everyBody.size >= 4)
                assertEquals(everyBody, read.associate { (it.payeeId to it.importedPayee) to it.total })

                repository.enqueueWrite(editedText("txn-0", gym, "FF CLUBS 044", "op-2"))
                assertEquals(1, repository.observeImportedTexts(BUDGET).first().count { it.importedPayee == "FF CLUBS 044" })
            } finally {
                database.close()
            }
        }

    private fun damagedTransaction(payeeId: String) =
        BudgetRecordEntity(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = "broken",
            remoteJson = "not json",
            remoteRevision = "r",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = GENERATION,
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = payeeId,
            amountMinor = null,
            budgetMonth = null,
        )

    private fun editedText(
        recordId: String,
        payee: String,
        text: String,
        operation: String = "op-1",
    ) = updateRequest(
        operationId = operation,
        idempotencyKey = operation,
        recordId = recordId,
        optimistic = """{"id":"$recordId","amount":-4500,"importedPayee":"$text"}""",
        projection = LocalRecordProjection("2026-10-01", "checking", "food", payee, -4500L, null),
    )

    private suspend fun LocalBudgetRepository.onlySearchable(): SearchableBudgetTransaction =
        observeSearchableTransactions(BUDGET).first().single()

    private fun SearchableBudgetTransaction.columns(): List<Any?> =
        listOf(
            recordId,
            recordDate,
            accountId,
            categoryId,
            payeeId,
            amountMinor,
            notes,
            cleared,
            reconciled,
            approved,
            matched,
            transfer,
            isParent,
        )

    @Test
    fun budgetDisplaySettingsPersistAcrossSnapshotsAndIncrementalSync() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val canadaSettings =
                    BudgetDisplaySettings(
                        currencyCode = "CAD",
                        currencySymbol = "CA$",
                        currencyFractionDigits = 2,
                        numberFormat = "comma-dot",
                        hideFraction = true,
                        currencySymbolPosition = "after",
                        currencySpaceBetweenAmountAndSymbol = true,
                    )
                val usaSettings = canadaSettings.copy(currencyCode = "USD")
                assertEquals(
                    FullSnapshotResult.APPLIED,
                    repository.applyFullSnapshot(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        cursor = "c1",
                        expectedCheckpoint = null,
                        records = listOf(transaction()),
                        displaySettings = canadaSettings,
                    ),
                )
                assertEquals(canadaSettings, repository.readBudgetDisplaySettings(BUDGET))
                assertEquals(1L, repository.countVisibleRecords(BUDGET, "transaction"))

                assertEquals(
                    ChangePageResult.APPLIED,
                    repository.applyChangePage(
                        BudgetChangePage(
                            budgetId = BUDGET,
                            generation = GENERATION,
                            fromCursor = "c1",
                            nextCursor = "c2",
                            changes = emptyList(),
                            displaySettings = usaSettings,
                        ),
                    ),
                )

                assertEquals(usaSettings, LocalBudgetRepository(database) { 200L }.readBudgetDisplaySettings(BUDGET))

                assertEquals(
                    FullSnapshotResult.APPLIED,
                    repository.applyFullSnapshot(
                        budgetId = BUDGET,
                        generation = GENERATION,
                        cursor = "c3",
                        expectedCheckpoint = BudgetSyncCheckpoint(GENERATION, "c2"),
                        records = listOf(transaction()),
                    ),
                )
                assertEquals(usaSettings, repository.readBudgetDisplaySettings(BUDGET))
            } finally {
                database.close()
            }
        }

    @Test
    fun selectedMonthLookupReturnsOnlyItsRecordAndDisplayMetadataTracksTheActiveJson() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val october =
                    RemoteBudgetRecord(
                        budgetId = BUDGET,
                        recordType = "budget-month",
                        recordId = "2026-10",
                        revision = "october-r1",
                        bodyJson = """{"month":"2026-10","categoryGroups":[]}""",
                        generation = GENERATION,
                        recordDate = "2026-10-01",
                    )
                val september = october.copy(recordId = "2026-09", revision = "september-r1", recordDate = "2026-09-01")
                val namedTransaction =
                    transaction(
                        bodyJson = """{"id":"txn-1","name":"Corner Market","notes":"weekly groceries","amount":1000}""",
                    )
                repository.applySnapshot(BUDGET, GENERATION, "c1", listOf(october, september, namedTransaction))

                assertEquals(listOf("2026-10", "2026-09"), repository.findRecordIds(BUDGET, "budget-month"))
                assertEquals("2026-10", repository.observeRecord(BUDGET, "budget-month", "2026-10").first()?.recordId)
                val synced = repository.findRecord(BUDGET, "transaction", "txn-1")
                assertEquals("Corner Market", synced?.displayName)
                assertEquals("weekly groceries", synced?.notes)

                repository.enqueueWrite(
                    updateRequest(
                        optimistic = """{"id":"txn-1","name":"Corner Market","notes":"hardware store","amount":1200}""",
                    ),
                )
                val local = repository.findRecord(BUDGET, "transaction", "txn-1")
                assertEquals("Corner Market", local?.displayName)
                assertEquals("hardware store", local?.notes)
            } finally {
                database.close()
            }
        }

    @Test
    fun transactionPagesContinueAfterTheDateAndIdCursor() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(recordId = "txn-a", date = "2026-10-03"),
                        transaction(recordId = "txn-b", date = "2026-10-03"),
                        transaction(recordId = "txn-c", date = "2026-10-02"),
                        transaction(recordId = "txn-d", date = "2026-10-02"),
                        transaction(recordId = "txn-e", date = "2026-10-01"),
                        transaction(recordId = "txn-f", date = null),
                        transaction(recordId = "txn-g", date = null),
                    ),
                )

                assertEquals(7, repository.findTransactionPage(BUDGET).size)
                val first = repository.findTransactionPage(BUDGET, limit = 2)
                val second =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = first.last().recordDate,
                        cursorId = first.last().recordId,
                        limit = 2,
                    )
                val third =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = second.last().recordDate,
                        cursorId = second.last().recordId,
                        limit = 2,
                    )
                val fourth =
                    repository.findTransactionPage(
                        BUDGET,
                        cursorDate = third.last().recordDate,
                        cursorId = third.last().recordId,
                        limit = 2,
                    )

                assertEquals(listOf("txn-a", "txn-b"), first.map { it.recordId })
                assertEquals(listOf("txn-c", "txn-d"), second.map { it.recordId })
                assertEquals(listOf("txn-e", "txn-f"), third.map { it.recordId })
                assertEquals(listOf("txn-g"), fourth.map { it.recordId })
            } finally {
                database.close()
            }
        }

    @Test
    fun uncategorizedObservationCoversEveryTransactionButBudgetTransfersAndSplitParents() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                val waiting = (1..60).map { transaction(recordId = "txn-$it", categoryId = null, date = "2026-0${1 + it % 9}-01") }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    waiting +
                        listOf(
                            RemoteBudgetRecord(BUDGET, "account", "savings", "r", """{"id":"savings"}""", GENERATION),
                            RemoteBudgetRecord(BUDGET, "payee", "to-savings", "r", """{"transfer_acct":"savings"}""", GENERATION),
                            transaction(recordId = "categorized"),
                            transaction(
                                recordId = "transfer",
                                categoryId = null,
                                payeeId = "to-savings",
                                bodyJson = """{"id":"transfer","transfer_id":"other"}""",
                            ),
                            transaction(recordId = "parent", categoryId = null, bodyJson = """{"id":"parent","is_parent":true}"""),
                        ),
                )

                val observed = repository.observeUncategorizedTransactions(BUDGET).first()
                assertEquals(observed, repository.findUncategorizedTransactions(BUDGET))

                assertEquals(waiting.map { it.recordId }.toSet(), observed.map { it.recordId }.toSet())
                assertEquals(observed.sortedByDescending { it.recordDate }.map { it.recordDate }, observed.map { it.recordDate })
            } finally {
                database.close()
            }
        }

    @Test
    fun aNewSplitWaitingToSyncCountsNeitherOnTheAppIconNorOnHome() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", emptyList())
                val lines = """[{"amount":-600,"category":"food"},{"amount":-400,"category":"fun"}]"""
                repository.enqueueWrite(newTransaction("split", ""","subtransactions":$lines"""))
                repository.enqueueWrite(newTransaction("plain", ""","subtransactions":[]"""))

                assertEquals(listOf("plain"), repository.findUncategorizedTransactions(BUDGET).map { it.recordId })
                assertEquals(1, attentionCount(repository, BUDGET))
            } finally {
                database.close()
            }
        }

    private fun newTransaction(
        id: String,
        extra: String,
    ): LocalWriteRequest {
        val json = """{"id":"$id","account":"checking","date":"2026-12-20","amount":-1000$extra}"""
        return createRequest(recordId = id).copy(
            operationId = "op-$id",
            idempotencyKey = "key-$id",
            patchJson = json,
            optimisticJson = json,
            optimisticProjection = LocalRecordProjection("2026-12-20", "checking", null, null, -1000L, null),
        )
    }

    @Test
    fun localRecordsSupportLiveObservationAndIndexedFilters() =
        withTwoCheckingTransactions { repository ->
            val filtered =
                repository.findRecords(
                    BUDGET,
                    "transaction",
                    accountId = "checking",
                    categoryId = "food",
                    payeeId = "market",
                    fromDate = "2026-10-01",
                    throughDate = "2026-10-31",
                )
            val observed = repository.observeRecords(BUDGET, "transaction").first()
            val observedRecent = repository.observeRecentRecords(BUDGET, "transaction", limit = 1).first()
            val observedAccountRecent = repository.observeRecentTransactionsForAccount(BUDGET, "checking", limit = 1).first()
            val observedAccountOlder =
                repository.observeRecentTransactionsForAccount(BUDGET, "checking", limit = 1, offset = 1).first()
            val observedCount = repository.observeVisibleRecordCount(BUDGET, "transaction").first()
            val recent = repository.findRecentRecords(BUDGET, "transaction", limit = 1)
            assertEquals(listOf("txn-a"), filtered.map { it.recordId })
            assertEquals(listOf("txn-a", "txn-b"), observed.map { it.recordId })
            assertEquals(listOf("txn-a"), observedRecent.map { it.recordId })
            assertEquals(listOf("txn-a"), observedAccountRecent.map { it.recordId })
            assertEquals(listOf("txn-b"), observedAccountOlder.map { it.recordId })
            assertEquals(2L, observedCount)
            assertEquals(listOf("txn-a"), recent.map { it.recordId })
            assertFails<IllegalArgumentException> { repository.findRecentRecords(BUDGET, "transaction", limit = 0) }

            repository.enqueueWrite(updateRequest(recordId = "txn-a"))
            assertEquals(1, repository.observePendingWrites(BUDGET).first().size)
            repository.markSyncStarted(BUDGET)
            assertEquals(BudgetSyncStatus.SYNCING.name, repository.observeSyncState(BUDGET).first()?.status)
        }

    @Test
    fun payeeLookupsFollowTheNewestTransactions() =
        withTwoCheckingTransactions { repository ->
            assertEquals("food", repository.latestCategoryForPayee(BUDGET, "market"))
            assertEquals("rent", repository.latestCategoryForPayee(BUDGET, "landlord"))
            assertEquals(null, repository.latestCategoryForPayee(BUDGET, "stranger"))
            assertFails<IllegalArgumentException> { repository.latestCategoryForPayee(BUDGET, " ") }
            assertEquals(listOf("market", "landlord"), repository.recentPayeeIds(BUDGET, 5))
            assertEquals(listOf("market"), repository.recentPayeeIds(BUDGET, 1))
            assertFails<IllegalArgumentException> { repository.recentPayeeIds(BUDGET, 0) }
            assertFails<IllegalArgumentException> { repository.recentPayeeIds(" ", 5) }
        }

    private fun withTwoCheckingTransactions(block: suspend (LocalBudgetRepository) -> Unit) =
        runBlocking {
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 100L }
                repository.applySnapshot(
                    BUDGET,
                    GENERATION,
                    "c1",
                    listOf(
                        transaction(
                            recordId = "txn-a",
                            accountId = "checking",
                            categoryId = "food",
                            payeeId = "market",
                            date = "2026-10-02",
                        ),
                        transaction(
                            recordId = "txn-b",
                            accountId = "checking",
                            categoryId = "rent",
                            payeeId = "landlord",
                            date = "2026-10-01",
                        ),
                    ),
                )
                block(repository)
            } finally {
                database.close()
            }
        }
}

private const val FIRST_DETAIL_COLUMN = 6
