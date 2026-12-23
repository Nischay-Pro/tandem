package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualBudgetReader
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.ActualTransactions
import app.tandemforactual.data.actual.BudgetEditsFixture
import app.tandemforactual.data.actual.EDITS_TODAY
import app.tandemforactual.data.actual.accountBalance
import app.tandemforactual.data.actual.createAccount
import app.tandemforactual.data.actual.editsFixture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Splits whose parts don't add up to their total, in a real Actual budget. Actual's account balances count each split by
 * its own total (an AQL query with `splits: none` keeps rows without a parent), its close-account check by its parts
 * (`isParent = 0`). The figures here come from running those two rules on Actual's own transaction view, and every surface
 * of the app reads the same, whether a change is waiting or Actual already has it.
 */
class SplitAccountBalancesAgreeTest : LocalBudgetRepositoryFixtures() {
    private class World(
        val fixture: BudgetEditsFixture,
    ) {
        val db: ActualDatabase = fixture.db
        val checking = fixture.edits.createAccount("Split checking", false, null)
        val savings = fixture.edits.createAccount("Split savings", false, null)
        private val toSavings = checkNotNull(db.first("SELECT id FROM payees WHERE transfer_acct = ?", savings))["id"] as String
        private val transactions = ActualTransactions(fixture.writer)

        val plain = add(checking, -500L, null, cleared = true)
        val unbalanced = add(checking, -3_000L, listOf(-1_900L, -1_100L), cleared = true)
        val withTransfer = add(checking, -2_000L, listOf(-1_200L, -800L), cleared = true, transferPart = 1)
        val uncleared = add(checking, -1_000L, listOf(-600L, -400L), cleared = false)

        init {
            deletePart(unbalanced, 1)
            deletePart(uncleared, 1)
        }

        fun add(
            account: String,
            amount: Long,
            parts: List<Long>?,
            cleared: Boolean,
            transferPart: Int? = null,
        ): String {
            val lines =
                parts?.mapIndexed { index, part ->
                    mapOf("amount" to part) + if (index == transferPart) mapOf("payee" to toSavings) else emptyMap()
                }
            val transaction = mapOf("date" to EDITS_TODAY, "amount" to amount, "cleared" to cleared)
            val split = if (lines == null) emptyMap() else mapOf("subtransactions" to lines)
            return transactions.addTransactions(account, listOf(transaction + split), runTransfers = true).first()
        }

        fun parts(split: String): List<String> =
            db.query("SELECT id FROM v_transactions WHERE parent_id = ? ORDER BY sort_order DESC", split).map { it["id"] as String }

        fun deletePart(
            split: String,
            index: Int,
        ) {
            val part = parts(split)[index]
            fixture.transactions.submit("delete-$part", part, "delete", JsonObject(emptyMap()), ActualBudgetReader(db).transaction(part))
        }

        private fun sum(
            account: String,
            rule: String,
        ) = (
            checkNotNull(
                db.first("SELECT COALESCE(SUM(amount), 0) AS v FROM v_transactions WHERE account = ? AND $rule", account),
            )["v"] as Number
        ).toLong()

        fun total(account: String) = sum(account, "parent_id IS NULL")

        fun cleared(account: String) = sum(account, "parent_id IS NULL AND cleared = 1")

        fun byParts(account: String) = sum(account, "is_parent = 0")

        fun records(): List<RemoteBudgetRecord> =
            ActualBudgetReader(db).read(EDITS_TODAY).records.filter { it.type == "transaction" }.map { record ->
                RemoteBudgetRecord(
                    budgetId = BUDGET,
                    recordType = record.type,
                    recordId = record.id,
                    revision = record.revision,
                    bodyJson = record.body.toString(),
                    generation = GENERATION,
                    recordDate = record.body.text("date"),
                    accountId = record.body.text("account"),
                    categoryId = record.body.text("category"),
                    payeeId = record.body.text("payee"),
                    amountMinor = (record.body["amount"] as? JsonPrimitive)?.longOrNull,
                )
            }

        private fun JsonObject.text(field: String): String? = (this[field] as? JsonPrimitive)?.contentOrNull
    }

    private fun withWorld(block: suspend (World, LocalBudgetRepository) -> Unit) =
        runBlocking {
            val world = World(editsFixture())
            val database = newDatabase()
            try {
                val repository = LocalBudgetRepository(database) { 1_000L }
                repository.applySnapshot(BUDGET, GENERATION, "c1", world.records())
                block(world, repository)
            } finally {
                database.close()
            }
        }

    private suspend fun LocalBudgetRepository.reads(account: String) =
        listOf(
            readAccountBalance(BUDGET, account),
            observeAccountBalances(BUDGET).first()[account] ?: 0L,
            readAccountBalances(BUDGET)[account] ?: 0L,
            observeAccountBalanceThrough(BUDGET, account, EDITS_TODAY).first(),
        )

    private suspend fun LocalBudgetRepository.agreesWith(world: World) {
        listOf(world.checking, world.savings).forEach { account ->
            val total = world.total(account)
            assertEquals(List(4) { total }, reads(account), "balance of $account")
            assertEquals(world.cleared(account), observeClearedAccountBalance(BUDGET, account).first(), "cleared balance of $account")
            val parts = world.byParts(account)
            assertEquals(parts, readAccountClosingBalance(BUDGET, account), "closing balance of $account")
            assertEquals(parts, readAccountClosingBalance(BUDGET, account, EDITS_TODAY), "closing balance of $account today")
            assertEquals(parts, world.fixture.edits.accountBalance(account, EDITS_TODAY), "Actual's own close balance of $account")
        }
    }

    @Test
    fun aSplitCountsByItsOwnTotalWhereverItsPartsDoNotAddUp() =
        withWorld { world, repository ->
            assertNotEquals(world.total(world.checking), world.byParts(world.checking), "the budget must hold a split that does not add up")
            repository.agreesWith(world)
            val account = ActualBudgetReader(world.db).read(EDITS_TODAY).records.first { it.type == "account" && it.id == world.checking }
            assertEquals(world.total(world.checking), (account.body["balance_current"] as JsonPrimitive).longOrNull)
        }

    @Test
    fun waitingEditsReadAsOnceActualHasThem() =
        withWorld { world, repository ->
            val newParts = listOf(-1_500L, -500L)
            val splitJson =
                """{"id":"new-split","account":"${world.checking}","date":"$EDITS_TODAY","amount":-2400,"cleared":true,"isParent":true,""" +
                    """"subtransactions":[{"amount":${newParts[0]}},{"amount":${newParts[1]}}]}"""
            repository.enqueueWrite(createWrite("op-split", "new-split", splitJson, world.checking, -2_400L))
            repository.enqueueWrite(createWrite("op-plain", "new-plain", plainJson(world.checking, -700L), world.checking, -700L))
            val goneLine = world.parts(world.withTransfer).last()
            repository.enqueueWrite(deleteWrite("op-line", goneLine, world))
            repository.enqueueWrite(deleteWrite("op-whole", world.unbalanced, world))

            world.add(world.checking, -2_400L, newParts, cleared = true)
            world.add(world.checking, -700L, null, cleared = true)
            world.fixture.transactions.submit(
                "delete-line",
                goneLine,
                "delete",
                JsonObject(emptyMap()),
                ActualBudgetReader(world.db).transaction(goneLine),
            )
            val whole = ActualBudgetReader(world.db).transaction(world.unbalanced)
            world.fixture.transactions.submit("delete-whole", world.unbalanced, "delete", JsonObject(emptyMap()), whole)

            repository.agreesWith(world)
        }

    private fun plainJson(
        account: String,
        amount: Long,
    ) = """{"id":"new-plain","account":"$account","date":"$EDITS_TODAY","amount":$amount,"cleared":true}"""

    private fun createWrite(
        operationId: String,
        recordId: String,
        json: String,
        account: String,
        amount: Long,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "idem-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = recordId,
        action = LocalWriteAction.CREATE,
        baseRevision = null,
        baseSnapshotJson = null,
        patchJson = json,
        optimisticJson = json,
        createdAtEpochMs = 101L,
        optimisticProjection = LocalRecordProjection(EDITS_TODAY, account, null, null, amount, null),
    )

    private fun deleteWrite(
        operationId: String,
        recordId: String,
        world: World,
    ): LocalWriteRequest {
        val stored = world.records().first { it.recordId == recordId }
        return deleteOf(operationId, stored)
    }

    private fun deleteOf(
        operationId: String,
        stored: RemoteBudgetRecord,
    ) = LocalWriteRequest(
        operationId = operationId,
        idempotencyKey = "idem-$operationId",
        budgetId = BUDGET,
        recordType = "transaction",
        recordId = stored.recordId,
        action = LocalWriteAction.DELETE,
        baseRevision = stored.revision,
        baseSnapshotJson = stored.bodyJson,
        patchJson = "{}",
        optimisticJson = null,
        createdAtEpochMs = 102L,
        optimisticProjection = null,
    )
}
