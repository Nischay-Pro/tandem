package app.tandemforactual.data.store

import app.tandemforactual.data.database.BudgetRecordEntity
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The budget, rows and searches the search tests share. */
abstract class ActivitySearchFixtures : LocalBudgetRepositoryFixtures() {
    protected suspend fun listAll(repository: LocalBudgetRepository): List<BudgetRecordEntity> {
        val all = mutableListOf<BudgetRecordEntity>()
        while (true) {
            val page = repository.findActivityWindow(BUDGET, ActivityWindowOrder.NEWEST_FIRST, 5, all.lastOrNull())
            if (page.isEmpty()) return all
            all += page
        }
    }

    protected fun specs(): List<Pair<String, ActivitySearchSpec>> = textSpecs() + statusSpecs()

    private fun textSpecs(): List<Pair<String, ActivitySearchSpec>> =
        listOf(
            "no filter" to ActivitySearchSpec(),
            "accented text finds unaccented needle" to ActivitySearchSpec(text = ActivitySearchText("cafe")),
            "upper case notes" to ActivitySearchSpec(text = ActivitySearchText("istanbul")),
            "payee ids" to ActivitySearchSpec(text = ActivitySearchText("market", payeeIds = setOf("p-market"))),
            "no payee label" to ActivitySearchSpec(text = ActivitySearchText("payee", payeeNone = true)),
            "account and category names" to
                ActivitySearchSpec(text = ActivitySearchText("sav", accountIds = setOf("savings"), categoryIds = setOf("fun"))),
            "uncategorized label" to ActivitySearchSpec(text = ActivitySearchText("none", categoryNone = true)),
            "amount" to ActivitySearchSpec(text = ActivitySearchText("12.00", amount = 1_200L)),
            "date prefix" to ActivitySearchSpec(text = ActivitySearchText("2026-10-03", datePrefixes = listOf("2026-10-03"))),
            "needle inside the date" to ActivitySearchSpec(text = ActivitySearchText("10-0")),
            "tag" to ActivitySearchSpec(tag = "Treat"),
            "tag is case sensitive" to ActivitySearchSpec(tag = "treat"),
            "explicit date" to ActivitySearchSpec(dates = ActivitySearchDates("2026-10-02", "2026-10-04"), explicitDate = true),
            "date or text" to
                ActivitySearchSpec(text = ActivitySearchText("cafe"), dates = ActivitySearchDates("2026-10-05", "2026-10-05")),
            "date or text on another date" to
                ActivitySearchSpec(text = ActivitySearchText("cafe"), dates = ActivitySearchDates("2026-10-03", "2026-10-03")),
            "explicit date with a text and a clause with a bind" to
                ActivitySearchSpec(
                    text = ActivitySearchText("cafe", payeeIds = setOf("p-cafe")),
                    dates = ActivitySearchDates("2026-10-05", "2026-10-05"),
                    explicitDate = true,
                    clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.ACCOUNT, setOf("checking"))),
                ),
            "text with a payee id and an account id" to
                ActivitySearchSpec(text = ActivitySearchText("sav", payeeIds = setOf("p-market"), accountIds = setOf("savings"))),
            "open ended range" to ActivitySearchSpec(dates = ActivitySearchDates(end = "2026-10-01"), explicitDate = true),
            "month of year" to ActivitySearchSpec(dates = ActivitySearchDates(monthOfYear = 9), explicitDate = true),
            "month and day" to ActivitySearchSpec(dates = ActivitySearchDates(monthDay = "10-03"), explicitDate = true),
            "unbounded dates" to ActivitySearchSpec(dates = ActivitySearchDates(), explicitDate = true),
            "impossible" to ActivitySearchSpec(impossible = true),
            "clause text" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Text(ActivitySearchText("rent", payeeIds = setOf("p-landlord"))))),
            "empty needle clause" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Text(ActivitySearchText("")))),
            "payee contains" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.PayeeContains("mark", setOf("p-market"), payeeNone = true))),
            "payee contains nothing" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.PayeeContains("zz", emptySet(), false))),
            "payee contains empty" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.PayeeContains("", emptySet(), false))),
            "notes contain" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.NotesContain("cafe"))),
            "notes contain empty" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.NotesContain(""))),
            "tag clause" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Tag("Trip"))),
            "tag set" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.TagSet(listOf("Trip"), listOf("Tax")))),
            "tag set empty" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.TagSet(emptyList(), emptyList()))),
            "ids in" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.ACCOUNT, setOf("savings")))),
            "ids in with null" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, setOf("fun"), orNull = true))),
            "ids in nothing" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.PAYEE, emptySet()))),
            "ids not in" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.CATEGORY, setOf("fun"), negate = true))),
            "ids not in nothing" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.PAYEE, emptySet(), negate = true))),
            "records" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Ids(ActivityIdColumn.RECORD, setOf("cafe", "plain", "gone")))),
            "dates clause" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Dates(ActivitySearchDates("2026-10-01", "2026-10-31")))),
            "date prefix clause" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.DatePrefix("2026-09"))),
        )

    private fun statusSpecs(): List<Pair<String, ActivitySearchSpec>> =
        listOf(
            "outflow at least" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Amount(true, ActivityAmountBound.AT_LEAST, 1_000L))),
            "inflow is" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Amount(false, ActivityAmountBound.IS, 1_200L))),
            "outflow at most" to
                ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Amount(true, ActivityAmountBound.AT_MOST, 1_200L))),
            "cleared" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Status(ActivityStatusColumn.CLEARED, true))),
            "not reconciled" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Status(ActivityStatusColumn.RECONCILED, false))),
            "approved" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Status(ActivityStatusColumn.APPROVED, true))),
            "matched" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Status(ActivityStatusColumn.MATCHED, true))),
            "transfer" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Transfer(true))),
            "not transfer" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Transfer(false))),
            "never" to ActivitySearchSpec(clauses = listOf(ActivitySearchClause.Never)),
            "everything together" to
                ActivitySearchSpec(
                    text = ActivitySearchText("cafe", payeeIds = setOf("p-cafe")),
                    tag = "Treat",
                    clauses =
                        listOf(
                            ActivitySearchClause.Ids(ActivityIdColumn.ACCOUNT, setOf("checking")),
                            ActivitySearchClause.Status(ActivityStatusColumn.CLEARED, true),
                        ),
                ),
        )

    protected fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    protected fun onBudget(block: suspend (LocalBudgetRepository) -> Unit) = onRows(rows(), block)

    protected fun onRows(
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

    protected fun rows() =
        listOf(
            row("cafe", "2026-10-05", -450L, 5.0, payee = "p-cafe", notes = "Café du Monde #Treat", cleared = true),
            row("cafe-two", "2026-10-05", -450L, 5.0, payee = "p-cafe", notes = "CAFE again"),
            row("istanbul", "2026-10-03", -25_000L, 2.0, notes = "ISTANBUL trip #Trip #Tax"),
            row("trip", "2026-10-03", -12_000L, 2.0, notes = "ISTANBUL hotel #Trip", reconciled = true),
            row("plain", "2026-10-02", -1_200L, 1.0, payee = "p-market", notes = "weekly shop"),
            row("refund", "2026-10-02", 1_200L, 1.0, payee = "p-market", approved = true),
            row("rent", "2026-10-01", -90_000L, 0.0, payee = "p-landlord", account = "savings", category = "fun"),
            row("transfer", "2026-10-01", -10_000L, 3.0, account = "savings", category = null, transfer = true),
            row("sept", "2026-09-30", -800L, 4.0, payee = null, category = null, matched = true),
            row("sept-two", "2026-09-30", -800L, 4.0, payee = null, notes = "#Tax receipt"),
            row("bonus", "2026-09-15", 15_000L, 1.0, notes = "Bonus café #Treat", cleared = true),
            row("gift", "2026-08-12", -3_000L, 1.0, payee = "p-market", category = "fun"),
            row("old", "2025-10-03", -500L, 1.0, payee = "p-cafe"),
            row("receipt-a", null, -100L, 0.0, notes = "unsorted"),
            row("receipt-b", null, -100L, 0.0, payee = "p-cafe"),
            row("receipt-c", null, -350L, 4.0, notes = "Café #Trip"),
            row("split", "2026-10-04", -9_000L, 6.0, parent = true, payee = "p-market"),
            row("split/a", "2026-10-04", -6_000L, 6.0, parentId = "split", notes = "Café half"),
            row("split/b", "2026-10-04", -3_000L, 5.0, parentId = "split", category = "fun"),
        )

    protected fun row(
        id: String,
        date: String?,
        amount: Long,
        sortOrder: Double,
        payee: String? = "p-other",
        account: String = "checking",
        category: String? = "food",
        notes: String? = null,
        parent: Boolean = false,
        parentId: String? = null,
        cleared: Boolean? = null,
        reconciled: Boolean? = null,
        approved: Boolean? = null,
        matched: Boolean? = null,
        transfer: Boolean = false,
    ): RemoteBudgetRecord {
        val fields =
            listOfNotNull(
                """"id":"$id"""",
                """"amount":$amount""",
                """"sortOrder":$sortOrder""",
                notes?.let { """"notes":"$it"""" },
                if (parent) """"isParent":true""" else null,
                parentId?.let { """"parentId":"$it"""" },
                cleared?.let { """"cleared":$it""" },
                reconciled?.let { """"reconciled":$it""" },
                approved?.let { """"approved":$it""" },
                matched?.let { """"matched":$it""" },
                if (transfer) """"transfer_id":"other"""" else null,
            )
        return transaction(
            recordId = id,
            date = date,
            accountId = account,
            categoryId = category,
            payeeId = payee,
            amountMinor = amount,
            bodyJson = "{" + fields.joinToString(",") + "}",
        )
    }

    protected companion object {
        const val PLAN_DETAIL_COLUMN = 3
    }
}
