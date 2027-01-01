package app.tandemforactual.data.memory

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingSources
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.counting.countingBook
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.flow.CashFlowSource
import app.tandemforactual.data.flow.cashFlowSankey
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.FormulaBudgetReader
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.CustomReports
import app.tandemforactual.data.planning.ReportGrouping
import app.tandemforactual.data.planning.ReportRange
import app.tandemforactual.data.store.SummaryCurrencies
import app.tandemforactual.data.store.summaryCard
import app.tandemforactual.data.store.summaryCardMeta
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal const val PROBE_TRANSACTIONS = 51_000

private const val ACCOUNTS = 6
private const val CATEGORIES = 40
private const val PAYEES = 600
private const val DAYS = 2_190

private const val TODAY = "2026-12-24"
private val USD = CountingCurrency("USD", emptyList())
private val ALL_TIME = CountingWindow("2020-01-01", TODAY, soFar = true)

private fun day(index: Int): String {
    val date =
        java.time.LocalDate
            .of(2021, 1, 1)
            .plusDays((index % DAYS).toLong())
    return date.toString()
}

private fun category(index: Int) = if (index % 9 == 0) null else "c${index % CATEGORIES}"

private fun amount(index: Int) = if (index % 17 == 0) 250_000L + index else -(1_000L + index % 9_000)

private fun sources(): CountingSources {
    fun json(text: String) = Json.parseToJsonElement(text) as JsonObject
    return CountingSources(
        emptyList(),
        (0 until CATEGORIES).map { json("""{"id":"c$it","name":"Category $it","group_id":"g${it % 6}","is_income":${it == 0}}""") },
        (0 until 6).map { json("""{"id":"g$it","name":"Group $it","is_income":${it == 0}}""") },
        (0 until PAYEES).map { json("""{"id":"p$it","name":"Payee $it"}""") },
        (0 until ACCOUNTS).map { json("""{"id":"a$it","name":"Account $it","offbudget":${it == 5}}""") },
    )
}

private fun body(index: Int): String =
    """{"id":"t$index","account":"a${index % ACCOUNTS}","amount":${amount(index)},"date":"${day(index)}","payee":"p${index % PAYEES}",""" +
        """"category":${category(
            index,
        )?.let { "\"$it\"" }},"notes":"Imported note $index for the payee","cleared":true,"reconciled":false,""" +
        """"imported_payee":"PAYEE $index","sort_order":$index.0,"tombstone":0,"isParent":false,"isChild":false,"starting_balance_flag":false}"""

private fun rows(): List<SearchableBudgetTransaction> =
    (0 until PROBE_TRANSACTIONS).map { i ->
        SearchableBudgetTransaction(
            "t$i",
            day(i),
            "a${i % ACCOUNTS}",
            category(i),
            "p${i % PAYEES}",
            amount(i),
            "Imported note $i for the payee",
            true,
            false,
            null,
            null,
            false,
        )
    }

private fun measure(
    name: String,
    block: () -> Unit,
) {
    val runtime = Runtime.getRuntime()
    val start = System.nanoTime()
    block()
    val millis = (System.nanoTime() - start) / 1_000_000
    println("$name ${millis}ms heapUsed=${(runtime.totalMemory() - runtime.freeMemory()) / MEGABYTE}MB")
}

private const val MEGABYTE = 1024 * 1024

/** The pre-fix reading: every transaction as parsed JSON through a FormulaBudget. */
private fun jsonCashFlow() {
    val sources = sources()
    val bodies = (0 until PROBE_TRANSACTIONS).map { Json.parseToJsonElement(body(it)) as JsonObject }
    val budget = FormulaBudget(bodies, sources.categories, sources.groups, sources.payees, sources.accounts, emptyList(), TODAY)
    val counted = Counting.rows(budget.forCounting(emptyMap()), ALL_TIME, USD, CountingOptions())
    println(cashFlowSankey(sources, counted.rows, CashFlowSource.PAYEES, 8).links.size)
}

/** The dashboard cards' reading: each transaction parsed, kept as a compact row and dropped. */
private fun formulaBudget() {
    val sources = sources()
    val reader =
        with(sources) {
            FormulaBudgetReader(categories, groups, payees, accounts, emptyList(), emptyList(), TODAY, ActualRelease.newest)
        }
    repeat(PROBE_TRANSACTIONS) { reader.add(Json.parseToJsonElement(body(it)) as JsonObject, null) }
    val budget = reader.finish()
    val counted = Counting.rows(budget.forCounting(emptyMap()), ALL_TIME, USD, CountingOptions())
    println(cashFlowSankey(sources, counted.rows, CashFlowSource.PAYEES, 8).links.size + budget.transactions.size)
    defaultDashboard(budget)
}

private fun defaultDashboard(budget: FormulaBudget) {
    val currencies = SummaryCurrencies(USD, emptyMap())
    val year = (0 until PROBE_TRANSACTIONS).filter { day(it) >= "2026-01-01" && day(it) <= TODAY }.map { amount(it) }
    val income = year.filter { it > 0 }
    val spending = year.filter { it < 0 }

    fun card(
        type: String,
        sign: String,
    ): Double? {
        val meta = Json.parseToJsonElement("""{"timeFrame":{"mode":"yearToDate"},"conditions":[$sign],"content":"{\"type\":\"$type\"}"}""")
        return summaryCard(summaryCardMeta(meta as JsonObject), budget, currencies).value
    }
    check(card("sum", POSITIVE) == income.sum().toDouble())
    check(card("sum", NEGATIVE) == spending.sum().toDouble())
    check(kotlin.math.abs(card("avgPerTransact", NEGATIVE)!! - spending.sum().toDouble() / spending.size) < TOLERANCE)
    check(card("avgPerMonth", NEGATIVE) != null)
}

private const val TOLERANCE = 1e-6
private const val POSITIVE = """{"field":"amount","op":"gt","value":0}"""
private const val NEGATIVE = """{"field":"amount","op":"lt","value":0}"""

/** The shared rows every other report card counts from. */
private fun rowReports(only: String?) {
    val sources = sources()
    val book = countingBook(rows(), sources, emptyMap(), emptyMap())
    val counted = Counting.rows(book, ALL_TIME, USD, CountingOptions())
    if (only == null ||
        only == "moneyflow"
    ) {
        measure("moneyflow") { println(cashFlowSankey(sources, counted.rows, CashFlowSource.PAYEES, 8).links.size) }
    }
    if (only == null ||
        only == "spending"
    ) {
        measure("spending") { println(Counting.flows(book, ALL_TIME, USD, CountingOptions()).spendingMinor) }
    }
    if (only == null || only == "networth") measure("networth") { println(Counting.netWorth(book, TODAY, USD, CountingOptions()).netMinor) }
    if (only == null || only == "cashflow") {
        measure("cashflow") {
            (2021..2026).forEach { year ->
                (1..12).forEach { month ->
                    val id = "$year-${month.toString().padStart(2, '0')}"
                    println(Counting.flows(book, CountingWindow("$id-01", "$id-28", soFar = false), USD, CountingOptions()).spendingMinor)
                }
            }
        }
    }
    if (only == null || only == "custom") {
        measure("custom") {
            val rows = rows()
            listOf(
                CustomReport("r", "All", range = ReportRange.ALL_TIME),
                CustomReport("p", "By payee", range = ReportRange.ALL_TIME, grouping = ReportGrouping.PAYEE),
                CustomReport("g", "By group", range = ReportRange.ALL_TIME, grouping = ReportGrouping.CATEGORY_GROUP),
                CustomReport("i", "By month", range = ReportRange.ALL_TIME, grouping = ReportGrouping.INTERVAL),
            ).forEach { report -> println(CustomReports.run(report, rows, book, USD, TODAY, ActualRelease.ACTUAL_26_12).hashCode()) }
        }
    }
}

fun main(args: Array<String>) {
    val modes = mutableListOf<Pair<String, String?>>()
    args.forEach { arg -> if (arg in MODES) modes += arg to null else modes[modes.lastIndex] = modes.last().first to arg }
    modes.forEach { (mode, only) ->
        when (mode) {
            "json" -> jsonCashFlow()
            "formula" -> formulaBudget()
            else -> rowReports(only)
        }
    }
    println("done ${Runtime.getRuntime().maxMemory() / MEGABYTE}MB")
}

private val MODES = setOf("json", "formula", "rows")
