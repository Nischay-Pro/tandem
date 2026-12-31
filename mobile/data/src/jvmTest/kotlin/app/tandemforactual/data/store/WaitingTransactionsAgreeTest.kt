package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.queued.WaitingActivity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * A new November grocery shop that overspends Food and a December pay rise, both waiting to sync, read by the budget's
 * month, the widgets, formula cards, Ask Tandem and the alerts exactly as once Actual has them: November's overspending
 * leaves December's To Budget and the pay rise adds to it. While Actual's answer is unknown, the change is held for
 * review, or this device's copy already holds it, nothing is counted on top of the synced months.
 */
class WaitingTransactionsAgreeTest {
    @Test
    fun everySurfaceReadsWaitingTransactionsAsActualWillOnceTheySync() {
        val synced = readings(records(NOVEMBER_AFTER, DECEMBER_AFTER) + listOf(shop, pay).map { it.stored() })
        val waiting =
            readings(records(NOVEMBER, DECEMBER)) { repository -> listOf(shop, pay).forEach { repository.enqueueWrite(it.request()) } }

        assertEquals(synced, waiting)
        assertEquals(listOf(53_000L, 95_000L, -12_000L, 25_000L), waiting.first())
    }

    @Test
    fun aChangeActualMayAlreadyHaveIsNeverCountedTwice() {
        val before = readings(records(NOVEMBER, DECEMBER))
        val states =
            mapOf<String, (OutboxOperationEntity) -> OutboxOperationEntity>(
                "uncertain" to { it.copy(status = "uncertain") },
                "conflict" to { it.copy(status = "conflict") },
                "rejected" to { it.copy(status = "rejected") },
                "applied before the sync" to { it.copy(serverOperationId = it.operationId, appliedAtEpochMs = 0L) },
                "committed before the sync" to { it.copy(status = "committed", appliedAtEpochMs = 0L) },
                "committed after an unknown answer" to { it.copy(status = "committed", serverOperationId = it.operationId) },
                "retried after an unknown answer" to { it.copy(serverOperationId = it.operationId) },
                "applied, then unknown, before the sync" to { it.copy(status = "uncertain", appliedAtEpochMs = 0L) },
            )
        states.forEach { (state, change) ->
            val held = readings(records(NOVEMBER, DECEMBER)) { repository -> waitAndChange(repository, change) }
            assertEquals(before.take(SHEET_READINGS), held.take(SHEET_READINGS), state)
        }
    }

    @Test
    fun aChangeAppliedAfterTheMonthsWereReadStillCountsEverywhere() {
        val waiting =
            readings(records(NOVEMBER, DECEMBER)) { repository -> listOf(shop, pay).forEach { repository.enqueueWrite(it.request()) } }
        val applied =
            readings(records(NOVEMBER, DECEMBER)) { repository ->
                waitAndChange(repository) { it.copy(serverOperationId = it.operationId, appliedAtEpochMs = 2L) }
            }
        val committed =
            readings(
                records(NOVEMBER, DECEMBER),
            ) { repository -> waitAndChange(repository) { it.copy(status = "committed", appliedAtEpochMs = 2L) } }

        val unknown =
            readings(records(NOVEMBER, DECEMBER)) { repository ->
                waitAndChange(repository) { it.copy(status = "uncertain", serverOperationId = it.operationId, appliedAtEpochMs = 2L) }
            }

        assertEquals(waiting.take(SHEET_READINGS), applied.take(SHEET_READINGS))
        assertEquals(waiting.take(SHEET_READINGS), committed.take(SHEET_READINGS))
        assertEquals(waiting.take(SHEET_READINGS), unknown.take(SHEET_READINGS))
    }

    private suspend fun waitAndChange(
        repository: LocalBudgetRepository,
        change: (OutboxOperationEntity) -> OutboxOperationEntity,
    ) {
        listOf(shop, pay).forEach { repository.enqueueWrite(it.request()) }
        val outbox = repository.database.outboxDao()
        repository.readPendingWrites(BUDGET).forEach { outbox.put(change(it)) }
    }

    @Test
    fun deletingATransferFromOffBudgetTakesBackWhatItsOtherSideBrought() =
        withStoredBudget(
            records(NOVEMBER, DECEMBER) +
                listOf(
                    storedRecord("account", "brokerage", """{"id":"brokerage","name":"Brokerage","offbudget":true}"""),
                    storedRecord("payee", "to-checking", """{"id":"to-checking","name":"","transfer_acct":"checking"}"""),
                    storedRecord(
                        "transaction",
                        "in",
                        """{"id":"in","account":"checking","date":"2026-11-02","amount":800,"category":"salary"}""",
                    ),
                ),
        ) { repository ->
            val out = """{"id":"out","account":"brokerage","date":"2026-11-02","amount":-800,"payee":"to-checking","transferId":"in"}"""
            val delete =
                OutboxOperationEntity(
                    "op-out",
                    "key-out",
                    BUDGET,
                    "transaction",
                    "out",
                    LocalWriteAction.DELETE.name,
                    "r-out",
                    out,
                    "{}",
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "queued",
                    0,
                    null,
                    null,
                    1L,
                    1L,
                )

            assertEquals(emptyMap<String, WaitingActivity>(), repository.waitingTransactionActivity(BUDGET))
            val outbox = repository.database.outboxDao()
            outbox.put(delete.copy(operationId = "other", idempotencyKey = "key-other", budgetId = "other"))
            outbox.put(delete)

            assertEquals(
                mapOf("op-out" to WaitingActivity(mapOf("2026-11" to mapOf("salary" to -800L)))),
                repository.waitingTransactionActivity(BUDGET),
            )
        }

    private class Spend(
        val id: String,
        val category: String,
        val date: String,
        val amount: Long,
    ) {
        val json = """{"id":"$id","date":"$date","account":"checking","category":"$category","amount":$amount}"""

        fun stored() = storedRecord("transaction", id, json)

        fun request() =
            LocalWriteRequest(
                operationId = "op-$id",
                idempotencyKey = "key-$id",
                budgetId = BUDGET,
                recordType = "transaction",
                recordId = id,
                action = LocalWriteAction.CREATE,
                baseRevision = null,
                baseSnapshotJson = null,
                patchJson = json,
                optimisticJson = json,
                createdAtEpochMs = 1L,
                optimisticProjection = LocalRecordProjection(date, "checking", category, null, amount, null),
            )
    }

    private val shop = Spend("w-food", "food", "2026-11-20", -12_000)
    private val pay = Spend("w-pay", "salary", "2026-12-02", 5_000)

    /**
     * What every surface reads from [records] once [setUp] has run: December's To Budget, income available, last
     * month's overspending and income, each month's Food figures, the widgets, formula cells and the alerts, which read
     * the months, then the period months and counted spending, which also count the transactions themselves.
     */
    private fun readings(
        records: List<RemoteBudgetRecord>,
        setUp: suspend (LocalBudgetRepository) -> Unit = {},
    ): List<Any?> {
        var read: List<Any?> = emptyList()
        withStoredBudget(records) { repository ->
            setUp(repository)
            val november = repository.queuedBudgetMonth(BUDGET, "2026-11")!!
            val december = repository.queuedBudgetMonth(BUDGET, "2026-12")!!
            val preferences = mapOf("selectedBudgetId" to BUDGET)
            val counting = storedCounting(repository, BUDGET, ACTUAL_PLAN)
            val formulas = repository.readFormulaBudget(BUDGET, "2026-12-20", counting.waiting, ActualRelease.newest)
            val months = readPeriodMonths(repository, BUDGET, MONTHS, MONTHS, counting, "2026-12-31")
            read =
                listOf(
                    listOf("toBudget", "incomeAvailable", "lastMonthOverspent", "totalIncome").map { december.number(it) },
                    listOf("totalSpent", "totalBalance").map { november.number(it) } + november.food(),
                    december.food(),
                    budgetWidgetSummary(repository, preferences, "2026-12-15")?.readyToAssignMinor,
                    categoryWidgetSummary(repository, preferences, "2026-11-15", listOf("food"))?.categories,
                    formulas.monthCell("2026-11", "food", "leftover"),
                    formulas.monthCell("2026-12", "salary", "spent"),
                    newlyOverspentCategories(repository, AppPreferencesStore(repository.database), "test", BUDGET, "2026-11"),
                    months,
                    overBudgetCategories(months),
                    counting.flows("2026-11", "2026-11-30").spendingByCategory,
                )
        }
        return read
    }

    private fun JsonObject.number(key: String) = this[key]?.jsonPrimitive?.longOrNull

    private fun JsonObject.food(): List<Long?> {
        val food =
            getValue("categoryGroups")
                .jsonArray
                .flatMap { it.jsonObject.getValue("categories").jsonArray }
                .map { it.jsonObject }
                .single { it["id"]?.jsonPrimitive?.content == "food" }
        return listOf(food.number("budgeted"), food.number("spent"), food.number("balance"))
    }

    private fun records(
        november: String,
        december: String,
    ) = listOf(
        storedRecord("account", "checking", """{"id":"checking","name":"Checking"}"""),
        storedRecord("category-group", "everyday", """{"id":"everyday","name":"Everyday"}"""),
        storedRecord("category-group", "income", """{"id":"income","name":"Income","is_income":true}"""),
        storedRecord("category", "food", """{"id":"food","name":"Food","group_id":"everyday"}""", "Food"),
        storedRecord("category", "salary", """{"id":"salary","name":"Salary","group_id":"income","is_income":true}""", "Salary"),
        storedRecord("transaction", "n-food", """{"date":"2026-11-07","account":"checking","category":"food","amount":-30000}"""),
        storedRecord("transaction", "n-pay", """{"date":"2026-11-01","account":"checking","category":"salary","amount":100000}"""),
        storedRecord("transaction", "d-food", """{"date":"2026-12-07","account":"checking","category":"food","amount":-25000}"""),
        storedRecord("transaction", "d-pay", """{"date":"2026-12-01","account":"checking","category":"salary","amount":20000}"""),
        storedRecord("budget-month", "2026-11", november),
        storedRecord("budget-month", "2026-12", december),
    )

    private companion object {
        const val BUDGET = "budget"
        const val SHEET_READINGS = 8
        val MONTHS = listOf("2026-11", "2026-12")

        fun month(
            month: String,
            summary: String,
            food: String,
            received: Long,
        ) = """{"month":"$month",$summary,"categoryGroups":[{"id":"everyday","is_income":false,"categories":[""" +
            """{"id":"food","name":"Food","is_income":false,$food,"carryover":false}]},""" +
            """{"id":"income","is_income":true,"categories":[{"id":"salary","name":"Salary","is_income":true,"received":$received}]}]}"""

        val NOVEMBER =
            month(
                "2026-11",
                """"toBudget":70000,"incomeAvailable":100000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-30000,"totalBalance":0,"totalIncome":100000""",
                """"budgeted":30000,"spent":-30000,"balance":0""",
                100_000,
            )
        val DECEMBER =
            month(
                "2026-12",
                """"toBudget":60000,"incomeAvailable":90000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-25000,"totalBalance":5000,"totalIncome":20000""",
                """"budgeted":30000,"spent":-25000,"balance":5000""",
                20_000,
            )
        val NOVEMBER_AFTER =
            month(
                "2026-11",
                """"toBudget":70000,"incomeAvailable":100000,"lastMonthOverspent":0,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-42000,"totalBalance":-12000,"totalIncome":100000""",
                """"budgeted":30000,"spent":-42000,"balance":-12000""",
                100_000,
            )
        val DECEMBER_AFTER =
            month(
                "2026-12",
                """"toBudget":53000,"incomeAvailable":95000,"lastMonthOverspent":-12000,"forNextMonth":0,"heldByHand":0,""" +
                    """"totalBudgeted":-30000,"totalSpent":-25000,"totalBalance":5000,"totalIncome":25000""",
                """"budgeted":30000,"spent":-25000,"balance":5000""",
                25_000,
            )
    }
}
