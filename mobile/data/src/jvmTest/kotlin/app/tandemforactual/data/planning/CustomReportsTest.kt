package app.tandemforactual.data.planning

import app.tandemforactual.data.counting.UncategorizedOutflow
import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class CustomReportsTest {
    private fun tx(
        id: String,
        date: String?,
        amount: Long?,
        category: String?,
        payee: String? = "shop",
        account: String? = "checking",
        parent: Boolean = false,
    ) = SearchableBudgetTransaction(id, date, account, category, payee, amount, null, null, null, null, null, null, parent)

    private val today = "2026-11-21"

    @Test
    fun resolvesEachRange() {
        fun dates(
            range: ReportRange,
            start: String? = null,
            end: String? = null,
        ) = CustomReport("r", "R", range, startDate = start, endDate = end).dates(today)
        assertEquals("2026-11-01" to today, dates(ReportRange.THIS_MONTH))
        assertEquals("2026-10-01" to "2026-10-31", dates(ReportRange.LAST_MONTH))
        assertEquals("2026-09-01" to today, dates(ReportRange.LAST_3_MONTHS))
        assertEquals("2026-06-01" to today, dates(ReportRange.LAST_6_MONTHS))
        assertEquals("2025-12-01" to today, dates(ReportRange.LAST_12_MONTHS))
        assertEquals("2026-01-01" to today, dates(ReportRange.YEAR_TO_DATE))
        assertEquals("2025-01-01" to "2025-12-31", dates(ReportRange.LAST_YEAR))
        assertEquals("2026-02-01" to "2026-03-01", dates(ReportRange.CUSTOM, "2026-03-01", "2026-02-01"))
        assertEquals("2026-02-01" to today, dates(ReportRange.CUSTOM, "2026-02-01"))
        assertEquals(today to today, dates(ReportRange.CUSTOM))
    }

    private val transactions =
        listOf(
            tx("a", "2026-11-02", -1_000, "food", "market"),
            tx("b", "2026-11-03", -500, "food", "cafe"),
            tx("c", "2026-10-15", -2_000, "rent", "landlord"),
            tx("d", "2026-10-20", 200, "food", "market"),
            tx("e", "2026-11-01", 300_000, "salary", "employer"),
            tx("f", "2026-11-04", 4_000, null, "friend"),
            tx("g", "2026-11-05", -700, null, null, "card"),
            tx("h", "2026-11-05", -900, "food", "to-savings"),
            tx("i", "2026-11-05", -900, "food", parent = true),
            tx("j", "2026-11-05", null, "food"),
            tx("k", null, -10, "food"),
            tx("l", "2026-08-01", -50, "food"),
            tx("m", "2026-11-06", -100, "food"),
            tx("n", "2026-11-07", -300, "food", account = "brokerage"),
            tx("o", "2026-11-08", -1_000, "food", account = "yen"),
            tx("p", "2026-11-09", -2_500, "rent", "to-brokerage"),
        )
    private val counted = reportCounting(transactions)

    private fun run(report: CustomReport) = CustomReports.run(report, transactions, counted, today)

    @Test
    fun spendingFollowsTheBudgetSheet() {
        val spending = run(CustomReport("r", "Spending"))
        assertEquals("2026-09-01", spending.from)
        assertEquals(listOf(ReportRow("rent", 4_500, 2), ReportRow("food", 1_400, 4)), spending.rows)
        assertEquals(listOf("2026-09" to 0L, "2026-10" to 1_800L, "2026-11" to 4_100L), spending.months)
        assertEquals(5_900, spending.totalMinor)
        assertEquals(6, spending.count)
        assertEquals(UncategorizedOutflow(1, 700), spending.uncategorized)
        assertEquals(mapOf("JPY" to -1_000L), spending.unconverted)
    }

    @Test
    fun incomeIsIncomeCategoriesAndUncategorizedDeposits() {
        val earned = run(CustomReport("r", "Income", flow = ReportFlow.INCOME, grouping = ReportGrouping.PAYEE))
        assertEquals(listOf(ReportRow("employer", 300_000, 1), ReportRow("friend", 4_000, 1)), earned.rows)
        assertEquals(UncategorizedOutflow(0, 0), earned.uncategorized)
    }

    @Test
    fun netLeavesOutUncategorizedPayments() {
        val net = run(CustomReport("r", "Net", ReportRange.THIS_MONTH, ReportGrouping.ACCOUNT, ReportFlow.NET))
        assertEquals(listOf(ReportRow("checking", 299_900, 6)), net.rows)
        assertEquals(UncategorizedOutflow(1, 700), net.uncategorized)
    }

    @Test
    fun filtersByAccountCategoryAndPayee() {
        val filtered =
            run(
                CustomReport(
                    "r",
                    "Market",
                    ReportRange.LAST_12_MONTHS,
                    accountIds = listOf("checking"),
                    categoryIds = listOf("food"),
                    payeeIds = listOf("market", "cafe"),
                ),
            )
        assertEquals(listOf(ReportRow("food", 1_300, 3)), filtered.rows)
        assertEquals(12, filtered.months.size)
        assertEquals(emptyMap(), filtered.unconverted)
    }

    @Test
    fun keepsReportsAsJson() {
        val report =
            CustomReport(
                "r1",
                "Trips",
                ReportRange.CUSTOM,
                ReportGrouping.PAYEE,
                ReportFlow.NET,
                "2026-01-01",
                "2026-03-31",
                listOf("a"),
                listOf("c"),
                listOf("p"),
                ReportInterval.YEARLY,
            )
        assertEquals(report, CustomReport.fromJson("r1", report.toJson()))
        val odd =
            Json
                .parseToJsonElement(
                    """{"range":"NOPE","grouping":"NOPE","flow":"NOPE","interval":"NOPE","accountIds":[1,{}]}""",
                ).jsonObject
        assertEquals(CustomReport("r2", "", accountIds = listOf("1")), CustomReport.fromJson("r2", odd))
    }
}
