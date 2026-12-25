package app.tandemforactual.data.store

import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.actual.normalisedText
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.FlowKind
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.SEARCH_TAG_MARK
import app.tandemforactual.data.database.foldedNotes
import app.tandemforactual.data.database.tagColumn
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class ActivitySearchTest : ActivitySearchFixtures() {
    @Test
    fun everySearchFindsTheRowsATestOfEachRowFindsInBothDirectionsAndPageSizes() =
        onBudget { repository ->
            val everything = listAll(repository)
            assertTrue(everything.size > 15)
            for ((name, spec) in specs()) {
                val expected = everything.filter { matches(it, spec) }.map { it.recordId }
                assertEquals(expected.size.toLong(), repository.countActivitySearch(BUDGET, spec, size = 4), "$name count")
                assertEquals(expected.size.toLong(), repository.countActivitySearch(BUDGET, spec), "$name count in one step")
                for (older in listOf(true, false)) {
                    val wanted = if (older) expected else expected.asReversed()
                    for ((page, size) in listOf(2 to 3, 5 to 1, 100 to ACTIVITY_SEARCH_STEP)) {
                        assertEquals(wanted, walk(repository, spec, older, page, size), "$name older=$older page=$page step=$size")
                    }
                }
            }
        }

    @Test
    fun aSearchIsEmptyWhenNothingMatchesAndRefusesAnEmptyPage() =
        onBudget { repository ->
            val none = ActivitySearchSpec(text = ActivitySearchText("zzzz"))
            val page = repository.searchActivityPage(BUDGET, none, older = true, wanted = 5, size = 2)
            assertEquals(emptyList(), page.rows)
            assertEquals(null, page.next)
            assertFailsWith<IllegalArgumentException> { repository.searchActivityPage(BUDGET, none, older = true, wanted = 0) }
            assertFailsWith<IllegalArgumentException> { repository.searchActivityPage(BUDGET, none, older = true, wanted = 1, size = 0) }
        }

    @Test
    fun aSearchReportsEachStepSoAScreenCanSaySearching() =
        onBudget { repository ->
            var steps = 0
            repository.searchActivityPage(BUDGET, ActivitySearchSpec(text = ActivitySearchText("zzzz")), true, 5, size = 3) { steps += 1 }
            assertTrue(steps > 1)
            var counted = -1L
            repository.countActivitySearch(BUDGET, ActivitySearchSpec(), size = 3) { counted = it }
            assertEquals(repository.countActivityRows(BUDGET, null), counted)
        }

    @Test
    fun theFoldedNotesDoNotDependOnTheLanguageOfTheDevice() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("istanbul trip", normalisedText("ISTANBUL Trip"))
            assertEquals("istanbul trip", foldedNotes("ISTANBUL Trip"))
            assertEquals("", foldedNotes("istanbul trip"))
            assertEquals("", foldedNotes(null))
            assertEquals("${SEARCH_TAG_MARK}Trip${SEARCH_TAG_MARK}Tax${SEARCH_TAG_MARK}", tagColumn("ISTANBUL #Trip #Tax"))
            assertEquals("", tagColumn("no tags"))
            assertEquals("", tagColumn(null))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun theSearchColumnsAreWrittenWithTheRowAndFilledAgainWhenTheirVersionChanges() =
        onBudget { repository ->
            val store = AppPreferencesStore(repository.database)
            val rows = listAll(repository)
            val cafe = rows.first { it.recordId == "cafe" }
            assertEquals("cafe du monde #treat", cafe.searchText)
            assertEquals("${SEARCH_TAG_MARK}Treat${SEARCH_TAG_MARK}", cafe.searchTags)
            assertEquals("", rows.first { it.recordId == "plain" }.searchText)

            repository.database.useWriterConnection { connection ->
                connection.usePrepared("UPDATE budget_records SET searchText = '', searchTags = ''") { it.step() }
            }
            store.remove(SEARCH_TEXT_VERSION_KEY)
            var reported = 0
            repository.ensureSearchTextCurrent(onProgress = { reported = it })
            assertTrue(reported > 0)
            val refilled = listAll(repository)
            assertEquals(rows.map { it.searchText to it.searchTags }, refilled.map { it.searchText to it.searchTags })
            reported = 0
            repository.ensureSearchTextCurrent(onProgress = { reported = it })
            assertEquals(0, reported)
        }

    @Test
    fun aStoppedFillingFinishesOnTheNextOpen() =
        onBudget { repository ->
            val before = listAll(repository).map { it.searchText to it.searchTags }
            repository.database.useWriterConnection { connection ->
                connection.usePrepared("UPDATE budget_records SET searchText = '', searchTags = ''") { it.step() }
            }
            AppPreferencesStore(repository.database).remove(SEARCH_TEXT_VERSION_KEY)
            assertFailsWith<CancellationException> {
                repository.ensureSearchTextCurrent(batchSize = 4) { throw CancellationException("stopped") }
            }
            assertFalse(AppPreferencesStore(repository.database).read().containsKey(SEARCH_TEXT_VERSION_KEY))
            var batches = 0
            repository.ensureSearchTextCurrent(batchSize = 4) { batches += 1 }
            assertTrue(batches > 1)
            assertEquals(before, listAll(repository).map { it.searchText to it.searchTags })
            assertTrue(AppPreferencesStore(repository.database).read().containsKey(SEARCH_TEXT_VERSION_KEY))
        }

    @Test
    fun aLocalEditIsFoundByItsNewTagAndTextAndNotByARemovedTag() =
        onBudget { repository ->
            repository.enqueueWrite(edit("plain", "Weekly SHOP with Dad #Weekend"))
            assertEquals(listOf("plain"), found(repository, tag = "Weekend"))
            assertEquals(listOf("plain"), found(repository, text = "with dad"))

            assertEquals(listOf("cafe", "bonus"), found(repository, tag = "Treat"))
            repository.enqueueWrite(edit("cafe", "Café du Monde", operationId = "op-2", key = "key-2"))
            assertEquals(listOf("bonus"), found(repository, tag = "Treat"))
        }

    @Test
    fun aLocalEditOfASplitLineIsFoundByItsNewTagAndText() =
        onBudget { repository ->
            val lines =
                """[{"id":"split/a","amount":-6000,"notes":"Café Half #Pending"},{"id":"split/b","amount":-3000,"category":"fun"}]"""
            repository.enqueueWrite(
                updateRequest(
                    recordId = "split",
                    optimistic = """{"id":"split","amount":-9000,"isParent":true,"subtransactions":$lines}""",
                    patch = """{"subtransactions":$lines}""",
                    baseSnapshot = """{"id":"split","amount":-9000,"isParent":true}""",
                    projection = LocalRecordProjection("2026-10-04", "checking", "food", "p-market", -9_000L, null),
                ),
            )
            assertEquals(listOf("split/a"), found(repository, tag = "Pending"))
            assertEquals(listOf("split/a"), found(repository, text = "CAFÉ HALF"))
            assertEquals(listOf("istanbul", "sept-two"), found(repository, tag = "Tax"))
        }

    @Test
    fun noCodeCopiesARecordWithNewNotesWithoutDerivingTheSearchColumns() {
        val sources = File("src/commonMain").walkTopDown().filter { it.extension == "kt" }
        val offenders = sources.filter { copiesNotes(it.readText()) }.map { it.name }.toList()
        assertEquals(emptyList(), offenders, "use withNotes so the search columns follow the notes")
    }

    private fun copiesNotes(source: String): Boolean {
        var from = source.indexOf("copy(")
        while (from >= 0) {
            var depth = 1
            var index = from + "copy(".length
            var topLevel = StringBuilder()
            while (depth > 0 && index < source.length) {
                when (val c = source[index]) {
                    '(', '[', '{' -> depth += 1
                    ')', ']', '}' -> depth -= 1
                    else -> if (depth == 1) topLevel.append(c)
                }
                index += 1
            }
            val copiesNotes = Regex("""(^|,)\s*notes\s*=""").containsMatchIn(topLevel)
            if (copiesNotes && !topLevel.contains("searchText =")) return true
            from = source.indexOf("copy(", from + 1)
        }
        return false
    }

    private suspend fun found(
        repository: LocalBudgetRepository,
        tag: String? = null,
        text: String? = null,
    ): List<String> {
        val spec = ActivitySearchSpec(text = text?.let { ActivitySearchText(normalisedText(it)) }, tag = tag)
        return repository.searchActivityPage(BUDGET, spec, older = true, wanted = 50).rows.map { it.recordId }
    }

    private fun edit(
        recordId: String,
        notes: String,
        operationId: String = "op-1",
        key: String = "key-1",
        baseRevision: String? = "revision-1",
    ) = updateRequest(
        operationId = operationId,
        idempotencyKey = key,
        recordId = recordId,
        baseRevision = baseRevision,
        baseSnapshot = """{"id":"$recordId"}""",
        patch = """{"notes":"$notes"}""",
        optimistic = """{"id":"$recordId","amount":-450,"notes":"$notes"}""",
        projection = LocalRecordProjection("2026-10-05", "checking", "food", "p-cafe", -450L, null),
    )

    @Test
    fun theFillingWalksEveryBudgetOfADatabaseInKeyOrderThroughTheIndex() =
        onBudget { repository ->
            repository.applySnapshot("budget-a", GENERATION, "c1", listOf(rowIn("budget-a", "a1", "Old #Tag")))
            repository.database.useWriterConnection { connection ->
                connection.usePrepared("UPDATE budget_records SET searchText = '', searchTags = ''") { it.step() }
            }
            AppPreferencesStore(repository.database).remove(SEARCH_TEXT_VERSION_KEY)
            repository.ensureSearchTextCurrent(batchSize = 3)
            assertEquals("old #tag", repository.findRecord("budget-a", "transaction", "a1")?.searchText)
            val plan =
                repository.database.useReaderConnection { connection ->
                    connection.usePrepared(
                        "EXPLAIN QUERY PLAN SELECT budgetId, recordId, notes, searchText, searchTags FROM budget_records " +
                            "WHERE budgetId = 'b' AND recordType = 'transaction' AND recordId > 'x' AND notes IS NOT NULL " +
                            "ORDER BY recordId LIMIT 3",
                    ) { rows ->
                        buildList {
                            while (rows.step()) add(rows.getText(PLAN_DETAIL_COLUMN))
                        }
                    }
                }
            assertTrue(plan.none { it.contains("TEMP B-TREE") }, plan.toString())
        }

    private fun rowIn(
        budgetId: String,
        id: String,
        notes: String,
    ) = transaction(recordId = id, bodyJson = """{"id":"$id","amount":-100,"notes":"$notes"}""").copy(budgetId = budgetId)

    @Test
    fun amountOrderReadsEachAmountGroupNewestFirstLikeTodaysSort() =
        onBudget { repository ->
            val rows = listAll(repository)
            for (largestFirst in listOf(true, false)) {
                val sign = if (largestFirst) -1 else 1
                val byAmount = compareBy<BudgetRecordEntity> { sign * abs(it.amountMinor ?: 0L) }
                val expected = rows.sortedWith(byAmount.thenByDescending { it.recordDate.orEmpty() }).map { it.recordId }
                val order = repository.amountScanOrder(BUDGET, largestFirst)
                assertEquals(expected, walkGroups(repository, order, 4), "largestFirst=$largestFirst")
                assertEquals(expected, walkGroups(repository, order, 100), "one page")
                val first = repository.searchActivityRows(BUDGET, ActivitySearchSpec(), order, 100)
                assertEquals(expected, first.rows.map { it.recordId }, "first page in the usual steps")
            }
        }

    @Test
    fun payeeOrderMergesPayeesWithEqualNamesAndKeepsTodaysTieOrder() =
        onBudget { repository ->
            val names = mapOf("p-cafe" to "Cafe du Monde", "p-market" to "whole foods", "p-other" to "Whole Foods")

            fun label(row: BudgetRecordEntity) = row.payeeId?.let { names[it] ?: "Deleted payee" } ?: "No payee"
            val byName = compareBy<BudgetRecordEntity, String>(String.CASE_INSENSITIVE_ORDER) { label(it) }
            val expected = listAll(repository).sortedWith(byName.thenByDescending { it.recordDate.orEmpty() }).map { it.recordId }
            assertEquals(expected, walkGroups(repository, payeeScanOrder(names, "No payee", "Deleted payee"), 3))
        }

    private suspend fun walkGroups(
        repository: LocalBudgetRepository,
        order: ActivityScanOrder,
        wanted: Int,
    ): List<String> {
        val found = mutableListOf<String>()
        var after: BudgetRecordEntity? = null
        do {
            val page = repository.searchActivityRows(BUDGET, ActivitySearchSpec(), order, wanted, after, size = 3)
            found += page.rows.map { it.recordId }
            after = page.next
        } while (after != null)
        return found
    }

    @Test
    fun twoCallsAtOnceShareOneFillingAndTheSecondFindsItDone() =
        onBudget { repository ->
            repository.database.useWriterConnection { connection ->
                connection.usePrepared("UPDATE budget_records SET searchText = '', searchTags = ''") { it.step() }
            }
            AppPreferencesStore(repository.database).remove(SEARCH_TEXT_VERSION_KEY)
            var first = 0
            var second = 0
            coroutineScope {
                launch { repository.ensureSearchTextCurrent(batchSize = 4) { first = it } }
                launch { repository.ensureSearchTextCurrent(batchSize = 4) { second = it } }
            }
            assertTrue((first > 0) != (second > 0))
        }

    private suspend fun walk(
        repository: LocalBudgetRepository,
        spec: ActivitySearchSpec,
        older: Boolean,
        wanted: Int,
        size: Int,
    ): List<String> {
        val found = mutableListOf<String>()
        var after: ActivityScanKey? = null
        do {
            val page = repository.searchActivityPage(BUDGET, spec, older, wanted, after, size)
            assertTrue(page.rows.size <= wanted)
            found += page.rows.map { it.recordId }
            after = page.next
        } while (after != null)
        return found
    }

    private fun matches(
        row: BudgetRecordEntity,
        spec: ActivitySearchSpec,
    ): Boolean {
        if (spec.impossible) return false
        val tags = row.notes?.let { tagsOf(it) }.orEmpty()
        if (spec.tag != null && spec.tag !in tags) return false
        val text = spec.text?.let { holds(row, it) } ?: true
        val dates = spec.dates?.let { inDates(row.recordDate.orEmpty(), it) }
        val query =
            when {
                dates == null -> text
                spec.explicitDate -> dates
                else -> dates || text
            }
        return query && spec.clauses.all { holds(row, it, tags) }
    }

    private fun tagsOf(notes: String): List<String> = extractTagsFromText(notes)

    private fun holds(
        row: BudgetRecordEntity,
        text: ActivitySearchText,
    ): Boolean {
        if (text.needle.isEmpty()) return true
        val date = row.recordDate.orEmpty()
        return row.payeeId in text.payeeIds || (text.payeeNone && row.payeeId == null) ||
            row.accountId in text.accountIds || row.categoryId in text.categoryIds || (text.categoryNone && row.categoryId == null) ||
            text.needle in normalisedText(row.notes.orEmpty()) || text.needle in date ||
            (text.amount != null && abs(row.amountMinor ?: 0L) == text.amount) || text.datePrefixes.any(date::startsWith)
    }

    private fun inDates(
        date: String,
        dates: ActivitySearchDates,
    ): Boolean =
        when {
            dates.monthOfYear != null -> date.drop(5).take(2).toIntOrNull() == dates.monthOfYear
            dates.monthDay != null -> date.drop(5).take(5) == dates.monthDay
            else -> (dates.start == null || date >= dates.start) && (dates.end == null || date <= dates.end)
        }

    private fun holds(
        row: BudgetRecordEntity,
        clause: ActivitySearchClause,
        tags: List<String>,
    ): Boolean =
        when (clause) {
            is ActivitySearchClause.Text -> holds(row, clause.text)
            is ActivitySearchClause.PayeeContains -> holds(row, clause)
            is ActivitySearchClause.NotesContain -> clause.needle in normalisedText(row.notes.orEmpty())
            is ActivitySearchClause.Tag -> clause.tag in tags
            is ActivitySearchClause.TagSet -> tags.containsAll(clause.included) && clause.excluded.none(tags::contains)
            is ActivitySearchClause.Ids -> holds(row, clause)
            is ActivitySearchClause.Dates -> inDates(row.recordDate.orEmpty(), clause.dates)
            is ActivitySearchClause.DatePrefix -> row.recordDate.orEmpty().startsWith(clause.prefix)
            is ActivitySearchClause.Amount -> holds(row, clause)
            is ActivitySearchClause.Status -> status(row, clause.column) == clause.value
            is ActivitySearchClause.Transfer -> (row.transfer == true) == clause.value
            ActivitySearchClause.Never -> false
        }

    private fun holds(
        row: BudgetRecordEntity,
        clause: ActivitySearchClause.PayeeContains,
    ): Boolean = clause.needle.isEmpty() || row.payeeId in clause.payeeIds || (clause.payeeNone && row.payeeId == null)

    private fun holds(
        row: BudgetRecordEntity,
        clause: ActivitySearchClause.Ids,
    ): Boolean {
        val value =
            when (clause.column) {
                ActivityIdColumn.PAYEE -> row.payeeId
                ActivityIdColumn.ACCOUNT -> row.accountId
                ActivityIdColumn.CATEGORY -> row.categoryId
                ActivityIdColumn.RECORD -> row.recordId
            }
        return if (clause.negate) value !in clause.ids else value in clause.ids || (clause.orNull && value == null)
    }

    private fun holds(
        row: BudgetRecordEntity,
        clause: ActivitySearchClause.Amount,
    ): Boolean {
        val amount = row.amountMinor ?: 0L
        val inDirection = if (clause.outflow) amount < 0 else amount > 0
        val bound =
            when (clause.bound) {
                ActivityAmountBound.IS -> abs(amount) == clause.minor
                ActivityAmountBound.AT_LEAST -> abs(amount) >= clause.minor
                ActivityAmountBound.AT_MOST -> abs(amount) <= clause.minor
            }
        return inDirection && bound
    }

    private fun status(
        row: BudgetRecordEntity,
        column: ActivityStatusColumn,
    ): Boolean? =
        when (column) {
            ActivityStatusColumn.CLEARED -> row.cleared
            ActivityStatusColumn.RECONCILED -> row.reconciled
            ActivityStatusColumn.APPROVED -> row.approved
            ActivityStatusColumn.MATCHED -> row.matched
        }

    private fun abs(value: Long) = kotlin.math.abs(value)

    @Test
    fun aCountedRuleKeepsTheRowsCountingSeesAsIncomeOrSpendingStepByStep() =
        onBudget { repository ->
            val sources =
                CountingSources(
                    transactions = emptyList(),
                    categories =
                        listOf(json("""{"id":"food","name":"Groceries"}"""), json("""{"id":"fun","name":"Salary","is_income":true}""")),
                    groups = emptyList(),
                    payees = emptyList(),
                    accounts = listOf(json("""{"id":"checking"}"""), json("""{"id":"savings","offbudget":true}""")),
                )
            val all = listAll(repository)

            fun counts(row: BudgetRecordEntity) = !row.isParent && row.accountId == "checking" && row.recordDate != null
            val spending = all.filter { counts(it) && it.categoryId == "food" }.map { it.recordId }
            val income = all.filter { counts(it) && it.categoryId == "fun" }.map { it.recordId }

            fun rule(kinds: Set<FlowKind>) = ActivitySearchSpec(counted = ActivityCountedRule(sources, CountingOptions(), kinds))

            suspend fun kept(kinds: Set<FlowKind>) =
                repository.searchActivityPage(BUDGET, rule(kinds), older = true, wanted = 50, size = 3).rows.map { it.recordId }
            assertEquals(spending.toSet(), kept(setOf(FlowKind.SPENDING)).toSet())
            assertEquals(income.toSet(), kept(setOf(FlowKind.INCOME, FlowKind.UNCATEGORIZED_IN)).toSet())
            assertEquals(emptyList(), kept(emptySet()))
            assertEquals(spending.size.toLong(), repository.countActivitySearch(BUDGET, rule(setOf(FlowKind.SPENDING))))
            assertTrue(spending.isNotEmpty() && income.isNotEmpty())
        }

    @Test
    fun theSearchFactsCollectEachNameOnceFromEveryTransactionIncludingSplits() =
        onBudget { repository ->
            val rows = listAll(repository)
            val facts = repository.readSearchFacts(BUDGET, setOf("p-market"), setOf("savings"), setOf("cafe"))
            assertEquals(rows.map { it.accountId }.toSet(), facts.accountIds)
            assertEquals(rows.map { it.payeeId }.toSet(), facts.payeeIds)
            assertEquals(rows.map { it.recordDate.orEmpty().take(MONTH_ID_LENGTH) }.toSet(), facts.months)
            assertEquals(rows.flatMap { extractTagsFromText(it.notes.orEmpty()) }.toSet(), facts.tags)
            val shown = rows.map { ActivityCategoryUse(it.categoryId, it.accountId == "savings", it.isParent) }
            assertEquals(shown.toSet() + ActivityCategoryUse("food", false, true), facts.categoryUses)
            assertTrue(facts.hasCleared && facts.hasReconciled && facts.hasApproved && facts.hasMatched)
            assertTrue(facts.hasTransfer && facts.hasReceipt)
            assertFalse(repository.readSearchFacts(BUDGET, emptySet(), emptySet(), emptySet()).hasReceipt)
        }

    private companion object {
        const val MONTH_ID_LENGTH = 7
    }
}
