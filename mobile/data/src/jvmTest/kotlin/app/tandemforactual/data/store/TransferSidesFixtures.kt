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

abstract class TransferSidesFixtures : LocalBudgetRepositoryFixtures() {
    protected fun withBudget(
        budgetType: String = "envelope",
        block: suspend TransferSidesFixtures.(LocalBudgetRepository, TandemDatabase) -> Unit,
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

    protected val attempts = mutableMapOf<String, Int>()

    protected fun settings(budgetType: String) = BudgetDisplaySettings("USD", "$", 2, null, false, null, false, budgetType)

    protected val base =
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

    protected fun listRecord(
        type: String,
        id: String,
        json: String,
    ) = RemoteBudgetRecord(BUDGET, type, id, "revision-$id", json, GENERATION)

    protected fun txn(
        id: String,
        json: String,
        accountId: String,
        amountMinor: Long,
        payeeId: String? = null,
    ) = transaction(recordId = id, bodyJson = json, accountId = accountId, amountMinor = amountMinor, payeeId = payeeId, categoryId = null)

    protected fun json(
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

    protected fun write(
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

    protected fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    protected suspend fun TandemDatabase.row(id: String): BudgetRecordEntity? = budgetRecordDao().find(BUDGET, "transaction", id)

    protected fun BudgetRecordEntity.field(name: String): String? =
        (parse(checkNotNull(localJson))[name] as? JsonPrimitive)
            ?.takeIf {
                it.isString
            }?.content

    protected suspend fun LocalBudgetRepository.create(
        id: String = "t1",
        payee: String? = "to-savings",
        operation: String = "op-$id",
        category: String? = null,
        account: String = "checking",
    ) = enqueueWrite(write(operation, id, LocalWriteAction.CREATE, json(id, payee, category = category, account = account)))

    protected fun synced(id: String) = json(id, "to-savings", transferId = "$id-real")

    protected fun syncedPartner(id: String) = json("$id-real", "to-checking", amount = 20000L, account = "savings", transferId = id)

    protected fun ownRecord(id: String) = txn(id, synced(id), "checking", -20000L, "to-savings")

    protected fun partnerRecord(id: String) = txn("$id-real", syncedPartner(id), "savings", 20000L, "to-checking")

    protected suspend fun LocalBudgetRepository.commitCreate(id: String = "t1") {
        create(id)
        claimNextWrite(BUDGET)
        markWriteCommitted("op-$id", ownRecord(id))
    }

    protected fun page(
        from: Int,
        vararg records: RemoteBudgetRecord,
    ) = BudgetChangePage(BUDGET, GENERATION, "c$from", "c${from + 1}", records.map { BudgetChange.Upsert(it) })
}
