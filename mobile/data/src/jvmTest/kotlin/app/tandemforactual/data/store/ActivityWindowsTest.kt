package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import app.tandemforactual.data.database.ActivityWindowSql
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class ActivityWindowsTest : LocalBudgetRepositoryFixtures() {
    @Test
    fun windowsReadInEitherDirectionMatchTheWholeListInEveryOrder() = onBudget { repository -> checkEverything(repository) }

    @Test
    fun windowsStillMatchWithWaitingAddsEditsAndDeletesAndAfterTheyAreUndone() =
        onBudget { repository ->
            repository.enqueueWrite(created("added", amount = -2_500L, date = "2026-10-03"))
            repository.enqueueWrite(
                updateRequest(
                    operationId = "move-spend",
                    idempotencyKey = "key-move-spend",
                    recordId = "spend-b",
                    baseSnapshot = body("spend-b", -4_500L, 9.0),
                    optimistic = body("spend-b", -4_500L, 9.0),
                    projection = LocalRecordProjection("2026-10-03", "checking", "food", "market", -4_500L, null),
                ),
            )
            repository.enqueueWrite(
                updateRequest(
                    operationId = "drop-old",
                    idempotencyKey = "key-drop-old",
                    recordId = "old-spend",
                    action = LocalWriteAction.DELETE,
                    baseSnapshot = body("old-spend", -800L, 2.0),
                    patch = "{}",
                    optimistic = null,
                    projection = null,
                ),
            )
            repository.enqueueWrite(
                updateRequest(
                    operationId = "edit-part",
                    idempotencyKey = "key-edit-part",
                    recordId = "mortgage-2",
                    baseSnapshot = body("mortgage-2", -3_000L, 6.0, parentId = "mortgage"),
                    patch = "{\"amount\":-3500}",
                    optimistic = body("mortgage-2", -3_500L, 6.0, parentId = "mortgage"),
                    projection = LocalRecordProjection("2026-10-03", "checking", "food", "market", -3_500L, null),
                ),
            )
            repository.enqueueWrite(
                updateRequest(
                    operationId = "drop-part",
                    idempotencyKey = "key-drop-part",
                    recordId = "mortgage-3",
                    action = LocalWriteAction.DELETE,
                    baseSnapshot = body("mortgage-3", -2_000L, 5.0, parentId = "mortgage"),
                    patch = "{}",
                    optimistic = null,
                    projection = null,
                ),
            )
            checkEverything(repository)

            repository.discardWrite("drop-part")
            repository.discardWrite("edit-part")
            repository.discardWrite("drop-old")
            repository.discardWrite("move-spend")
            checkEverything(repository)
        }

    @Test
    fun aDayOpensAtItsFirstRowInBothDateOrders() =
        onBudget { repository ->
            val newest = repository.findActivityWindowAtDate(BUDGET, ActivityWindowOrder.NEWEST_FIRST, DAY, 4)
            val oldest = repository.findActivityWindowAtDate(BUDGET, ActivityWindowOrder.OLDEST_FIRST, DAY, 4)

            val newestList = listed(repository, ActivityWindowOrder.NEWEST_FIRST, null)
            val oldestList = listed(repository, ActivityWindowOrder.OLDEST_FIRST, null)
            assertEquals(newestList.dropWhile { (it.recordDate ?: "") > DAY }.take(4), newest)
            assertEquals(oldestList.dropWhile { it.recordDate == null || it.recordDate < DAY }.take(4), oldest)
            val earlyDay = "2026-09-15"
            val early = repository.findActivityWindowAtDate(BUDGET, ActivityWindowOrder.NEWEST_FIRST, earlyDay, 4)
            assertEquals(newestList.dropWhile { (it.recordDate ?: "") > earlyDay }.take(4), early)
            assertTrue(early.any { it.recordDate == null })
            assertFailsWith<IllegalArgumentException> {
                repository.findActivityWindowAtDate(BUDGET, ActivityWindowOrder.LARGEST_FIRST, DAY, 4)
            }
        }

    @Test
    fun payeeOrderListsEachGroupOfEqualNamesTogetherNewestFirstLikeTheSortDoes() =
        onBudget(payeeRows()) { repository ->
            val payees = repository.findActivityPayeeIds(BUDGET)
            val groups = activityPayeeGroups(payees, this::payeeName)
            assertTrue(payees.hasNoPayee)
            assertFalse("p-parent-only" in payees.ids)
            assertTrue(groups.any { it.payeeIds.size > 1 })
            assertTrue(groups.any { it.noPayee })
            for (account in listOf(null, "checking")) {
                val expected =
                    listed(repository, ActivityWindowOrder.NEWEST_FIRST, account)
                        .sortedWith { a, b -> payeeName(a.payeeId).compareTo(payeeName(b.payeeId), ignoreCase = true) }
                        .map { it.recordId }
                val forward = mutableListOf<ActivityPayeeRow>()
                while (true) {
                    val page = repository.findActivityPayeeWindow(BUDGET, groups, 3, forward.lastOrNull(), account)
                    if (page.isEmpty()) break
                    forward += page
                }
                assertEquals(expected, forward.map { it.row.recordId }, "payee forward $account")
                var backward = listOf(forward.last())
                while (true) {
                    val page = repository.findActivityPayeeWindowBefore(BUDGET, groups, 3, backward.first(), account)
                    if (page.isEmpty()) break
                    backward = page + backward
                }
                assertEquals(expected, backward.map { it.row.recordId }, "payee backward $account")
            }
            assertFailsWith<IllegalArgumentException> { repository.findActivityPayeeWindow(BUDGET, groups, 0, null, null) }
        }

    @Test
    fun everyDatedReadUsesAnIndexAndNeverSortsTheTable() =
        onBudget { repository ->
            val sorted =
                listOf(
                    ActivityWindowSql.DATED_OLDER,
                    ActivityWindowSql.DATED_NEWER,
                    ActivityWindowSql.DATED_OLDER_ACCOUNT,
                    ActivityWindowSql.DATED_NEWER_ACCOUNT,
                    ActivityWindowSql.UNDATED_OLDER,
                    ActivityWindowSql.UNDATED_NEWER,
                )
            for (sql in sorted) {
                val plan = plan(repository, sql)
                assertFalse("TEMP B-TREE" in plan, plan)
                assertTrue(plan.lines().filter { "budget_records" in it }.all { "USING" in it }, plan)
            }
            val ranges =
                listOf(
                    ActivityWindowSql.PAYEE_DATED_OLDER,
                    ActivityWindowSql.PAYEE_DATED_NEWER,
                    ActivityWindowSql.PAYEE_UNDATED_OLDER,
                    ActivityWindowSql.PAYEE_UNDATED_NEWER,
                )
            for (sql in ranges) {
                val plan = plan(repository, sql)
                assertFalse("TEMP B-TREE" in plan, plan)
                assertTrue(plan.lines().filter { "budget_records" in it }.all { "SEARCH" in it && "USING" in it }, plan)
            }
            for (sql in listOf(ActivityWindowSql.LARGEST_FORWARD, ActivityWindowSql.SMALLEST_BACKWARD)) {
                assertTrue(plan(repository, sql).isNotBlank())
            }
            val others =
                listOf(
                    ActivityWindowSql.PAYEE_IDS,
                    ActivityWindowSql.HAS_NO_PAYEE,
                    ActivityWindowSql.ROW_COUNT,
                    ActivityWindowSql.SPLIT_PARTS,
                    ActivityWindowSql.SELECTION_ROWS,
                    ActivityWindowSql.PLAIN_SUM_DATED,
                    ActivityWindowSql.PLAIN_SUM_UNDATED,
                    ActivityWindowSql.SPLIT_SUM_DATED,
                    ActivityWindowSql.SPLIT_SUM_UNDATED,
                    ActivityWindowSql.MONTH_SUMS,
                )
            for (sql in others) {
                val plan = plan(repository, sql)
                assertTrue(plan.lines().filter { "budget_records" in it }.all { "USING" in it }, plan)
            }
        }

    private suspend fun plan(
        repository: LocalBudgetRepository,
        sql: String,
    ): String =
        repository.database.useReaderConnection { connection ->
            connection.usePrepared("EXPLAIN QUERY PLAN $sql") { statement ->
                buildList {
                    while (statement.step()) add(statement.getText(PLAN_DETAIL_COLUMN))
                }.joinToString("\n")
            }
        }

    private fun payeeName(payeeId: String?): String = PAYEE_NAMES[payeeId] ?: if (payeeId == null) "No payee" else "Removed payee"

    private fun payeeRows(): List<RemoteBudgetRecord> {
        val named =
            listOf(
                "p-muller" to 5,
                "p-muller-caps" to 4,
                "p-strasse" to 2,
                "p-strasse-caps" to 2,
                "p-istanbul" to 1,
                "p-istanbul-lower" to 2,
                "p-cafe" to 2,
                "p-cafe-plain" to 1,
                "p-savings" to 2,
                "p-gone" to 2,
                null to 3,
            )
        var counter = 0
        val splitParent =
            transaction(
                recordId = "t-split-parent",
                date = "2026-10-02",
                accountId = "checking",
                payeeId = "p-parent-only",
                amountMinor = -900L,
                bodyJson = body("t-split-parent", -900L, 0.0, parent = true),
            )
        return named.flatMap { (payee, rows) ->
            (1..rows).map {
                counter += 1
                val id = "t-${payee ?: "none"}-$it"
                val date = if (counter % 7 == 0) null else "2026-10-${(counter % 9 + 1).toString().padStart(2, '0')}"
                val account = if (counter % 3 == 0) "savings" else "checking"
                transaction(
                    recordId = id,
                    date = date,
                    accountId = account,
                    payeeId = payee,
                    amountMinor = -100L * counter,
                    bodyJson = body(id, -100L * counter, (counter % 4).toDouble()),
                )
            }
        } + splitParent + sameDayRows()
    }

    /** One day of two payees with equal names: a higher sort order comes first, then the id decides. */
    private fun sameDayRows(): List<RemoteBudgetRecord> =
        listOf("t-same-c" to "p-muller", "t-same-a" to "p-muller-caps", "t-same-b" to "p-muller").mapIndexed { index, (id, payee) ->
            val sortOrder = if (index == 0) 5.0 else 2.0
            transaction(
                recordId = id,
                date = "2026-10-20",
                accountId = "checking",
                payeeId = payee,
                amountMinor = -700L,
                bodyJson = body(id, -700L, sortOrder),
            )
        }

    @Test
    fun invalidReadsAreRefused() =
        onBudget { repository ->
            assertFailsWith<IllegalArgumentException> { repository.findActivityWindow(BUDGET, ActivityWindowOrder.NEWEST_FIRST, 0) }
            assertFailsWith<IllegalArgumentException> { repository.activityMonthSums(BUDGET, "October") }
            assertEquals(0L, repository.activityBalanceBefore(BUDGET, "checking", null))
        }

    private suspend fun checkEverything(repository: LocalBudgetRepository) {
        for (order in ActivityWindowOrder.entries) {
            for (account in listOf(null, "checking", "savings")) {
                val expected = listed(repository, order, account)
                val ids = expected.map { it.recordId }
                assertEquals(ids, walkForward(repository, order, account, 3).map { it.recordId }, "$order $account forward")
                assertEquals(ids, walkBackward(repository, order, account, 3).map { it.recordId }, "$order $account backward")
                assertEquals(expected.size.toLong(), repository.countActivityRows(BUDGET, account))
                val first = repository.findActivityWindow(BUDGET, order, 2, accountId = account)
                assertEquals(ids.take(2), first.map { it.recordId })
            }
        }
        val checking = listed(repository, ActivityWindowOrder.NEWEST_FIRST, "checking")
        checking.forEachIndexed { index, row ->
            val expected = balanceBefore(repository, checking, index)
            assertEquals(expected, repository.activityBalanceBefore(BUDGET, "checking", row), "balance before ${row.recordId}")
        }
        val everything = listed(repository, ActivityWindowOrder.NEWEST_FIRST, null)
        val padded = everything.map { it.recordId } + List(SELECTION_PADDING) { "missing-$it" }
        val picked = repository.findActivitySelection(BUDGET, padded).associateBy { it.recordId }
        assertEquals(everything.map { it.recordId }.toSet(), picked.keys)
        everything.forEach { row ->
            val read = picked.getValue(row.recordId)
            assertEquals(row.amountMinor ?: 0L, read.amountMinor, "amount of ${row.recordId}")
            assertEquals(row.cleared == true, read.cleared, "cleared of ${row.recordId}")
            assertEquals(row.reconciled == true, read.reconciled, "reconciled of ${row.recordId}")
            assertEquals(row.notes.orEmpty(), read.notes, "notes of ${row.recordId}")
        }
        val steps = repository.activitySteps(BUDGET, checking)
        checking.indices.forEach { from ->
            val anchor = repository.activityBalanceBefore(BUDGET, "checking", checking[from])
            for (index in from until checking.size) {
                val derived = anchor + steps.subList(from, index).sum()
                val message = "derived from ${checking[from].recordId} to ${checking[index].recordId}"
                assertEquals(balanceBefore(repository, checking, index), derived, message)
            }
        }
        for (month in listOf("2026-09", "2026-10", "2026-11", "2026-12")) {
            for (account in listOf(null, "checking")) {
                val newest = listed(repository, ActivityWindowOrder.NEWEST_FIRST, account)
                val rows = newest.filter { it.recordDate?.startsWith(month) == true }
                val sums = repository.activityMonthSums(BUDGET, month, account)
                assertEquals(rows.sumOf { maxOf(it.amountMinor ?: 0L, 0L) }, sums.inflow, "$month inflow")
                assertEquals(rows.sumOf { minOf(it.amountMinor ?: 0L, 0L) }, sums.outflow, "$month outflow")
                assertEquals(rows.size, sums.total, "$month count")
            }
        }
    }

    private suspend fun walkForward(
        repository: LocalBudgetRepository,
        order: ActivityWindowOrder,
        account: String?,
        size: Int,
    ): List<BudgetRecordEntity> {
        val all = mutableListOf<BudgetRecordEntity>()
        while (true) {
            val page = repository.findActivityWindow(BUDGET, order, size, all.lastOrNull(), account)
            if (page.isEmpty()) return all
            all += page
        }
    }

    private suspend fun walkBackward(
        repository: LocalBudgetRepository,
        order: ActivityWindowOrder,
        account: String?,
        size: Int,
    ): List<BudgetRecordEntity> {
        var all = emptyList<BudgetRecordEntity>()
        val end = walkForward(repository, order, account, size).lastOrNull() ?: return all
        all = listOf(end)
        while (true) {
            val page = repository.findActivityWindowBefore(BUDGET, order, size, all.first(), account)
            if (page.isEmpty()) return all
            all = page + all
        }
    }

    private suspend fun listed(
        repository: LocalBudgetRepository,
        order: ActivityWindowOrder,
        account: String?,
    ): List<BudgetRecordEntity> {
        val rows = repository.findRecords(BUDGET, "transaction").filter { !it.isParent && (account == null || it.accountId == account) }
        val newest = rows.sortedWith(newestFirst)
        return when (order) {
            ActivityWindowOrder.NEWEST_FIRST -> newest
            ActivityWindowOrder.OLDEST_FIRST -> newest.asReversed()
            ActivityWindowOrder.LARGEST_FIRST -> newest.sortedByDescending { abs(it.amountMinor ?: 0L) }
            ActivityWindowOrder.SMALLEST_FIRST -> newest.sortedBy { abs(it.amountMinor ?: 0L) }
        }
    }

    private suspend fun balanceBefore(
        repository: LocalBudgetRepository,
        listed: List<BudgetRecordEntity>,
        index: Int,
    ): Long {
        val splits = repository.findRecords(BUDGET, "transaction").filter { it.isParent }.associateBy { it.recordId }
        val parts = listed.withIndex().filter { splits[it.value.parentId]?.accountId == it.value.accountId }
        val lastPart = parts.groupBy({ it.value.parentId }, { it.index }).mapValues { it.value.max() }
        return listed.take(index).withIndex().sumOf { (position, row) ->
            val split = splits[row.parentId]
            when {
                row.parentId != null && split?.accountId != row.accountId -> 0L
                split == null -> row.amountMinor ?: 0L
                lastPart[split.recordId] == position -> split.amountMinor ?: 0L
                else -> 0L
            }
        }
    }

    private fun onBudget(
        records: List<RemoteBudgetRecord> = rows(),
        block: suspend (LocalBudgetRepository) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 100L }
            repository.applySnapshot(BUDGET, GENERATION, "c1", records)
            block(repository)
        } finally {
            database.close()
        }
    }

    private fun rows() =
        listOf(
            row("spend-a", "2026-10-05", -1_200L, 5.0),
            row("spend-b", "2026-10-04", -4_500L, 9.0),
            row("spend-c", "2026-10-05", -1_200L, 5.0),
            row("paycheck", "2026-10-05", 300_000L, 3.0),
            row("rent", "2026-10-03", -2_500L, 7.0),
            row("mortgage", "2026-10-03", -9_000L, 7.0, parent = true),
            row("mortgage-1", "2026-10-03", -4_000L, 7.0, parentId = "mortgage"),
            row("mortgage-2", "2026-10-03", -3_000L, 6.0, parentId = "mortgage"),
            row("mortgage-3", "2026-10-03", -2_000L, 5.0, parentId = "mortgage"),
            row("mortgage-4", "2026-10-02", -500L, 4.0, account = "savings", parentId = "mortgage"),
            row("refund", "2026-10-05", 1_200L, 5.0),
            row("charge", "2026-10-05", -1_200L, 5.0),
            row("old-spend", "2026-09-30", -800L, 2.0),
            row("old-saving", "2026-09-30", -800L, 2.0, account = "savings"),
            row("bonus", "2026-09-15", 15_000L, 1.0),
            row("receipt-a", null, -100L, 0.0),
            row("receipt-b", null, -100L, 0.0),
            row("receipt-c", null, -350L, 4.0),
            row("interest", "2026-11-01", 410L, 1.0, account = "savings"),
            row("groceries", "2026-11-01", -6_000L, 1.0),
        )

    private fun row(
        id: String,
        date: String?,
        amount: Long,
        sortOrder: Double,
        account: String = "checking",
        parent: Boolean = false,
        parentId: String? = null,
    ) = transaction(
        recordId = id,
        date = date,
        accountId = account,
        amountMinor = amount,
        bodyJson = body(id, amount, sortOrder, parent, parentId),
    )

    private fun body(
        id: String,
        amount: Long,
        sortOrder: Double,
        parent: Boolean = false,
        parentId: String? = null,
    ) = """{"id":"$id","amount":$amount,"sortOrder":$sortOrder""" +
        (if (parent) ""","isParent":true""" else "") +
        (parentId?.let { ""","parentId":"$it"""" } ?: "") + "}"

    private fun created(
        id: String,
        amount: Long,
        date: String,
    ) = createRequest(
        operationId = "add-$id",
        idempotencyKey = "key-add-$id",
        recordId = id,
        optimistic = """{"id":"$id","amount":$amount}""",
        amountMinor = amount,
    ).copy(optimisticProjection = LocalRecordProjection(date, "checking", "food", "market", amount, null))

    private val newestFirst =
        Comparator<BudgetRecordEntity> { a, b ->
            val byDate =
                when {
                    a.recordDate == b.recordDate -> 0
                    a.recordDate == null -> 1
                    b.recordDate == null -> -1
                    else -> b.recordDate.compareTo(a.recordDate)
                }
            if (byDate != 0) byDate else b.sortOrder.compareTo(a.sortOrder).takeIf { it != 0 } ?: a.recordId.compareTo(b.recordId)
        }

    private companion object {
        const val DAY = "2026-10-03"
        const val PLAN_DETAIL_COLUMN = 3
        const val SELECTION_PADDING = 900
        val PAYEE_NAMES =
            mapOf(
                "p-muller" to "Müller",
                "p-muller-caps" to "MÜLLER",
                "p-strasse" to "Straße",
                "p-strasse-caps" to "STRASSE",
                "p-istanbul" to "İstanbul",
                "p-istanbul-lower" to "istanbul",
                "p-cafe" to "Café",
                "p-cafe-plain" to "Cafe",
                "p-savings" to "Savings account",
            )
    }
}
