package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.database.BudgetRecordEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Splits, shown labels, queued category moves and the order-free read, each asked of a database. */
class ActivitySearchLabelsTest : LocalBudgetRepositoryFixtures() {
    private val labels =
        ActivitySearchLabels(
            payees = setOf("p-cafe", "p-market"),
            accounts = setOf("checking", "savings"),
            categories = setOf("food", "fun"),
            offBudgetAccounts = setOf("savings"),
            transferPayees = setOf("p-market"),
            categoryRemap = mapOf("food" to "fun"),
        )

    @Test
    fun aSplitIsFoundByItselfOnlyWhenItHasPartsAndNoneOfThemIsFound() =
        onRows(splitRows()) { repository ->
            val market = ActivitySearchText("market", payeeIds = setOf("p-market"))
            val partsOnly = ActivitySearchSpec(text = market)
            val parentsToo = partsOnly.copy(splits = ActivitySplits.PARENTS_TOO)
            val everything = ActivitySearchSpec(splits = ActivitySplits.PARENTS_TOO)

            assertEquals(listOf("t1", "p1/a"), repository.ids(partsOnly))
            assertEquals(listOf("t1", "p1/a", "p2"), repository.ids(parentsToo))
            assertEquals(listOf("t1", "p1/a"), repository.ids(parentsToo.copy(partsOnly = true)))
            assertEquals(listOf("t1", "p1/a", "p1/b", "p2/a", "p2/b"), repository.ids(everything))
            assertEquals(3L, repository.countActivitySearch(BUDGET, parentsToo, size = 2))
            assertBindsMatch(parentsToo.copy(labels = labels))
        }

    @Test
    fun aQueuedCategoryMoveIsReadAsTheCategoryTheRowShows() =
        onRows(labelRows()) { repository ->
            val moved = setOf("fun")
            assertEquals(listOf("a1", "a2", "a5"), repository.ids(withLabels(ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, moved))))
            val text = ActivitySearchText("x", categoryIds = moved)
            assertEquals(listOf("a1", "a2", "a5"), repository.ids(ActivitySearchSpec(text = text, labels = labels)))
            val notThere = ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, moved, negate = true)
            assertEquals(listOf("a3", "a4", "a6"), repository.ids(withLabels(notThere)))
        }

    @Test
    fun aRowPointingAtSomethingTheBudgetNoLongerHoldsShowsTheDeletedName() =
        onRows(labelRows()) { repository ->
            val none = emptySet<String>()
            val category = ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, none, orDeleted = true)
            val account = ActivitySearchClause.Ids(ActivityIdColumn.ACCOUNT, none, orDeleted = true)
            val payee = ActivitySearchClause.Ids(ActivityIdColumn.PAYEE, none, orDeleted = true)
            assertEquals(listOf("a4"), repository.ids(withLabels(category)))
            assertEquals(listOf("a5"), repository.ids(withLabels(account)))
            assertEquals(listOf("a4"), repository.ids(withLabels(payee)))
            val text = ActivitySearchText("x", payeeDeleted = true, accountDeleted = true, categoryDeleted = true)
            assertEquals(listOf("a4", "a5"), repository.ids(ActivitySearchSpec(text = text, labels = labels)))
            val named = ActivitySearchClause.PayeeContains("caf", none, payeeNone = false, payeeDeleted = true)
            assertEquals(listOf("a4"), repository.ids(withLabels(named)))
        }

    @Test
    fun uncategorizedAndTransferRowsFollowTheOffBudgetAccountsAndTheTransferPayees() =
        onRows(labelRows()) { repository ->
            val uncategorized = ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, emptySet(), orUncategorized = true)
            assertEquals(listOf("a3", "a6"), repository.ids(withLabels(uncategorized)))
            val label = ActivitySearchText("uncategorized", categoryNone = true)
            assertEquals(listOf("a6"), repository.ids(ActivitySearchSpec(text = label, labels = labels)))
            assertEquals(listOf("a2", "a3"), repository.ids(withLabels(ActivitySearchClause.Transfer(true))))
            assertEquals(listOf("a1", "a4", "a5", "a6"), repository.ids(withLabels(ActivitySearchClause.Transfer(false))))
        }

    @Test
    fun everyStatementOfTheseSearchesAsksForExactlyTheValuesItBinds() {
        val none = emptySet<String>()
        listOf(
            ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, setOf("fun"), orNull = true, orDeleted = true, orUncategorized = true),
            ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, setOf("fun"), negate = true),
            ActivitySearchClause.Ids(ActivityIdColumn.ACCOUNT, none, orDeleted = true),
            ActivitySearchClause.Transfer(false),
        ).forEach { assertBindsMatch(withLabels(it)) }
    }

    @Test
    fun aSearchWithoutAnOrderReadsByDateInEitherDirectionAndAskedForNoGroup() =
        onRows(labelRows()) { repository ->
            val newest = ActivityScanOrder(key = "date")
            val oldest = ActivityScanOrder(key = "date", older = false)
            val everything = listOf("a1", "a2", "a3", "a4", "a5", "a6")
            assertEquals(everything, walk(repository, newest))
            assertEquals(everything.asReversed(), walk(repository, oldest))
            val row = repository.searchActivityPage(BUDGET, ActivitySearchSpec(), older = true, wanted = 1).rows.single()
            assertEquals(0, newest.groupOf(row))
            assertEquals(null, newest.group(0))
        }

    @Test
    fun aCountedRuleThatNeedsACategoryKeepsTheRowsWithOneAndTheOnesCountingWantsOneFor() =
        onRows(labelRows()) { repository ->
            val sources =
                CountingSources(
                    transactions = emptyList(),
                    categories =
                        listOf(
                            json("""{"id":"food","name":"Groceries"}"""),
                            json("""{"id":"fun","name":"Salary","is_income":true}"""),
                        ),
                    groups = emptyList(),
                    payees = emptyList(),
                    accounts = listOf(json("""{"id":"checking"}"""), json("""{"id":"savings","offbudget":true}""")),
                )
            val rule = ActivityCountedRule(sources, CountingOptions(), kinds = null, uncategorizedNeedCategory = true)
            val kept = repository.ids(ActivitySearchSpec(counted = rule))
            assertTrue(kept.containsAll(listOf("a1", "a2", "a4", "a5")), kept.toString())
            assertEquals(emptySet(), rule.admits(emptyList()))
        }

    private suspend fun walk(
        repository: LocalBudgetRepository,
        order: ActivityScanOrder,
    ): List<String> {
        val found = mutableListOf<String>()
        var after: BudgetRecordEntity? = null
        do {
            val page = repository.searchActivityRows(BUDGET, ActivitySearchSpec(), order, 2, after, size = 2)
            found += page.rows.map { it.recordId }
            after = page.next
        } while (after != null)
        return found
    }

    private fun withLabels(clause: ActivitySearchClause) = ActivitySearchSpec(clauses = listOf(clause), labels = labels)

    private fun assertBindsMatch(spec: ActivitySearchSpec) {
        val statement = stepStatement(BUDGET, spec, older = true, key = ActivityScanKey("2026-10-02", 3.0, "x"), size = 4)
        assertEquals(statement.sql.count { it == '?' }, statement.parts.binds.size, statement.sql)
    }

    private suspend fun LocalBudgetRepository.ids(spec: ActivitySearchSpec): List<String> =
        searchActivityPage(BUDGET, spec, older = true, wanted = 50).rows.map { it.recordId }

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private fun onRows(
        rows: List<RemoteBudgetRecord>,
        block: suspend (LocalBudgetRepository) -> Unit,
    ) = runBlocking {
        val database = newDatabase()
        try {
            val repository = LocalBudgetRepository(database) { 100L }
            repository.applySnapshot(BUDGET, GENERATION, "c1", rows)
            block(repository)
        } finally {
            database.close()
        }
    }

    private fun splitRows() =
        listOf(
            row("t1", "2026-10-06", "p-market", -2_300L),
            row("p1", "2026-10-04", "p-market", -9_000L, ""","isParent":true"""),
            row("p1/a", "2026-10-04", "p-market", -6_000L, ""","parentId":"p1""""),
            row("p1/b", "2026-10-04", "p-other", -3_000L, ""","parentId":"p1""""),
            row("p2", "2026-10-03", "p-market", -7_000L, ""","isParent":true"""),
            row("p2/a", "2026-10-03", "p-other", -4_000L, ""","parentId":"p2""""),
            row("p2/b", "2026-10-03", "p-other", -3_000L, ""","parentId":"p2""""),
            row("p3", "2026-10-02", "p-market", -5_000L, ""","isParent":true"""),
        )

    private fun labelRows() =
        listOf(
            row("a1", "2026-10-05", "p-cafe", -450L, category = "food"),
            row("a2", "2026-10-04", "p-market", -1_200L, category = "fun"),
            row("a3", "2026-10-03", "p-market", -10_000L, account = "savings", category = null),
            row("a4", "2026-10-02", "former-landlord", -500L, category = "retired-category"),
            row("a5", "2026-10-01", null, -300L, account = "old-credit-card", category = "food"),
            row("a6", "2026-09-30", "p-cafe", -250L, category = null),
        )

    private fun row(
        id: String,
        date: String,
        payee: String?,
        amount: Long,
        extra: String = "",
        account: String = "checking",
        category: String? = "food",
    ) = transaction(
        recordId = id,
        date = date,
        accountId = account,
        categoryId = category,
        payeeId = payee,
        amountMinor = amount,
        bodyJson = """{"id":"$id","amount":$amount$extra}""",
    )
}
