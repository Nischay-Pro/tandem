package app.tandemforactual.data.planning

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingJson
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.store.BudgetTag
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every grouping, interval and balance type of a generated budget run by the report code and by the report code as it
 * was before its entries were added up as they arrive, which must give the same result, rows and order included.
 */
class CustomReportsAgreeTest {
    private val groups =
        listOf(
            countingJson("""{"id":"housing","name":"Housing"}"""),
            countingJson("""{"id":"food","name":"Food"}"""),
            countingJson("""{"id":"fun","name":"Fun","hidden":true}"""),
            countingJson("""{"id":"health","name":"Health"}"""),
            countingJson("""{"id":"income","name":"Income","is_income":true}"""),
        )

    private val categoryGroups =
        mapOf(
            "rent" to "housing",
            "utilities" to "housing",
            "groceries" to "food",
            "dining" to "food",
            "games" to "fun",
            "gifts" to "food",
            "pharmacy" to "health",
            "gym" to "health",
            "salary" to "income",
            "starting" to "income",
        )

    private val categories =
        categoryGroups.map { (id, group) ->
            val hidden = if (id == "gifts") ""","hidden":true""" else ""
            val income = if (group == "income") ""","is_income":true""" else ""
            countingJson("""{"id":"$id","name":"${id.replaceFirstChar { it.uppercase() }}","group":"$group"$hidden$income}""")
        }

    private val payees =
        (1..PAYEES).map { countingJson("""{"id":"p$it","name":"Payee ${PAYEE_NAMES[it % PAYEE_NAMES.size]} $it"}""") } +
            listOf(
                countingJson("""{"id":"opening","name":"Starting Balance"}"""),
                countingJson("""{"id":"to-savings","name":"Savings","transfer_acct":"savings"}"""),
                countingJson("""{"id":"to-checking","name":"Checking","transfer_acct":"checking"}"""),
                countingJson("""{"id":"to-brokerage","name":"Brokerage","transfer_acct":"brokerage"}"""),
            )

    private val accounts =
        listOf("checking", "card", "savings", "euro", "yen").map { countingJson("""{"id":"$it","offbudget":false}""") } +
            countingJson("""{"id":"brokerage","offbudget":true}""")

    private val tags =
        listOf(
            BudgetTag("t1", "trip", null, null, false),
            BudgetTag("t2", "weekly", null, null, false),
            BudgetTag("t3", "gift", null, null, false),
        )

    private val budgets =
        ReportBudgets(
            budgeted =
                (1..MONTHS).associate { month ->
                    "2026-${month.toString().padStart(2, '0')}" to categoryGroups.keys.associateWith { (it.length * 1_000L + month * 100) }
                },
            groupOrder = listOf("income", "housing", "food", "health", "fun"),
            categoryOrder = categoryGroups.keys.sorted(),
        )

    private val currency = CountingCurrency("USD", listOf(ExchangeRate("EUR", "USD", "1.08", "2026-01-01")))
    private val rows = generated()
    private val sources = CountingSources(emptyList(), categories, groups, payees, accounts)
    private val book = countingBook(rows, sources, emptyMap(), mapOf("euro" to "EUR", "yen" to "JPY"))
    private val afterWaitingDeletes = book.copy(categories = book.categories - setOf("games", "pharmacy"), groupIds = book.groupIds - "fun")
    private val sunday = ReportExtras(tags, budgets, 0)
    private val monday = ReportExtras(tags, budgets, 1)

    private fun generated(): List<SearchableBudgetTransaction> {
        val random = Random(SEED)
        val accountIds = listOf("checking", "checking", "checking", "card", "card", "savings", "euro", "yen", "brokerage")
        val amounts = listOf(-1_500L, -2_500L, -4_000L, -1_500L, -999L, 12_000L, 250_000L)
        val spending = categoryGroups.filterValues { it != "income" }.keys.toList()
        var next = 0

        fun id() = "t${next++}"

        fun date() =
            if (random.nextInt(PERCENT) <
                UNDATED
            ) {
                null
            } else {
                "2026-%02d-%02d".format(1 + random.nextInt(MONTHS), 1 + random.nextInt(DAYS))
            }

        fun note() = listOf(null, null, "#trip", "#weekly shop", "#trip #gift", "plain note", "#unknown").random(random)

        fun row(
            account: String,
            category: String?,
            payee: String?,
            amount: Long,
            date: String?,
            parent: Boolean = false,
        ) = SearchableBudgetTransaction(id(), date, account, category, payee, amount, note(), null, null, null, null, null, parent)

        val made = mutableListOf<SearchableBudgetTransaction>()
        repeat(TRANSACTIONS) {
            val date = date()
            val account = accountIds.random(random)
            when (random.nextInt(PERCENT)) {
                in 0..3 -> {
                    val total = -(random.nextInt(2, 5) * 3_000L)
                    made += row(account, null, "p${1 + random.nextInt(PAYEES)}", total, date, parent = true)
                    val parts = random.nextInt(2, 4)
                    repeat(parts) { made += row(account, spending.random(random), "p${1 + random.nextInt(PAYEES)}", total / parts, date) }
                }

                in 4..9 -> {
                    val amount = amounts.random(random).let { -kotlin.math.abs(it) }
                    made += row(account, null, "to-savings", amount, date)
                    made += row("savings", null, "to-checking", -amount, date)
                }

                10 -> {
                    made += row(account, "starting", "opening", 500_000L, date)
                }

                11 -> {
                    made += row(account, spending.random(random), "p${1 + random.nextInt(PAYEES)}", 0L, date)
                }

                in 12..22 -> {
                    made += row(account, null, "p${1 + random.nextInt(PAYEES)}", amounts.random(random), date)
                }

                in 23..40 -> {
                    made += row(account, "salary", "p${1 + random.nextInt(PAYEES)}", 150_000L + random.nextInt(3) * 50_000L, date)
                }

                else -> {
                    made += row(account, spending.random(random), "p${1 + random.nextInt(PAYEES)}", amounts.random(random), date)
                }
            }
        }
        return made.sortedWith(compareByDescending<SearchableBudgetTransaction> { it.recordDate.orEmpty() }.thenBy { it.recordId })
    }

    private fun agree(
        report: CustomReport,
        extras: ReportExtras = sunday,
        on: CountingBook = book,
    ) {
        val expected = oldRun(report, rows, on, currency, TODAY, ActualRelease.ACTUAL_26_12, extras)
        val actual = CustomReports.run(report, rows, on, currency, TODAY, ActualRelease.ACTUAL_26_12, extras)
        assertEquals(expected, actual, "${report.grouping} ${report.interval} ${report.balanceType} ${report.options} ${report.sortBy}")
    }

    @Test
    fun theGeneratedBudgetHasWhatTheComparisonNeeds() {
        val result =
            CustomReports.run(
                CustomReport("r", "R", ReportRange.ALL_TIME),
                rows,
                book,
                currency,
                TODAY,
                ActualRelease.ACTUAL_26_12,
                sunday,
            )
        assertTrue(rows.size > TRANSACTIONS)
        assertTrue(rows.any { it.recordDate == null } && rows.any { it.isParent } && rows.any { it.payeeId == "to-savings" })
        assertTrue(result.unconverted.isNotEmpty() && result.rows.size > MIN_ROWS && result.rows.any { it.special != null })
    }

    @Test
    fun everyGroupingIntervalAndBalanceTypeGivesTheOldResult() {
        for (grouping in ReportGrouping.entries) {
            for (interval in ReportInterval.entries) {
                for (balance in ReportBalance.entries) {
                    agree(CustomReport("r", "R", ReportRange.ALL_TIME, grouping, balance, interval = interval))
                }
            }
        }
    }

    @Test
    fun optionsSortsAndWeekStartsGiveTheOldResult() {
        val changed = ReportOptions(false, true, true, false, false, true)
        val partly = ReportOptions(showEmpty = true, trimIntervals = true)
        for (grouping in ReportGrouping.entries) {
            for ((index, balance) in ReportBalance.entries.withIndex()) {
                for ((options, sort) in listOf(
                    changed to ReportSort.ASCENDING,
                    partly to ReportSort.NAME,
                    ReportOptions() to ReportSort.BUDGET,
                )) {
                    for (interval in listOf(ReportInterval.MONTHLY, ReportInterval.WEEKLY)) {
                        val report =
                            CustomReport(
                                "r",
                                "R",
                                ReportRange.ALL_TIME,
                                grouping,
                                balance,
                                interval = interval,
                                options = options,
                                sortBy = sort,
                            )
                        agree(
                            report,
                            if (interval ==
                                ReportInterval.WEEKLY
                            ) {
                                monday
                            } else {
                                sunday
                            },
                            if (index % 2 == 0) book else afterWaitingDeletes,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun filtersGiveTheOldResult() {
        for (grouping in ReportGrouping.entries) {
            for (any in listOf(false, true)) {
                for (balance in listOf(ReportBalance.PAYMENT, ReportBalance.NET)) {
                    val report =
                        CustomReport(
                            "r",
                            "R",
                            ReportRange.ALL_TIME,
                            grouping,
                            balance,
                            accountIds = listOf("checking", "euro"),
                            categoryIds = listOf("groceries", "rent"),
                            payeeIds = listOf("p1", "p2", "p3"),
                            matchAny = any,
                        )
                    agree(report)
                    agree(report, on = afterWaitingDeletes)
                }
            }
        }
    }

    private companion object {
        const val SEED = 20_261_224
        const val TRANSACTIONS = 1_400
        const val PAYEES = 24
        const val PERCENT = 100
        const val UNDATED = 4
        const val MONTHS = 12
        const val DAYS = 28
        const val MIN_ROWS = 5
        const val TODAY = "2026-12-20"
        val PAYEE_NAMES = listOf("Market", "Cafe", "Pharmacy", "Cinema", "Fuel", "Bakery", "Books", "Garage")
    }
}
