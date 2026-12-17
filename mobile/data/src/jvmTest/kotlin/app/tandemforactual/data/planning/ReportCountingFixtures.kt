package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.CountedRows
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.USD
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.counting.countingJson
import app.tandemforactual.data.counting.rowsOf
import app.tandemforactual.data.database.SearchableBudgetTransaction

private val REPORT_SOURCES =
    CountingSources(
        transactions = emptyList(),
        categories =
            listOf(
                countingJson("""{"id":"food"}"""),
                countingJson("""{"id":"rent"}"""),
                countingJson("""{"id":"a"}"""),
                countingJson("""{"id":"salary","is_income":1}"""),
            ),
        groups = emptyList(),
        payees =
            listOf(
                countingJson("""{"id":"to-savings","transfer_acct":"savings"}"""),
                countingJson("""{"id":"to-brokerage","transfer_acct":"brokerage"}"""),
            ),
        accounts =
            listOf(
                countingJson("""{"id":"checking"}"""),
                countingJson("""{"id":"card"}"""),
                countingJson("""{"id":"savings"}"""),
                countingJson("""{"id":"brokerage","offbudget":true}"""),
                countingJson("""{"id":"yen"}"""),
            ),
    )

/** How counting counts [rows] by id, as a custom report asks, with the "yen" account in yen and no rate for it. */
internal fun reportCounting(rows: List<SearchableBudgetTransaction>): (Set<String>) -> CountedRows {
    val book = countingBook(rows, REPORT_SOURCES, emptyMap(), mapOf("yen" to "JPY"))
    return { ids -> book.rowsOf(ids, USD, CountingOptions()) }
}
