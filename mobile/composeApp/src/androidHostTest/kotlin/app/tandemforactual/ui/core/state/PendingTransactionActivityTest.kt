package app.tandemforactual.ui.core.state

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingTransactionActivityTest {
    @Test
    fun categorizingAnExpenseShowsTheOverspendingBeforeItSyncs() {
        val write = write("categorize", "UPDATE", base = expense(category = null), optimistic = expense(category = "rent"))
        val activity = pendingTransactionActivity(listOf(write), MONTH, emptySet())

        val summary = month().withPendingActivity(PendingActivityOverlay().update(activity, setOf("categorize"), "r1"))

        val rent = summary.groups.flatMap { it.categories }.single { it.id == "rent" }
        assertEquals(-1_500L, rent.activityMinor)
        assertEquals(-500L, rent.balanceMinor)
        assertTrue(rent.pendingChanges)
        assertEquals(-1_500L, summary.totalSpentMinor)
        assertEquals(-500L, summary.totalBalanceMinor)
        assertEquals(500L, summary.toBudgetMinor)
        assertFalse(
            summary.groups
                .flatMap { it.categories }
                .single { it.id == "salary" }
                .pendingChanges,
        )
    }

    @Test
    fun incomeAddsToWhatIsLeftToBudget() {
        val write = write("paid", "CREATE", base = null, optimistic = expense(category = "salary", amount = 2_000L))

        val summary = month().withPendingActivity(pendingTransactionActivity(listOf(write), MONTH, emptySet()).values.single())

        assertEquals(2_500L, summary.toBudgetMinor)
        assertEquals(3_500L, summary.totalIncomeMinor)
        assertEquals(3_500L, summary.incomeAvailableMinor)
        assertEquals(0L, summary.totalSpentMinor)
    }

    @Test
    fun countsOnlyEditsTheMonthDoesNotHaveYet() {
        val writes =
            listOf(
                write("moved", "UPDATE", expense(category = "rent"), expense(category = "food")),
                write("deleted", "DELETE", expense(category = "rent", amount = -200L), optimistic = null),
                write("split", "CREATE", null, """{"date":"$MONTH-04","account":"checking","subtransactions":$SPLIT}"""),
                write("other-month", "CREATE", null, expense(category = "rent", date = "2026-11-30")),
                write("off-budget", "CREATE", null, expense(category = "rent", account = "loan")),
                write("uploading", "CREATE", null, expense(category = "rent"), serverOperationId = "uploading"),
                write("conflict", "CREATE", null, expense(category = "rent"), status = "conflict"),
                write("unreadable", "CREATE", null, "not json"),
                write("no-amount", "CREATE", null, """{"date":"$MONTH-04","category":"rent"}"""),
                write("account", "UPDATE", null, """{"id":"checking"}""", recordType = "account"),
            )

        val activity = pendingTransactionActivity(writes, MONTH, setOf("loan"))

        assertEquals(
            mapOf(
                "moved" to mapOf("rent" to 1_500L, "food" to -1_500L),
                "deleted" to mapOf("rent" to 200L),
                "split" to mapOf("rent" to -300L, "food" to -100L),
            ),
            activity,
        )
    }

    @Test
    fun aSentEditStaysUntilTheRecomputedMonthArrives() {
        val overlay = PendingActivityOverlay()
        val activity = mapOf("sent" to mapOf("rent" to -1_500L), "rejected" to mapOf("food" to -40L))
        assertEquals(mapOf("rent" to -1_500L, "food" to -40L), overlay.update(activity, setOf("sent", "rejected"), "r1"))

        assertEquals(mapOf("rent" to -1_500L), overlay.update(emptyMap(), setOf("rejected"), "r1"))
        assertEquals(mapOf("rent" to -1_500L), overlay.update(emptyMap(), emptySet(), "r1"))
        assertEquals(emptyMap(), overlay.update(emptyMap(), emptySet(), "r2"))
    }

    @Test
    fun noActivityLeavesTheMonthAsSynced() {
        val synced = month()

        assertEquals(synced, synced.withPendingActivity(emptyMap()))
        assertEquals(synced, synced.withPendingActivity(mapOf("missing" to -10L)))
    }

    private fun month(): LiveBudgetMonthSummary =
        checkNotNull(
            liveBudgetMonthSummary(
                BudgetRecordEntity(
                    budgetId = "budget",
                    recordType = "budget-month",
                    recordId = MONTH,
                    remoteJson = MONTH_JSON,
                    remoteRevision = "r1",
                    localJson = null,
                    localDeleted = false,
                    remoteDeleted = false,
                    syncGeneration = "generation",
                    recordDate = null,
                    accountId = null,
                    categoryId = null,
                    payeeId = null,
                    amountMinor = null,
                    budgetMonth = null,
                ),
                emptyList(),
                emptyList(),
            ),
        )

    private fun expense(
        category: String?,
        amount: Long = -1_500L,
        date: String = "$MONTH-03",
        account: String = "checking",
    ): String {
        val categoryJson = category?.let { "\"$it\"" } ?: "null"
        return """{"id":"t1","account":"$account","amount":$amount,"date":"$date","category":$categoryJson}"""
    }

    private fun write(
        id: String,
        action: String,
        base: String?,
        optimistic: String?,
        status: String = "queued",
        serverOperationId: String? = null,
        recordType: String = "transaction",
    ) = OutboxOperationEntity(
        operationId = id,
        idempotencyKey = id,
        budgetId = "budget",
        recordType = recordType,
        recordId = "t1",
        action = action,
        baseRevision = base?.let { "revision" },
        baseSnapshotJson = base,
        patchJson = "{}",
        optimisticJson = optimistic,
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = serverOperationId,
        lastErrorCode = null,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
    )

    private companion object {
        const val MONTH = "2026-12"
        const val SPLIT = """[{"amount":-300,"category":"rent"},{"amount":-100,"category":"food"},{"amount":-50,"category":null}]"""
        const val MONTH_JSON =
            """{"month":"2026-12","toBudget":500,"incomeAvailable":1500,"totalBudgeted":1000,"totalSpent":0,"totalBalance":1000,""" +
                """"totalIncome":1500,"categoryGroups":[{"id":"bills","name":"Bills","is_income":false,"categories":[""" +
                """{"id":"rent","name":"Rent","budgeted":1000,"spent":0,"balance":1000},""" +
                """{"id":"food","name":"Food","budgeted":0,"spent":0,"balance":0}]},""" +
                """{"id":"income","name":"Income","is_income":true,"categories":[{"id":"salary","name":"Salary","received":1500}]}]}"""
    }
}
