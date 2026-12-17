package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.planning.ExchangeRate
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class CrossoverCardsTest {
    private val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    @Test
    fun withNoSettingsTheCardCoversEveryFullMonthAndProjectsFromTheSavingsOwnGrowth() {
        val card = crossoverCard(crossoverCardMeta(null), budget(), usd)
        val history = card.points.take(HISTORY.size)
        assertEquals(listOf("2025-10", "2025-11", "2025-12", "2026-01", "2026-02"), history.map { it.month })
        assertEquals(EXPENSES, history.map { it.expenses })
        assertEquals(BALANCES, history.map { it.nestEgg })
        assertEquals(listOf(6_500L, 6_300L, 4_800L, 4_583L, 4_750L), history.map { it.investmentIncome })
        assertTrue(history.none { it.projected || it.adjustedExpenses != null })
        assertEquals(CrossoverPoint("2026-03", 4_392, 52_500, 1_317_528, 52_500, true), card.points[HISTORY.size])
        assertEquals(HISTORY.size + 600, card.points.size)
        assertNull(card.crossoverMonth)
        assertNull(card.yearsToRetire)
        assertTrue(card.missingRates.isEmpty())
    }

    @Test
    fun anEstimatedReturnAndContributionsReachTheCrossover() {
        val card = crossoverCard(meta("""{"estimatedReturn":0.07,"expectedContribution":50000}"""), budget(), usd)
        assertEquals("2039-01", card.crossoverMonth)
        assertEquals(12.75, card.yearsToRetire)
        assertEquals(160, card.points.size)
        assertEquals(CrossoverPoint("2039-01", 52_774, 52_500, 15_832_079, 52_500, true), card.points.last())
        val adjusted =
            crossoverCard(
                meta(
                    """{"projectionType":"mean","estimatedReturn":0.05,"expectedContribution":100000,"expenseAdjustmentFactor":1.5,"safeWithdrawalRate":0.05}""",
                ),
                budget(),
                usd,
            )
        assertEquals("2049-01", adjusted.crossoverMonth)
        assertEquals(22.75, adjusted.yearsToRetire)
        assertEquals(CrossoverPoint("2026-03", 6_380, 153_000, 1_531_213, 229_500, true), adjusted.points[HISTORY.size])
    }

    @Test
    fun eachProjectionTypePicksItsFlatExpenses() {
        fun firstProjected(type: String) = crossoverCard(meta("""{"projectionType":"$type"}"""), budget(), usd)
        assertEquals(55_000L, firstProjected("median").points[HISTORY.size].expenses)
        assertEquals(153_000L, firstProjected("mean").points[HISTORY.size].expenses)
        val unknown = firstProjected("guess")
        assertEquals(0L, unknown.points.last().expenses)
        assertEquals("2026-03", unknown.crossoverMonth)
        assertEquals(0.0, unknown.yearsToRetire)
        assertEquals(0.0, flatExpense(CrossoverProjection.MEDIAN, emptyList()))
        assertEquals(52_500.0, flatExpense(CrossoverProjection.HAMPEL, EXPENSES.map(Long::toDouble)))
    }

    @Test
    fun pickedCategoriesAndAccountsAreAllThatCount() {
        val picked =
            crossoverCard(
                meta("""{"expenseCategoryIds":["fun","rent"],"showHiddenCategories":true,"incomeAccountIds":["save"]}"""),
                budget(),
                usd,
            )
        assertEquals(listOf(0L, 0L, 50_000L, 10_000L, 0L), picked.points.take(HISTORY.size).map { it.expenses })
        assertEquals(
            listOf(1_000_000L, 1_000_000L, 1_100_000L, 1_100_000L, 1_200_000L),
            picked.points.take(HISTORY.size).map { it.nestEgg },
        )
        val hidden = crossoverCard(meta("""{"expenseCategoryIds":["fun"]}"""), budget(), usd)
        assertTrue(hidden.points.take(HISTORY.size).all { it.expenses == 0L })
        val noAccounts = crossoverCard(meta("""{"incomeAccountIds":[]}"""), budget(), usd)
        assertEquals(CrossoverCardData(emptyList(), null, null, emptySet()), noAccounts)
    }

    @Test
    fun timeFramesAreClampedToTheRecordedMonthsBeforeThisOne() {
        fun months(frame: String) = crossoverMonths(meta("""{"timeFrame":$frame}""").timeFrame, budget())
        assertEquals(listOf("2025-11", "2025-12", "2026-01"), months("""{"start":"2025-11","end":"2026-01","mode":"static"}"""))
        assertEquals(HISTORY, months("""{"start":"2020-01","end":"2030-01","mode":"static"}"""))
        assertEquals(listOf("2026-01", "2026-02"), months("""{"start":"2025-12","end":"2026-01","mode":"sliding-window"}"""))
        assertEquals(listOf("2025-10", "2025-11", "2025-12"), months("""{"mode":"lastYear"}"""))
        assertEquals(listOf("2026-02"), months("""{"start":"2026-02","end":"2025-11","mode":"static"}"""))
        assertEquals(HISTORY, months("""{"start":"2025-12","end":"2026-01","mode":"full"}"""))
        assertEquals(listOf("2026-02"), crossoverMonths(JsonObject(emptyMap()), budget(emptyList())))
        val onlyThisMonth = budget(listOf("""{"id":"n","account":"chk","amount":-1,"date":"2026-03-02"}"""))
        assertNull(crossoverMonths(JsonObject(emptyMap()), onlyThisMonth))
        assertTrue(crossoverCard(crossoverCardMeta(null), onlyThisMonth, usd).points.isEmpty())
    }

    @Test
    fun otherCurrenciesAreConvertedOrLeftOutByTheCountingModule() {
        val rates = listOf(ExchangeRate("EUR", "USD", "2", "2025-01-01"))
        val currencies = SummaryCurrencies(CountingCurrency("USD", rates), mapOf("euro" to "EUR", "pound" to "GBP"))
        val rows =
            listOf(
                """{"id":"e1","account":"euro","amount":10000,"date":"2026-01-05","category":"salary"}""",
                """{"id":"e2","account":"euro","amount":-1000,"date":"2026-01-06","category":"food"}""",
                """{"id":"g1","account":"pound","amount":-4000,"date":"2026-01-07","category":"food"}""",
            )
        val frame = """{"incomeAccountIds":["euro","pound"],"timeFrame":{"start":"2026-01","end":"2026-01","mode":"static"}}"""
        val card = crossoverCard(meta(frame), budget(rows), currencies)
        val january = card.points.first()
        assertEquals(2_000L to 18_000L, january.expenses to january.nestEgg)
        assertEquals(setOf("GBP"), card.missingRates)
    }

    @Test
    fun theSavingsGrowthStartsFromTheFirstMonthWithABalance() {
        assertNull(historicalReturn(listOf(100L)))
        assertEquals(2.0.pow(0.5) - 1.0, historicalReturn(listOf(0L, 100L, 200L)))
        assertEquals(0.0, historicalReturn(listOf(-5L, 10L)))
        assertEquals(0.0, historicalReturn(listOf(0L, 0L)))
        val past =
            crossoverProjection(
                crossoverCardMeta(null),
                CrossoverHistory(listOf("2020-01"), listOf(1_000L), listOf(1_200_000L)),
                "2026-03-20",
            )
        assertEquals(CrossoverPoint("2020-02", 4_000, 1_000, 1_200_000, 1_000, true), past.points.last())
        assertEquals("2020-02", past.crossoverMonth)
        assertEquals(0.0, past.yearsToRetire)
    }

    @Test
    fun savedSettingsAreReadWithActualsDefaults() {
        val defaults = crossoverCardMeta(null)
        assertEquals(0.04, defaults.safeWithdrawalRate)
        assertEquals(1.0, defaults.expenseAdjustmentFactor)
        assertEquals(CrossoverProjection.HAMPEL, defaults.projection)
        assertNull(defaults.expenseCategoryIds)
        assertNull(defaults.incomeAccountIds)
        assertNull(defaults.estimatedReturn)
        assertEquals(false, defaults.showHiddenCategories)
        val saved =
            meta("""{"estimatedReturn":null,"safeWithdrawalRate":"0.05","expenseCategoryIds":["a",1,{}],"projectionType":"median"}""")
        assertNull(saved.estimatedReturn)
        assertEquals(0.04, saved.safeWithdrawalRate)
        assertEquals(listOf("a", "1"), saved.expenseCategoryIds)
        assertEquals(CrossoverProjection.MEDIAN, saved.projection)
    }

    private fun meta(text: String) = crossoverCardMeta(Json.parseToJsonElement(text) as JsonObject)

    private fun budget(rows: List<String> = TRANSACTIONS) =
        FormulaBudget(
            rows.map(::json),
            CATEGORIES.map(::json),
            emptyList(),
            emptyList(),
            ACCOUNTS.map(::json),
            emptyList(),
            today = "2026-03-20",
        )

    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    private companion object {
        val HISTORY = listOf("2025-10", "2025-11", "2025-12", "2026-01", "2026-02")
        val EXPENSES = listOf(50_000L, 60_000L, 550_000L, 55_000L, 50_000L)
        val BALANCES = listOf(1_950_000L, 1_890_000L, 1_440_000L, 1_375_000L, 1_425_000L)
        val ACCOUNTS = listOf("""{"id":"chk"}""", """{"id":"save"}""", """{"id":"euro"}""", """{"id":"pound"}""")
        val CATEGORIES =
            listOf(
                """{"id":"food"}""",
                """{"id":"rent"}""",
                """{"id":"fun","hidden":true}""",
                """{"id":"salary","is_income":true}""",
            )
        val TRANSACTIONS =
            listOf(
                """{"id":"s1","account":"chk","amount":1000000,"date":"2025-10-01","category":"salary"}""",
                """{"id":"f1","account":"chk","amount":-50000,"date":"2025-10-02","category":"food"}""",
                """{"id":"f2","account":"chk","amount":-60000,"date":"2025-11-03","category":"food"}""",
                """{"id":"r1","account":"chk","amount":-50000,"date":"2025-12-03","category":"rent"}""",
                """{"id":"f3","account":"chk","amount":-500000,"date":"2025-12-20","category":"food"}""",
                """{"id":"f4","account":"chk","amount":-55000,"date":"2026-01-03","category":"food"}""",
                """{"id":"h1","account":"chk","amount":-10000,"date":"2026-01-04","category":"fun"}""",
                """{"id":"f5","account":"chk","amount":-52000,"date":"2026-02-03","category":"food"}""",
                """{"id":"f6","account":"chk","amount":2000,"date":"2026-02-10","category":"food"}""",
                """{"id":"f7","account":"chk","amount":-99999,"date":"2026-03-05","category":"food"}""",
                """{"id":"v1","account":"save","amount":1000000,"date":"2025-10-05"}""",
                """{"id":"v2","account":"save","amount":100000,"date":"2025-12-10"}""",
                """{"id":"v3","account":"save","amount":100000,"date":"2026-02-01"}""",
                """{"id":"p1","account":"chk","amount":-1,"date":"2026-01-08","category":"food","isParent":true}""",
            )
    }
}
