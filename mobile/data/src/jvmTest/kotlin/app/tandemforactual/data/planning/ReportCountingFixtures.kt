package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingJson
import app.tandemforactual.data.database.SearchableBudgetTransaction

/*
 * A budget run through Actual's own custom report code (26.11 and 26.12) for the figures CustomReportsTest expects: a
 * hidden category and group, on- and off-budget transfers, starting balances, refunds, a split, a payment with no
 * payee, a zero row and one dated later this month.
 */
private val REPORT_GROUPS =
    listOf(
        countingJson("""{"id":"bills","name":"Bills","hidden":false,"is_income":false}"""),
        countingJson("""{"id":"fun","name":"Fun","hidden":true,"is_income":false}"""),
        countingJson("""{"id":"income","name":"Income","hidden":false,"is_income":true}"""),
    )

private val REPORT_CATEGORIES =
    listOf(
        countingJson("""{"id":"food","name":"Food","group":"bills"}"""),
        countingJson("""{"id":"rent","name":"Rent","group":"bills"}"""),
        countingJson("""{"id":"gifts","name":"Gifts","group":"bills","hidden":true}"""),
        countingJson("""{"id":"games","name":"Games","group":"fun"}"""),
        countingJson("""{"id":"salary","name":"Salary","group":"income","is_income":true}"""),
        countingJson("""{"id":"starting","name":"Starting Balances","group":"income","is_income":true}"""),
    )

private val REPORT_PAYEES =
    listOf(
        countingJson("""{"id":"market","name":"Market"}"""),
        countingJson("""{"id":"cafe","name":"Cafe"}"""),
        countingJson("""{"id":"landlord","name":"Landlord"}"""),
        countingJson("""{"id":"employer","name":"Employer"}"""),
        countingJson("""{"id":"friend","name":"Friend"}"""),
        countingJson("""{"id":"opening","name":"Starting Balance"}"""),
        countingJson("""{"id":"to-savings","name":"Savings","transfer_acct":"savings"}"""),
        countingJson("""{"id":"to-checking","name":"Checking","transfer_acct":"checking"}"""),
        countingJson("""{"id":"to-brokerage","name":"Brokerage","transfer_acct":"brokerage"}"""),
    )

private val REPORT_ACCOUNTS =
    listOf(
        countingJson("""{"id":"checking","offbudget":false}"""),
        countingJson("""{"id":"card","offbudget":false}"""),
        countingJson("""{"id":"savings","offbudget":false}"""),
        countingJson("""{"id":"brokerage","offbudget":true}"""),
    )

internal val REPORT_TRANSACTIONS =
    listOf(
        reportRow("s1", "2026-06-01", "checking", "starting", "opening", 500000),
        reportRow("s2", "2026-06-01", "brokerage", null, "opening", 900000),
        reportRow("a", "2026-11-02", "checking", "food", "market", -10000),
        reportRow("b", "2026-11-03", "card", "food", "cafe", -5000),
        reportRow("c", "2026-10-15", "checking", "rent", "landlord", -200000),
        reportRow("d", "2026-10-20", "checking", "food", "market", 2000),
        reportRow("e", "2026-11-01", "checking", "salary", "employer", 300000),
        reportRow("f", "2026-11-04", "checking", null, "friend", 4000),
        reportRow("g", "2026-11-05", "card", null, null, -7000),
        reportRow("h1", "2026-11-06", "checking", null, "to-savings", -50000),
        reportRow("h2", "2026-11-06", "savings", null, "to-checking", 50000),
        reportRow("i1", "2026-12-01", "checking", "rent", "to-brokerage", -25000),
        reportRow("i2", "2026-12-01", "brokerage", null, "to-checking", 25000),
        reportRow("j1", "2026-12-02", "checking", null, "to-brokerage", -15000),
        reportRow("j2", "2026-12-02", "brokerage", null, "to-checking", 15000),
        reportRow("k", "2026-12-03", "brokerage", "food", "market", -3000),
        reportRow("l", "2026-12-04", "checking", "gifts", "friend", -6000),
        reportRow("m", "2026-12-05", "checking", "games", "market", -4500),
        reportRow("n", "2026-12-06", "checking", "food", "market", 0),
        reportRow("p", "2026-12-07", "checking", null, "market", -9000, parent = true),
        reportRow("p1", "2026-12-07", "checking", "food", "market", -6000),
        reportRow("p2", "2026-12-07", "checking", "games", "market", -3000),
        reportRow("q", "2026-12-25", "card", "food", "cafe", -1200),
        reportRow("r", "2026-05-20", "checking", "food", "market", -999),
        reportRow("t", "2026-09-09", "card", "food", "cafe", 1500),
        reportRow("u", "2026-09-10", "card", "food", "cafe", -800),
    )

internal fun reportRow(
    id: String,
    date: String?,
    account: String?,
    category: String?,
    payee: String?,
    amount: Long?,
    parent: Boolean = false,
) = SearchableBudgetTransaction(id, date, account, category, payee, amount, null, null, null, null, null, null, parent)

/** [rows] read with the fixture budget's records, with [currencies] by account and the rest in the budget's currency. */
internal fun reportBook(
    rows: List<SearchableBudgetTransaction> = REPORT_TRANSACTIONS,
    currencies: Map<String, String> = emptyMap(),
): CountingBook =
    countingBook(
        rows,
        CountingSources(emptyList(), REPORT_CATEGORIES, REPORT_GROUPS, REPORT_PAYEES, REPORT_ACCOUNTS),
        emptyMap(),
        currencies,
    )
