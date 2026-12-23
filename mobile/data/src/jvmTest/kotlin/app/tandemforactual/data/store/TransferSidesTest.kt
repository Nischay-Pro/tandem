package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.TandemDatabase
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TransferSidesTest : LocalBudgetRepositoryFixtures() {
    private fun withBudget(
        budgetType: String = "envelope",
        block: suspend TransferSidesTest.(LocalBudgetRepository, TandemDatabase) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 100L }
            repository.applyFullSnapshot(BUDGET, GENERATION, "c1", null, base, settings(budgetType))
            block(repository, database)
        } finally {
            database.close()
        }
    }

    private val attempts = mutableMapOf<String, Int>()

    private fun settings(budgetType: String) = BudgetDisplaySettings("USD", "$", 2, null, false, null, false, budgetType)

    private val base =
        listOf(
            RemoteBudgetRecord(
                BUDGET,
                "account",
                "checking",
                "revision-checking",
                """{"id":"checking","offbudget":false}""",
                GENERATION,
                displayMetadata = BudgetRecordDisplayMetadata("Joint checking", null),
            ),
            listRecord("account", "savings", """{"id":"savings","offbudget":false}"""),
            listRecord("account", "brokerage", """{"id":"brokerage","offbudget":true}"""),
            listRecord("account", "joint", """{"id":"joint","offbudget":false}"""),
            listRecord("category", "food", """{"id":"food","name":"Food"}"""),
            listRecord("payee", "to-savings", """{"id":"to-savings","transfer_acct":"savings"}"""),
            listRecord("payee", "to-checking", """{"id":"to-checking","transfer_acct":"checking"}"""),
            listRecord("payee", "to-brokerage", """{"id":"to-brokerage","transfer_acct":"brokerage"}"""),
            listRecord("payee", "shop", """{"id":"shop"}"""),
            txn("opening", """{"id":"opening","account":"savings","amount":100000}""", accountId = "savings", amountMinor = 100000L),
        )

    private fun listRecord(
        type: String,
        id: String,
        json: String,
    ) = RemoteBudgetRecord(BUDGET, type, id, "revision-$id", json, GENERATION)

    private fun txn(
        id: String,
        json: String,
        accountId: String,
        amountMinor: Long,
        payeeId: String? = null,
    ) = transaction(recordId = id, bodyJson = json, accountId = accountId, amountMinor = amountMinor, payeeId = payeeId, categoryId = null)

    private fun json(
        id: String,
        payee: String?,
        amount: Long = -20000L,
        account: String = "checking",
        date: String = "2026-10-01",
        notes: String? = "rent",
        category: String? = null,
        transferId: String? = null,
    ): String =
        JsonObject(
            listOfNotNull(
                "id" to JsonPrimitive(id),
                "account" to JsonPrimitive(account),
                "amount" to JsonPrimitive(amount),
                "date" to JsonPrimitive(date),
                "payee" to JsonPrimitive(payee),
                "notes" to JsonPrimitive(notes),
                "category" to JsonPrimitive(category),
                transferId?.let { "transferId" to JsonPrimitive(it) },
            ).toMap(),
        ).toString()

    private fun write(
        operation: String,
        id: String,
        action: LocalWriteAction,
        optimistic: String,
        base: String? = null,
    ): LocalWriteRequest {
        val body = parse(optimistic)
        val attempt = attempts.merge(operation, 1, Int::plus) ?: 1
        val suffix = if (attempt == 1) "" else "-$attempt"
        return LocalWriteRequest(
            operationId = operation + suffix,
            idempotencyKey = "key-$operation$suffix",
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = id,
            action = action,
            baseRevision = base?.let { "revision-1" },
            baseSnapshotJson = base,
            patchJson = optimistic,
            optimisticJson = optimistic,
            optimisticProjection = body.toProjection(),
            createdAtEpochMs = 100L,
        )
    }

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private suspend fun TandemDatabase.row(id: String): BudgetRecordEntity? = budgetRecordDao().find(BUDGET, "transaction", id)

    private fun BudgetRecordEntity.field(name: String): String? =
        (parse(checkNotNull(localJson))[name] as? JsonPrimitive)
            ?.takeIf {
                it.isString
            }?.content

    private suspend fun LocalBudgetRepository.create(
        id: String = "t1",
        payee: String? = "to-savings",
        operation: String = "op-$id",
        category: String? = null,
        account: String = "checking",
    ) = enqueueWrite(write(operation, id, LocalWriteAction.CREATE, json(id, payee, category = category, account = account)))

    @Test
    fun aNewTransferShowsItsOtherSideAtOnceAsOneWaitingChange() =
        withBudget { repository, database ->
            repository.create()

            val side = assertNotNull(database.row("t1-transfer"))
            assertEquals("savings", side.accountId)
            assertEquals(20000L, side.amountMinor)
            assertEquals("to-checking", side.payeeId)
            assertEquals("2026-10-01", side.recordDate)
            assertEquals("rent", side.notes)
            assertEquals(false, side.cleared)
            assertEquals(true, side.transfer)
            assertNull(side.categoryId)
            assertEquals("t1", side.field("transferId"))
            assertNull(side.remoteJson)
            assertEquals(mapOf("checking" to -20000L, "savings" to 120000L), repository.readAccountBalances(BUDGET))
            assertEquals(1, repository.readPendingWrites(BUDGET).size)
            assertEquals(
                setOf("t1", "t1-transfer", "opening"),
                repository.findRecords(BUDGET, "transaction").map { it.recordId }.toSet(),
            )
        }

    @Test
    fun editingAWaitingTransferMovesTheOtherSideWithIt() =
        withBudget { repository, database ->
            repository.create()

            suspend fun edit(
                payee: String?,
                amount: Long = -30000L,
                date: String = "2026-10-05",
                account: String = "checking",
            ) = repository.enqueueWrite(
                write("op-edit", "t1", LocalWriteAction.CREATE, json("t1", payee, amount, account, date, notes = null)),
            )
            edit("to-savings")
            val moved = assertNotNull(database.row("t1-transfer"))
            assertEquals(30000L, moved.amountMinor)
            assertEquals("2026-10-05", moved.recordDate)
            assertNull(moved.notes)

            edit("to-brokerage")
            assertEquals("brokerage", database.row("t1-transfer")?.accountId)

            edit("to-savings", account = "brokerage")
            assertEquals("to-brokerage", database.row("t1-transfer")?.payeeId)

            edit("to-savings", account = "joint")
            assertEquals("savings", database.row("t1-transfer")?.accountId)
            assertNull(database.row("t1-transfer")?.payeeId)

            edit("shop")
            assertNull(database.row("t1-transfer"))
            assertEquals(mapOf("checking" to -30000L, "savings" to 100000L), repository.readAccountBalances(BUDGET))

            edit("to-savings")
            assertNotNull(database.row("t1-transfer"))
            assertEquals(1, repository.readPendingWrites(BUDGET).size)
        }

    @Test
    fun discardingARejectedOrReplacedSendTakesTheOtherSideBack() =
        withBudget { repository, database ->
            repository.create()
            repository.discardWrite("op-t1")
            assertNull(database.row("t1-transfer"))
            assertEquals(mapOf("savings" to 100000L), repository.readAccountBalances(BUDGET))

            repository.restoreDiscardedCreate("op-t1")
            assertNotNull(database.row("t1-transfer"))

            repository.claimNextWrite(BUDGET)
            repository.markWriteRejected("op-t1", "rejected-by-actual")
            assertNull(database.row("t1-transfer"))
            assertEquals(mapOf("savings" to 100000L), repository.readAccountBalances(BUDGET))
        }

    @Test
    fun anUncertainSendKeepsBothSidesAndTheRealOtherSideNeverDoublesIt() =
        withBudget { repository, database ->
            repository.create()
            repository.claimNextWrite(BUDGET)
            repository.markWriteUncertain("op-t1", "network")
            assertNotNull(database.row("t1-transfer"))

            val real = json("t1", "to-savings", transferId = "real-side")
            val partner = json("real-side", "to-checking", amount = 20000L, account = "savings", transferId = "t1")
            repository.applyChangePage(
                BudgetChangePage(
                    BUDGET,
                    GENERATION,
                    "c1",
                    "c2",
                    listOf(
                        BudgetChange.Upsert(txn("t1", real, "checking", -20000L, "to-savings")),
                        BudgetChange.Upsert(txn("real-side", partner, "savings", 20000L, "to-checking")),
                    ),
                ),
            )

            assertNull(database.row("t1-transfer"))
            assertEquals(mapOf("checking" to -20000L, "savings" to 120000L), repository.readAccountBalances(BUDGET))
        }

    @Test
    fun aCommittedTransferKeepsItsOtherSideUntilTheRealOneArrives() =
        withBudget { repository, database ->
            repository.create()
            repository.claimNextWrite(BUDGET)
            val real = json("t1", "to-savings", transferId = "real-side")
            repository.markWriteCommitted("op-t1", txn("t1", real, "checking", -20000L, "to-savings"))

            assertNotNull(database.row("t1-transfer"))
            assertEquals(mapOf("checking" to -20000L, "savings" to 120000L), repository.readAccountBalances(BUDGET))

            val partner = json("real-side", "to-checking", amount = 20000L, account = "savings", transferId = "t1")
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("t1", real, "checking", -20000L, "to-savings") +
                    txn("real-side", partner, "savings", 20000L, "to-checking"),
            )
            assertNull(database.row("t1-transfer"))
            assertEquals(mapOf("checking" to -20000L, "savings" to 120000L), repository.readAccountBalances(BUDGET))
        }

    @Test
    fun aSideWhoseTransactionHasNoWaitingChangeLeftGoesWithTheNextSync() =
        withBudget { repository, database ->
            repository.create()
            database.budgetRecordDao().clearLocalOverlay(BUDGET, "transaction", "t1")

            repository.applyChangePage(BudgetChangePage(BUDGET, GENERATION, "c1", "c2", emptyList()))

            assertNull(database.row("t1-transfer"))
        }

    @Test
    fun aSyncedTransfersOtherSideFollowsAnEditAndComesBackWhenItIsUndone() =
        withBudget { repository, database ->
            val own = json("out", "to-savings", transferId = "in", notes = null)
            val partner =
                json("in", "to-checking", amount = 20000L, account = "savings", transferId = "out", notes = null, date = "2026-09-30")
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("out", own, "checking", -20000L, "to-savings") + txn("in", partner, "savings", 20000L, "to-checking"),
            )

            val edited =
                json("out", "to-brokerage", amount = -35000L, date = "2026-10-07", notes = "moved", transferId = "in", category = "food")
            repository.enqueueWrite(write("op-out", "out", LocalWriteAction.UPDATE, edited, own))
            val side = assertNotNull(database.row("in"))
            assertEquals("brokerage", side.accountId)
            assertEquals(35000L, side.amountMinor)
            assertEquals("moved", side.notes)
            assertEquals("2026-09-30", side.recordDate)
            assertNull(side.categoryId)
            assertNull(database.row("in-transfer"))
            assertEquals(35000L, repository.readAccountBalance(BUDGET, "brokerage"))

            repository.discardWrite("op-out")
            val back = assertNotNull(database.row("in"))
            assertNull(back.localJson)
            assertEquals("savings", back.accountId)
            assertEquals(20000L, back.amountMinor)
        }

    @Test
    fun aSyncedTransferKeepsItsCategoryOffTheOtherSideOnlyWhenBothAreOnBudget() =
        withBudget { repository, database ->
            val own = json("out", "to-savings", transferId = "in", notes = null, category = "food")
            val partner =
                json("in", "to-checking", amount = 20000L, account = "savings", transferId = "out", notes = null, category = "food")
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("out", own, "checking", -20000L, "to-savings") + txn("in", partner, "savings", 20000L, "to-checking"),
            )

            repository.enqueueWrite(
                write(
                    "op-out",
                    "out",
                    LocalWriteAction.UPDATE,
                    json("out", "to-savings", -25000L, transferId = "in", category = "food"),
                    own,
                ),
            )
            assertNull(database.row("in")?.categoryId)

            repository.enqueueWrite(
                write(
                    "op-out",
                    "out",
                    LocalWriteAction.UPDATE,
                    json("out", "to-brokerage", -25000L, transferId = "in", category = "food"),
                    own,
                ),
            )
            assertEquals("brokerage", database.row("in")?.accountId)
        }

    @Test
    fun aSyncedTransferChangedToAPurchaseHidesItsOtherSideAndSendingSettlesIt() =
        withBudget { repository, database ->
            val own = json("out", "to-savings", transferId = "in", notes = null)
            val partner = json("in", "to-checking", amount = 20000L, account = "savings", transferId = "out", notes = null)
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("out", own, "checking", -20000L, "to-savings") + txn("in", partner, "savings", 20000L, "to-checking"),
            )

            repository.enqueueWrite(write("op-out", "out", LocalWriteAction.UPDATE, json("out", "shop", notes = null), own))
            assertTrue(assertNotNull(database.row("in")).localDeleted)
            assertEquals(100000L, repository.readAccountBalance(BUDGET, "savings"))

            repository.enqueueWrite(
                write("op-out", "out", LocalWriteAction.UPDATE, json("out", "to-savings", -26000L, notes = null, transferId = "in"), own),
            )
            assertFalse(assertNotNull(database.row("in")).localDeleted)

            repository.claimNextWrite(BUDGET)
            val sent = json("out", "to-savings", -26000L, notes = null, transferId = "in")
            repository.markWriteCommitted("op-out", txn("out", sent, "checking", -26000L, "to-savings"))
            assertNull(assertNotNull(database.row("in")).localJson)
        }

    @Test
    fun anOtherSideWithItsOwnWaitingChangeIsLeftToThatChange() =
        withBudget { repository, database ->
            val own = json("out", "to-savings", transferId = "in", notes = null)
            val partner = json("in", "to-checking", amount = 20000L, account = "savings", transferId = "out", notes = null)
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("out", own, "checking", -20000L, "to-savings") + txn("in", partner, "savings", 20000L, "to-checking"),
            )
            repository.enqueueWrite(
                write(
                    "op-in",
                    "in",
                    LocalWriteAction.UPDATE,
                    json("in", "to-checking", 21000L, "savings", notes = null, transferId = "out"),
                    partner,
                ),
            )

            assertFailsWith<WaitingTransferSideException> {
                repository.enqueueWrite(
                    write(
                        "op-out",
                        "out",
                        LocalWriteAction.UPDATE,
                        json("out", "to-savings", -22000L, notes = null, transferId = "in"),
                        own,
                    ),
                )
            }
            assertEquals(21000L, assertNotNull(database.row("in")).amountMinor)
            assertEquals(-21000L, assertNotNull(database.row("out")).amountMinor)
        }

    @Test
    fun aSyncedPurchaseChangedToATransferShowsAnOtherSide() =
        withBudget { repository, database ->
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("buy", json("buy", "shop", notes = null), "checking", -20000L, "shop"),
            )

            repository.enqueueWrite(
                write(
                    "op-buy",
                    "buy",
                    LocalWriteAction.UPDATE,
                    json("buy", "to-brokerage", notes = null),
                    json("buy", "shop", notes = null),
                ),
            )

            assertEquals("brokerage", database.row("buy-transfer")?.accountId)
            repository.discardWrite("op-buy")
            assertNull(database.row("buy-transfer"))
        }

    @Test
    fun deletingASyncedWaitingTransferLeavesNoOtherSide() =
        withBudget { repository, database ->
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("buy", json("buy", "shop", notes = null), "checking", -20000L, "shop"),
            )
            repository.enqueueWrite(
                write("op-buy", "buy", LocalWriteAction.UPDATE, json("buy", "to-savings", notes = null), json("buy", "shop", notes = null)),
            )

            repository.enqueueWrite(
                delete("op-del", "buy"),
            )

            assertNull(database.row("buy-transfer"))
        }

    @Test
    fun unknownPayeesSplitsAndLinesNeverGetAnOtherSide() =
        withBudget { repository, database ->
            repository.enqueueWrite(write("op-1", "unknown", LocalWriteAction.CREATE, json("unknown", "not-on-device")))
            assertNull(database.row("unknown-transfer"))

            val lines = ""","subtransactions":[{"amount":-10000,"payee":"to-savings"},{"amount":-10000}]"""
            repository.enqueueWrite(write("op-2", "split", LocalWriteAction.CREATE, json("split", "to-savings").dropLast(1) + lines + "}"))
            assertNull(database.row("split-transfer"))

            val marked = lines.replace(""","subtransactions""", ""","isParent":true,"subtransactions""")
            repository.enqueueWrite(
                write("op-3", "marked", LocalWriteAction.CREATE, json("marked", "to-savings").dropLast(1) + marked + "}"),
            )
            assertNull(database.row("marked-transfer"))
            assertNotNull(database.row("marked:split:0"))
            assertNull(database.row("marked:split:0-transfer"))
        }

    @Test
    fun aSplitLineAndATransferWithoutAnAmountOrDateGetNoOtherSide() =
        withBudget { repository, database ->
            val line = """{"id":"line","parentId":"parent","account":"checking","amount":-100,"date":"2026-10-01","payee":"to-savings"}"""
            repository.applySnapshot(BUDGET, GENERATION, "c2", base + txn("line", line, "checking", -100L, "to-savings"))
            repository.enqueueWrite(write("op-line", "line", LocalWriteAction.UPDATE, line.replace("-100", "-200"), line))
            assertNull(database.row("line-transfer"))

            val noAmount = """{"id":"bare","account":"checking","date":"2026-10-01","payee":"to-savings"}"""
            repository.enqueueWrite(write("op-bare", "bare", LocalWriteAction.CREATE, noAmount))
            assertNull(database.row("bare-transfer"))

            val noDate = """{"id":"undated","account":"checking","amount":-100,"payee":"to-savings"}"""
            repository.enqueueWrite(write("op-undated", "undated", LocalWriteAction.CREATE, noDate))
            assertNull(database.row("undated-transfer"))
        }

    @Test
    fun aWaitingTransferThatCameBeforeTheOtherSideWasShownGetsItOnTheNextSync() =
        withBudget { repository, database ->
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("buy", json("buy", "shop", notes = null), "checking", -20000L, "shop"),
            )
            repository.create()
            database.budgetRecordDao().deleteLocalOverlay(BUDGET, "transaction", "t1-transfer")
            assertNull(database.row("t1-transfer"))

            repository.showWaitingTransferSides(BUDGET)

            assertEquals(20000L, database.row("t1-transfer")?.amountMinor)
            repository.enqueueWrite(delete("op-del", "buy"))
            repository.showWaitingTransferSides(BUDGET)
            assertEquals(1, repository.readPendingWrites(BUDGET).count { it.action == "DELETE" })
        }

    @Test
    fun anOtherSideAnOtherSideIsNeverShownFor() =
        withBudget { repository, database ->
            repository.create()
            val side = assertNotNull(database.row("t1-transfer"))

            repository.enqueueWrite(write("op-side", side.recordId, LocalWriteAction.CREATE, checkNotNull(side.localJson)))

            assertNull(database.row("t1-transfer-transfer"))
        }

    @Test
    fun anOtherSideSurvivesARestartAndStillCountsOnce() =
        runBlocking {
            val file = File.createTempFile("tandem-transfer-", ".db")
            file.delete()
            val first = persistentDatabase(file.absolutePath)
            try {
                val repository = LocalBudgetRepository(first) { 100L }
                repository.applyFullSnapshot(BUDGET, GENERATION, "c1", null, base)
                repository.create()
            } finally {
                first.close()
            }
            val reopened = persistentDatabase(file.absolutePath)
            try {
                val repository = LocalBudgetRepository(reopened) { 200L }
                assertEquals(mapOf("checking" to -20000L, "savings" to 120000L), repository.readAccountBalances(BUDGET))
                assertEquals(1, repository.readPendingWrites(BUDGET).size)
            } finally {
                reopened.close()
                file.delete()
            }
        }

    @Test
    fun spendingToAnOffBudgetAccountCountsOnceInItsCategoryInBothBudgetTypes() {
        for (budgetType in listOf("envelope", "tracking")) {
            withBudget(budgetType) { repository, database ->
                repository.create(payee = "to-brokerage", category = "food")

                assertNull(database.row("t1-transfer")?.categoryId)
                val counting = storedCounting(repository, BUDGET, ACTUAL_PLAN)
                val flows = counting.flows("2026-10", "2026-10-31")
                assertEquals(20000L, flows.spendingMinor)
                assertEquals(mapOf("food" to 20000L), flows.spendingByCategory)
                assertEquals(mapOf("2026-10" to mapOf("food" to -20000L)), repository.waitingActivityTotal(BUDGET).months)
            }
        }
    }

    private fun delete(
        operation: String,
        id: String,
    ) = LocalWriteRequest(
        operationId = operation,
        idempotencyKey = "key-$operation",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = id,
        action = LocalWriteAction.DELETE,
        baseRevision = "revision-1",
        baseSnapshotJson = "{}",
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 101L,
    )

    @Test
    fun aTransferBetweenBudgetAccountsIsNotSpending() =
        withBudget { repository, _ ->
            repository.create(payee = "to-savings", category = "food")

            val flows = storedCounting(repository, BUDGET, ACTUAL_PLAN).flows("2026-10", "2026-10-31")

            assertEquals(0L, flows.spendingMinor)
            assertTrue(repository.waitingActivityTotal(BUDGET).isEmpty())
        }

    @Test
    fun changingOrDeletingAWaitingOtherSideIsRefusedNamingTheTransactionThatWaits() =
        withBudget { repository, database ->
            repository.create()
            val side = checkNotNull(database.row("t1-transfer")?.localJson)

            for (action in listOf(LocalWriteAction.UPDATE, LocalWriteAction.DELETE)) {
                val refused =
                    assertFailsWith<WaitingTransferSideException> {
                        val request = write("op-side-$action", "t1-transfer", action, side, side)
                        repository.enqueueWrite(
                            if (action ==
                                LocalWriteAction.DELETE
                            ) {
                                request.copy(optimisticJson = null, optimisticProjection = null)
                            } else {
                                request
                            },
                        )
                    }
                assertEquals("t1", refused.ownerId)
                assertEquals("Joint checking", refused.accountName)
            }
            assertEquals(mapOf("t1-transfer" to "t1"), repository.waitingTransferSideIds(BUDGET, listOf("t1", "t1-transfer", "opening")))

            database.budgetRecordDao().clearLocalOverlay(BUDGET, "transaction", "t1")
            assertFailsWith<WaitingPostedBillException> {
                repository.enqueueWrite(write("op-stale", "t1-transfer", LocalWriteAction.UPDATE, side, side))
            }
            assertEquals(emptyMap(), repository.waitingTransferSideIds(BUDGET, listOf("t1-transfer")))
        }

    @Test
    fun aSyncedOtherSideShowingAWaitingEditIsRefusedUntilTheEditIsGone() =
        withBudget { repository, database ->
            val own = json("out", "to-savings", transferId = "in", notes = null)
            val partner = json("in", "to-checking", amount = 20000L, account = "savings", transferId = "out", notes = null)
            repository.applySnapshot(
                BUDGET,
                GENERATION,
                "c2",
                base + txn("out", own, "checking", -20000L, "to-savings") + txn("in", partner, "savings", 20000L, "to-checking"),
            )
            repository.enqueueWrite(
                write("op-out", "out", LocalWriteAction.UPDATE, json("out", "to-savings", -22000L, notes = null, transferId = "in"), own),
            )

            val refused =
                assertFailsWith<WaitingTransferSideException> {
                    repository.enqueueWrite(write("op-in", "in", LocalWriteAction.UPDATE, partner, partner))
                }
            assertEquals("out", refused.ownerId)
            assertEquals(mapOf("in" to "out"), repository.waitingTransferSideIds(BUDGET, listOf("out", "in")))

            repository.discardWrite("op-out")
            repository.enqueueWrite(
                write(
                    "op-in",
                    "in",
                    LocalWriteAction.UPDATE,
                    json("in", "to-checking", 21000L, "savings", notes = null, transferId = "out"),
                    partner,
                ),
            )
            assertEquals(mapOf("out" to "in"), repository.waitingTransferSideIds(BUDGET, listOf("out", "in")))
        }

    @Test
    fun aWaitingPostedBillKeepsTheOtherSideItsPostGives() =
        withBudget { repository, database ->
            val marked = json("bill", "to-savings").dropLast(1) + ""","postedBillOperation":"post-1"}"""
            repository.enqueueWrite(write("op-bill", "bill", LocalWriteAction.CREATE, marked))

            assertNull(database.row("bill-transfer"))
        }

    private fun synced(id: String) = json(id, "to-savings", transferId = "$id-real")

    private fun syncedPartner(id: String) = json("$id-real", "to-checking", amount = 20000L, account = "savings", transferId = id)

    private fun ownRecord(id: String) = txn(id, synced(id), "checking", -20000L, "to-savings")

    private fun partnerRecord(id: String) = txn("$id-real", syncedPartner(id), "savings", 20000L, "to-checking")

    private suspend fun LocalBudgetRepository.commitCreate(id: String = "t1") {
        create(id)
        claimNextWrite(BUDGET)
        markWriteCommitted("op-$id", ownRecord(id))
    }

    private fun page(
        from: Int,
        vararg records: RemoteBudgetRecord,
    ) = BudgetChangePage(BUDGET, GENERATION, "c$from", "c${from + 1}", records.map { BudgetChange.Upsert(it) })

    @Test
    fun aCommittedTransferKeepsTheGuardOnItsOtherSideUntilTheSyncLands() =
        withBudget { repository, _ ->
            repository.commitCreate()

            assertEquals(mapOf("t1-transfer" to "t1"), repository.waitingTransferSideIds(BUDGET, listOf("t1-transfer")))
            val side = checkNotNull(repository.findRecord(BUDGET, "transaction", "t1-transfer")?.localJson)
            val refused =
                assertFailsWith<WaitingTransferSideException> {
                    repository.enqueueWrite(write("op-side", "t1-transfer", LocalWriteAction.UPDATE, side, side))
                }
            assertEquals("t1", refused.ownerId)
        }

    @Test
    fun balancesStayRightAfterEachPageOfASyncThatBringsTheTwoSidesApart() =
        withBudget { repository, database ->
            repository.commitCreate()
            val expected = mapOf("checking" to -20000L, "savings" to 120000L)

            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(1, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNotNull(database.row("t1-transfer"))

            repository.applyChangePage(page(2, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
            assertEquals(
                100000L,
                repository
                    .readAccountBalances(BUDGET)
                    .filterKeys { it in expected }
                    .values
                    .sum(),
            )
        }

    @Test
    fun theOtherSideAlsoSurvivesAPageThatBringsTheRealSideFirst() =
        withBudget { repository, database ->
            repository.commitCreate()
            val expected = mapOf("checking" to -20000L, "savings" to 120000L)

            repository.applyChangePage(page(1, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(2, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
        }

    @Test
    fun anEditMadeAfterTheCommitCarriesOntoTheRealOtherSideWhenItArrives() =
        withBudget { repository, database ->
            repository.commitCreate()
            repository.enqueueWrite(
                write("op-edit", "t1", LocalWriteAction.UPDATE, json("t1", "to-savings", -30000L, transferId = "t1-real"), synced("t1")),
            )
            val expected = mapOf("checking" to -30000L, "savings" to 130000L)
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(1, ownRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })

            repository.applyChangePage(page(2, partnerRecord("t1")))
            assertEquals(expected, repository.readAccountBalances(BUDGET).filterKeys { it in expected })
            assertNull(database.row("t1-transfer"))
            assertEquals(30000L, assertNotNull(database.row("t1-real")).amountMinor)
        }

    @Test
    fun theOtherSideGoesWhenItsSyncedTransactionIsNoLongerATransfer() =
        withBudget { repository, database ->
            repository.commitCreate()
            repository.applyChangePage(page(1, txn("t1", json("t1", "shop"), "checking", -20000L, "shop")))
            assertNull(database.row("t1-transfer"))
        }
}
