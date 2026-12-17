package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountingBook
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingJson
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.store.BudgetTag
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * The report fixture budget with Actual's sort order on its groups, categories and accounts, two more categories, tags
 * in notes and a budget for each month, run through Actual's own custom report code for the [ReportCase] tables.
 */

private val OPTION_GROUPS =
    listOf(
        countingJson("""{"id":"bills","name":"Bills","hidden":false,"is_income":false,"sort_order":2000}"""),
        countingJson("""{"id":"fun","name":"Fun","hidden":true,"is_income":false,"sort_order":1000}"""),
        countingJson("""{"id":"income","name":"Income","hidden":false,"is_income":true,"sort_order":500}"""),
        countingJson("""{"id":"extra","name":"Extra","hidden":false,"is_income":false,"sort_order":1500}"""),
    )

private val OPTION_CATEGORIES =
    listOf(
        countingJson("""{"id":"food","name":"Food","group":"bills","sort_order":3000}"""),
        countingJson("""{"id":"rent","name":"Rent","group":"bills","sort_order":1000}"""),
        countingJson("""{"id":"gifts","name":"Gifts","group":"bills","hidden":true,"sort_order":2000}"""),
        countingJson("""{"id":"games","name":"Games","group":"fun","sort_order":1000}"""),
        countingJson("""{"id":"salary","name":"Salary","group":"income","is_income":true,"sort_order":1000}"""),
        countingJson("""{"id":"starting","name":"Starting Balances","group":"income","is_income":true,"sort_order":2000}"""),
        countingJson("""{"id":"misc","name":"Misc","group":"extra","sort_order":1000}"""),
        countingJson("""{"id":"travel","name":"travel","group":"extra","sort_order":2000}"""),
    )

private val OPTION_PAYEES =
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

private val OPTION_ACCOUNTS =
    listOf(
        countingJson("""{"id":"checking","name":"Checking","offbudget":false,"sort_order":3000}"""),
        countingJson("""{"id":"card","name":"Card","offbudget":false,"sort_order":1000}"""),
        countingJson("""{"id":"savings","name":"Savings","offbudget":false,"sort_order":2000}"""),
        countingJson("""{"id":"brokerage","name":"Brokerage","offbudget":true,"sort_order":500}"""),
    )

internal val OPTION_TRANSACTIONS =
    listOf(
        optionRow("s1", "2026-06-01", "checking", "starting", "opening", 500000),
        optionRow("s2", "2026-06-01", "brokerage", null, "opening", 900000),
        optionRow("a", "2026-11-02", "checking", "food", "market", -10000, "#Weekly shop"),
        optionRow("b", "2026-11-03", "card", "food", "cafe", -5000, "coffee #trip"),
        optionRow("c", "2026-10-15", "checking", "rent", "landlord", -200000, "rent #old"),
        optionRow("d", "2026-10-20", "checking", "food", "market", 2000),
        optionRow("e", "2026-11-01", "checking", "salary", "employer", 300000, "pay #trip #Weekly"),
        optionRow("f", "2026-11-04", "checking", null, "friend", 4000),
        optionRow("g", "2026-11-05", "card", null, null, -7000),
        optionRow("h1", "2026-11-06", "checking", null, "to-savings", -50000),
        optionRow("h2", "2026-11-06", "savings", null, "to-checking", 50000),
        optionRow("i1", "2026-12-01", "checking", "rent", "to-brokerage", -25000),
        optionRow("i2", "2026-12-01", "brokerage", null, "to-checking", 25000),
        optionRow("j1", "2026-12-02", "checking", null, "to-brokerage", -15000),
        optionRow("j2", "2026-12-02", "brokerage", null, "to-checking", 15000),
        optionRow("k", "2026-12-03", "brokerage", "food", "market", -3000, "#food10 #food9"),
        optionRow("l", "2026-12-04", "checking", "gifts", "friend", -6000),
        optionRow("m", "2026-12-05", "checking", "games", "market", -4500, "#food9"),
        optionRow("n", "2026-12-06", "checking", "food", "market", 0),
        optionRow("p", "2026-12-07", "checking", null, "market", -9000, parent = true),
        optionRow("p1", "2026-12-07", "checking", "food", "market", -6000, "#trip"),
        optionRow("p2", "2026-12-07", "checking", "games", "market", -3000, "#weekly lower"),
        optionRow("q", "2026-12-25", "card", "food", "cafe", -1200, "#trip#Weekly"),
        optionRow("r", "2026-05-20", "checking", "food", "market", -999),
        optionRow("t", "2026-09-09", "card", "food", "cafe", 1500, "#Weekly"),
        optionRow("u", "2026-09-10", "card", "food", "cafe", -800, "##trip"),
        optionRow("w1", "2026-12-14", "card", "misc", "cafe", -2500, "#trip"),
        optionRow("w2", "2026-12-13", "checking", "travel", "market", -2500),
        optionRow("w3", "2026-12-08", "checking", "misc", "friend", 2500),
        optionRow("w4", "2026-11-30", "card", "rent", "landlord", -7300),
        optionRow("w5", "2025-12-20", "checking", "food", "market", -4100),
        optionRow("w6", "2025-12-16", "checking", "salary", "employer", 90000),
        optionRow("w7", "2027-01-03", "checking", "food", "market", -1100),
    )

private fun optionRow(
    id: String,
    date: String,
    account: String,
    category: String?,
    payee: String?,
    amount: Long,
    notes: String? = null,
    parent: Boolean = false,
) = SearchableBudgetTransaction(id, date, account, category, payee, amount, notes, null, null, null, null, null, parent)

internal val OPTION_TAGS =
    listOf(
        BudgetTag("t1", "trip", null, null, false),
        BudgetTag("t2", "Weekly", null, null, false),
        BudgetTag("t3", "food10", null, null, false),
        BudgetTag("t4", "food9", null, null, false),
        BudgetTag("t5", "old", null, null, true),
    )

private val OPTION_LAYOUT =
    listOf(
        "fun" to listOf("games"),
        "extra" to listOf("misc", "travel"),
        "bills" to listOf("rent", "gifts", "food"),
        "income" to listOf("salary", "starting"),
    )

private val OPTION_BUDGETED =
    mapOf(
        "2025-11" to
            mapOf(
                "food" to 21100L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to -1000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2025-12" to
            mapOf(
                "food" to 21200L,
                "rent" to 0L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-01" to
            mapOf(
                "food" to 20100L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 0L,
                "travel" to 2500L,
            ),
        "2026-02" to
            mapOf("food" to 20200L, "rent" to 0L, "gifts" to 5000L, "games" to 3000L, "salary" to 400000L, "misc" to 0L, "travel" to 2500L),
        "2026-03" to
            mapOf(
                "food" to 20300L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 0L,
                "travel" to 2500L,
            ),
        "2026-04" to
            mapOf("food" to 20400L, "rent" to 0L, "gifts" to 5000L, "games" to 3000L, "salary" to 400000L, "misc" to 0L, "travel" to 2500L),
        "2026-05" to
            mapOf(
                "food" to 20500L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 0L,
                "travel" to 2500L,
            ),
        "2026-06" to
            mapOf(
                "food" to 20600L,
                "rent" to 0L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-07" to
            mapOf(
                "food" to 20700L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-08" to
            mapOf(
                "food" to 20800L,
                "rent" to 0L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-09" to
            mapOf(
                "food" to 20900L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-10" to
            mapOf(
                "food" to 21000L,
                "rent" to 0L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-11" to
            mapOf(
                "food" to 21100L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to -1000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2026-12" to
            mapOf(
                "food" to 21200L,
                "rent" to 0L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 1500L,
                "travel" to 2500L,
            ),
        "2027-01" to
            mapOf(
                "food" to 20100L,
                "rent" to 200000L,
                "gifts" to 5000L,
                "games" to 3000L,
                "salary" to 400000L,
                "misc" to 0L,
                "travel" to 2500L,
            ),
    )

/** Each month's stored body, as a synced budget keeps it; travel keeps its amount as "assigned". */
internal val OPTION_MONTHS =
    OPTION_BUDGETED.map { (month, budgeted) ->
        month to
            buildJsonObject {
                put(
                    "categoryGroups",
                    buildJsonArray {
                        OPTION_LAYOUT.forEach { (group, categories) ->
                            add(
                                buildJsonObject {
                                    put("id", group)
                                    put(
                                        "categories",
                                        buildJsonArray {
                                            categories.forEach { category ->
                                                add(
                                                    buildJsonObject {
                                                        put("id", category)
                                                        put(
                                                            if (category ==
                                                                "travel"
                                                            ) {
                                                                "assigned"
                                                            } else {
                                                                "budgeted"
                                                            },
                                                            JsonPrimitive(budgeted[category]),
                                                        )
                                                    },
                                                )
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            }
    }

internal fun optionSources() = CountingSources(emptyList(), OPTION_CATEGORIES, OPTION_GROUPS, OPTION_PAYEES, OPTION_ACCOUNTS)

internal fun optionBook(): CountingBook = countingBook(OPTION_TRANSACTIONS, optionSources(), emptyMap(), emptyMap())
