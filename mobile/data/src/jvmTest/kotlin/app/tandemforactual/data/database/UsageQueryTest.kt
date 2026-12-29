package app.tandemforactual.data.database

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.store.InvalidLocalWriteException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RecordUsage
import app.tandemforactual.data.store.accountUsage
import app.tandemforactual.data.store.budgetedByMonth
import app.tandemforactual.data.store.categoryGroupUsage
import app.tandemforactual.data.store.categoryUsage
import app.tandemforactual.data.store.countTransactions
import app.tandemforactual.data.store.observeTransactionCount
import app.tandemforactual.data.store.payeeTransactionCounts
import app.tandemforactual.data.store.payeeUsage
import app.tandemforactual.data.store.ruleUsage
import app.tandemforactual.data.store.scheduledTransactionIds
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class UsageQueryTest {
    @Test
    fun payeeCountsSplitLinesAndSkipsParentsDeletedRowsAndOtherBudgets() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("plain", payeeId = "coffee"),
                    transaction("split", payeeId = "coffee", isParent = true),
                    transaction("split-a", payeeId = "coffee"),
                    transaction("split-b", payeeId = "coffee"),
                    transaction("other", payeeId = "rent"),
                    transaction("deleted-here", payeeId = "coffee", localDeleted = true),
                    transaction("deleted-remote", payeeId = "coffee", remoteDeleted = true),
                    transaction("edited-after-remote-delete", payeeId = "coffee", remoteDeleted = true, local = "{}"),
                    transaction("elsewhere", payeeId = "coffee", budgetId = "other"),
                    rule("by-payee", condition("payee", "is", "\"coffee\"")),
                    rule("in-list", condition("payee", "oneOf", """["rent","coffee"]""")),
                    rule("sets-payee", condition("notes", "contains", "\"latte\""), action("payee", "\"coffee\"")),
                    rule("other-payee", condition("payee", "is", "\"rent\"")),
                    rule("same-id-other-field", condition("notes", "is", "\"coffee\"")),
                    rule("tombstoned", condition("payee", "is", "\"coffee\""), extra = ",\"tombstone\":true"),
                    rule("deleted", condition("payee", "is", "\"coffee\""), localDeleted = true),
                    record("rule", "broken", "not json"),
                    record("rule", "odd-items", """{"conditions":["payee",3,null],"actions":"payee"}"""),
                    record("rule", "no-arrays", """{"id":"no-arrays"}"""),
                ),
            )

            assertEquals(RecordUsage(transactions = 4, rules = 3), repository.payeeUsage(BUDGET, "coffee"))
            assertEquals(RecordUsage(transactions = 1, rules = 2), repository.payeeUsage(BUDGET, "rent"))
            assertEquals(RecordUsage(), repository.payeeUsage(BUDGET, "unused"))
            assertEquals(mapOf("coffee" to 4L, "rent" to 1L), repository.payeeTransactionCounts(BUDGET))
        }

    @Test
    fun theBudgetsTransactionCountMatchesTheSearchRuleForSplitsDeletesAndOffBudgetAccounts() =
        withRepository { database, repository ->
            val records =
                listOf(
                    transaction("plain", accountId = "checking"),
                    transaction("split", accountId = "checking", isParent = true),
                    transaction("split-a", accountId = "checking"),
                    transaction("split-b", accountId = "checking"),
                    transaction("brokerage", accountId = "off-budget"),
                    transaction("deleted-here", localDeleted = true),
                    transaction("deleted-remote", remoteDeleted = true),
                    transaction("elsewhere", budgetId = "other"),
                    transaction("no-amount").copy(amountMinor = null),
                )
            database.budgetRecordDao().putAll(records)

            assertEquals(4L, repository.countTransactions(BUDGET))
            assertEquals(4L, repository.observeTransactionCount(BUDGET).first())
            val visible = database.budgetRecordDao().observeSearchableTransactions(BUDGET).first()
            assertEquals(4, visible.count { it.countsAsTransaction })
            assertFailsWith<InvalidLocalWriteException> { repository.countTransactions("") }
        }

    @Test
    fun categoryCountsSplitChildrenAndRuleConditionsAndActions() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("split", isParent = true),
                    transaction("split-food", categoryId = "food"),
                    transaction("split-fuel", categoryId = "fuel"),
                    transaction("groceries", categoryId = "food"),
                    transaction("gone", categoryId = "food", localDeleted = true),
                    rule("food-condition", condition("category", "is", "\"food\"")),
                    rule("food-action", condition("payee", "is", "\"shop\""), action("category", "\"food\"")),
                    rule("fuel-action", condition("payee", "is", "\"station\""), action("category", "\"fuel\"")),
                ),
            )

            assertEquals(RecordUsage(transactions = 2, rules = 2), repository.categoryUsage(BUDGET, "food"))
            assertEquals(RecordUsage(transactions = 1, rules = 1), repository.categoryUsage(BUDGET, "fuel"))
        }

    @Test
    fun categoryNeedsMovingOnlyWithTransactionsOrABudgetedAmount() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("groceries", categoryId = "food"),
                    transaction("gone", categoryId = "spare", localDeleted = true),
                    month("2026-11", """{"id":"rent","budgeted":120000},{"id":"spare","budgeted":0},{"id":"fuel","budgeted":null}"""),
                    month("2026-12", """{"id":"spare"},"odd",{"id":"gym","budgeted":-500}"""),
                    record(
                        "budget-month",
                        "2026-10",
                        """{"categoryGroups":[{"id":"g","categories":[{"id":"spare","budgeted":900}]}]}""",
                        localDeleted = true,
                    ),
                    record("budget-month", "broken", "not json"),
                    record("budget-month", "no-groups", """{"categoryGroups":["odd"]}"""),
                ),
            )

            assertEquals(RecordUsage(transactions = 1), repository.categoryUsage(BUDGET, "food"))
            assertTrue(repository.categoryUsage(BUDGET, "food").needsTransfer)
            assertEquals(RecordUsage(budgetedMonths = 1), repository.categoryUsage(BUDGET, "rent"))
            assertTrue(repository.categoryUsage(BUDGET, "rent").needsTransfer)
            assertTrue(repository.categoryUsage(BUDGET, "gym").needsTransfer)
            assertFalse(repository.categoryUsage(BUDGET, "spare").needsTransfer)
            assertFalse(repository.categoryUsage(BUDGET, "fuel").needsTransfer)
        }

    @Test
    fun groupCountsItsLiveCategoriesTheirTransactionsAndRulesForEither() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    record("category", "food", """{"name":"Food","group_id":"living"}"""),
                    record("category", "fuel", """{"name":"Fuel","group":"living"}"""),
                    record("category", "fun", """{"name":"Fun","group_id":"extras"}"""),
                    record("category", "removed", """{"group_id":"living"}""", localDeleted = true),
                    record("category", "broken", "not json"),
                    transaction("t1", categoryId = "food"),
                    transaction("t2", categoryId = "fuel"),
                    transaction("t3", categoryId = "fun"),
                    transaction("t4", categoryId = "removed"),
                    rule("group-condition", condition("category_group", "is", "\"living\"")),
                    rule("child-action", condition("payee", "is", "\"x\""), action("category", "\"fuel\"")),
                    rule("other-group", condition("category_group", "is", "\"extras\"")),
                ),
            )

            assertEquals(
                RecordUsage(transactions = 2, rules = 2, childCategories = 2),
                repository.categoryGroupUsage(BUDGET, "living"),
            )
            assertEquals(RecordUsage(), repository.categoryGroupUsage(BUDGET, "empty"))
        }

    @Test
    fun groupNeedsMovingWhenAnyOfItsCategoriesHasABudgetedAmount() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    record("category", "rent", """{"name":"Rent","group_id":"bills"}"""),
                    record("category", "water", """{"name":"Water","group_id":"bills"}"""),
                    record("category", "spare", """{"name":"Spare","group_id":"unused"}"""),
                    month("2026-11", """{"id":"rent","budgeted":120000},{"id":"water","budgeted":0},{"id":"spare","budgeted":0}"""),
                    month("2026-12", """{"id":"water","budgeted":3000}"""),
                ),
            )

            val bills = repository.categoryGroupUsage(BUDGET, "bills")
            assertEquals(RecordUsage(childCategories = 2, budgetedMonths = 2), bills)
            assertTrue(bills.needsTransfer)
            assertFalse(repository.categoryGroupUsage(BUDGET, "unused").needsTransfer)
        }

    @Test
    fun accountCountsTransactionsRulesAndBalanceAcrossEveryDate() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("paid", accountId = "card", amountMinor = -2_000, date = "2026-03-01"),
                    transaction("split", accountId = "card", amountMinor = -1_000, date = "2026-03-02", isParent = true),
                    transaction("split-a", accountId = "card", amountMinor = -600, date = "2026-03-02", parentId = "split"),
                    transaction("split-b", accountId = "card", amountMinor = -400, date = "2026-03-02", parentId = "split"),
                    transaction("future", accountId = "card", amountMinor = -5_000, date = "2026-04-01"),
                    transaction("removed", accountId = "card", amountMinor = -9_000, date = "2026-03-03", remoteDeleted = true),
                    rule("by-account", condition("account", "is", "\"card\"")),
                ),
            )

            assertEquals(
                RecordUsage(transactions = 4, rules = 1, balanceMinor = -8_000),
                repository.accountUsage(BUDGET, "card"),
            )
        }

    @Test
    fun ruleCountsTheSchedulesBuiltOnIt() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","rule":"rent-rule"}"""),
                    record("schedule", "old-rent", """{"rule":"rent-rule"}""", localDeleted = true),
                    record("schedule", "gym", """{"rule":"gym-rule"}"""),
                    record("schedule", "broken", "not json"),
                ),
            )

            assertEquals(RecordUsage(schedules = 1), repository.ruleUsage(BUDGET, "rent-rule"))
            assertEquals(RecordUsage(), repository.ruleUsage(BUDGET, "lonely-rule"))
            assertFailsWith<IllegalArgumentException> { repository.ruleUsage(BUDGET, "") }
        }

    @Test
    fun scheduledTransactionsAreThoseLinkedToAScheduleInTheDates() =
        withRepository { database, repository ->
            val linked = """{"schedule":"rent"}"""
            database.budgetRecordDao().putAll(
                listOf(
                    transaction("posted", local = linked),
                    transaction("by-hand", local = """{"schedule":null}"""),
                    transaction("before", date = "2025-12-31", local = linked),
                    transaction("deleted", local = linked, localDeleted = true),
                ),
            )

            assertEquals(setOf("posted"), repository.scheduledTransactionIds(BUDGET, "2026-01-01", "2026-12-31"))
        }

    @Test
    fun aRepeatingSchedulesPayeeAndAmountCountWithoutALink() =
        withRepository { database, repository ->
            val yearly = """{"frequency":"yearly","start":"2026-03-20"}"""
            database.budgetRecordDao().putAll(
                listOf(
                    record("schedule", "insurance", """{"name":"Car insurance","rule":"insurance-rule"}"""),
                    record("schedule", "once", """{"name":"Deposit","rule":"once-rule"}"""),
                    rule(
                        "insurance-rule",
                        listOf(
                            condition("payee", "is", "\"insurer\""),
                            condition("amount", "isapprox", "-108000"),
                            condition("date", "isapprox", yearly),
                        ).joinToString(","),
                    ),
                    rule(
                        "once-rule",
                        listOf(
                            condition("payee", "is", "\"landlord\""),
                            condition("amount", "is", "-50000"),
                            condition("date", "is", "\"2026-03-01\""),
                        ).joinToString(","),
                    ),
                    transaction("by-hand", payeeId = "insurer", amountMinor = -108_000, date = "2026-03-20"),
                    transaction("dearer", payeeId = "insurer", amountMinor = -150_000, date = "2026-04-02"),
                    transaction("elsewhere", payeeId = "cafe", amountMinor = -108_000),
                    transaction("deposit", payeeId = "landlord", amountMinor = -50_000),
                ),
            )

            assertEquals(setOf("by-hand"), repository.scheduledTransactionIds(BUDGET, "2026-01-01", "2026-12-31"))
        }

    @Test
    fun aSplitPaymentOfAScheduleIsMatchedByItsTotalAndNamedByItsParent() =
        withRepository { database, repository ->
            val monthly = """{"frequency":"monthly","start":"2026-03-01"}"""
            val linked = """{"schedule":"gym"}"""
            database.budgetRecordDao().putAll(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","rule":"rent-rule"}"""),
                    rule(
                        "rent-rule",
                        listOf(
                            condition("payee", "is", "\"landlord\""),
                            condition("amount", "is", "-100000"),
                            condition("date", "isapprox", monthly),
                        ).joinToString(","),
                    ),
                    transaction("rent", payeeId = "landlord", amountMinor = -100_000, isParent = true),
                    transaction("rent-flat", payeeId = "landlord", amountMinor = -80_000, parentId = "rent"),
                    transaction("rent-parking", payeeId = "landlord", amountMinor = -20_000, parentId = "rent"),
                    transaction("gym-line", amountMinor = -3_000, parentId = "gym", local = linked),
                ),
            )

            assertEquals(setOf("rent", "gym"), repository.scheduledTransactionIds(BUDGET, "2026-01-01", "2026-12-31"))
        }

    @Test
    fun budgetedAmountsAreReadForTheYearsOwnMonthsOnly() =
        withRepository { database, repository ->
            database.budgetRecordDao().putAll(
                listOf(
                    record("budget-month", "2025-12", """{"month":"2025-12","totalBudgeted":900,"categoryGroups":[]}"""),
                    record("budget-month", "2026-02", """{"month":"2026-02","totalBudgeted":500,"categoryGroups":[]}"""),
                ),
            )

            assertEquals(mapOf(2 to 500L), repository.budgetedByMonth(BUDGET, 2026))
        }

    @Test
    fun payeeCountsWalkThePayeeIndex() =
        withRepository { database, _, path ->
            database.budgetRecordDao().countVisible(BUDGET, "transaction")
            val connection = BundledSQLiteDriver().open(path)
            try {
                val plan =
                    connection
                        .prepare(
                            "EXPLAIN QUERY PLAN SELECT COUNT(*) FROM budget_records WHERE budgetId = 'b' " +
                                "AND recordType = 'transaction' AND isParent = 0 AND payeeId = 'p'",
                        ).use { statement -> buildList { while (statement.step()) add(statement.getText(3)) } }
                assertTrue(plan.any { "recordType_payeeId" in it }, plan.toString())
            } finally {
                connection.close()
            }
        }

    private fun withRepository(block: suspend (TandemDatabase, LocalBudgetRepository) -> Unit) =
        withRepository { database, repository, _ -> block(database, repository) }

    private fun withRepository(block: suspend (TandemDatabase, LocalBudgetRepository, String) -> Unit) =
        runBlocking {
            val file = File.createTempFile("usage", ".db").apply { delete() }
            val database =
                openTandemDatabase(Room.databaseBuilder<TandemDatabase>(name = file.path).setQueryCoroutineContext(Dispatchers.IO))
            try {
                block(database, LocalBudgetRepository(database) { 100L }, file.path)
            } finally {
                database.close()
                listOf("", "-wal", "-shm").forEach { File(file.path + it).delete() }
            }
        }

    private fun condition(
        field: String,
        op: String,
        value: String,
    ) = """{"field":"$field","op":"$op","value":$value,"type":"id"}"""

    private fun action(
        field: String,
        value: String,
    ) = """{"field":"$field","op":"set","value":$value}"""

    private fun rule(
        id: String,
        condition: String,
        action: String? = null,
        extra: String = "",
        localDeleted: Boolean = false,
    ) = record(
        "rule",
        id,
        """{"id":"$id","conditions":[$condition],"actions":[${action.orEmpty()}]$extra}""",
        localDeleted = localDeleted,
    )

    private fun record(
        type: String,
        id: String,
        json: String,
        localDeleted: Boolean = false,
    ) = BudgetRecordEntity(BUDGET, type, id, json, "r", null, localDeleted, false, "g", null, null, null, null, null, null)

    private fun month(
        id: String,
        categories: String,
    ) = record("budget-month", id, """{"month":"$id","categoryGroups":[{"id":"g","categories":[$categories]}]}""")

    private fun transaction(
        id: String,
        payeeId: String? = null,
        categoryId: String? = null,
        accountId: String? = null,
        amountMinor: Long = -100,
        date: String = "2026-03-01",
        isParent: Boolean = false,
        localDeleted: Boolean = false,
        remoteDeleted: Boolean = false,
        local: String? = null,
        budgetId: String = BUDGET,
        parentId: String? = null,
    ) = BudgetRecordEntity(
        budgetId = budgetId,
        recordType = "transaction",
        recordId = id,
        remoteJson = if (remoteDeleted) null else "{}",
        remoteRevision = "r",
        localJson = local,
        localDeleted = localDeleted,
        remoteDeleted = remoteDeleted,
        syncGeneration = "g",
        recordDate = date,
        accountId = accountId,
        categoryId = categoryId,
        payeeId = payeeId,
        amountMinor = amountMinor,
        budgetMonth = null,
        isParent = isParent,
        parentId = parentId,
    )

    private companion object {
        const val BUDGET = "b"
    }
}
