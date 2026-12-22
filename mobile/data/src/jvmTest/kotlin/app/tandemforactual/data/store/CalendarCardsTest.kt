package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.planning.ExchangeRate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class CalendarCardsTest {
    private val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    @Test
    fun withNoTimeFrameTheCardShowsThisMonthDayByDay() {
        val card = calendarCard(dashboardReportMeta(null), budget(), usd)
        assertEquals("2026-03" to "2026-03", card.startMonth to card.endMonth)
        val march = card.months!!.single()
        assertEquals("2026-03", march.month)
        assertEquals(31, march.days.size)
        assertEquals("2026-03-01", march.days.first().date)
        assertEquals(120_000L to 35_000L, march.income to march.expenses)
        val payday = march.days.single { it.date == "2026-03-15" }
        assertEquals(120_000L to 0L, payday.income to payday.expenses)
        assertEquals(1.0, payday.incomeShare)
        assertEquals(0.0, payday.expenseShare)
        val rent = march.days.single { it.date == "2026-03-02" }
        assertEquals(30_000L, rent.expenses)
        assertEquals(30_000.0 / 35_000, rent.expenseShare)
        assertEquals(5_000L, march.days.single { it.date == "2026-03-25" }.expenses)
        assertTrue(card.missingRates.isEmpty())
    }

    @Test
    fun filtersAndRangesPickTheMonthsAndTransactions() {
        val meta =
            meta(
                """{"timeFrame":{"start":"2026-01","end":"2026-02","mode":"static"},
                "conditions":[{"field":"category","op":"is","value":"food"}]}""",
            )
        val months = calendarCard(meta, budget(), usd).months!!
        assertEquals(listOf("2026-01", "2026-02"), months.map { it.month })
        assertEquals(listOf(10_000L, 20_000L), months.map { it.expenses })
        assertEquals(28, months[1].days.size)
        val quiet = months[0].days.first()
        assertEquals(0.0 to 0.0, quiet.incomeShare to quiet.expenseShare)
    }

    @Test
    fun unsupportedFiltersAndBackwardRangesShowNoMonths() {
        assertNull(calendarCard(meta("""{"conditions":[{"field":"payee_name","op":"is","value":"x"}]}"""), budget(), usd).months)
        assertNull(calendarCard(meta("""{"conditions":[{"field":"account_group","op":"is","value":"g"}]}"""), budget(), usd).months)
        assertNull(calendarCard(meta("""{"conditions":[{"field":"payee","op":"soundsLike","value":"x"}]}"""), budget(), usd).months)
        val backward = meta("""{"timeFrame":{"start":"2026-05","end":"2026-02","mode":"static"}}""")
        assertTrue(calendarCard(backward, budget(), usd).months!!.isEmpty())
    }

    @Test
    fun amountsInOtherCurrenciesAreConvertedOrLeftOutByTheCountingModule() {
        val rates = listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01"))
        val currencies = SummaryCurrencies(CountingCurrency("USD", rates), mapOf("euro" to "EUR", "pound" to "GBP"))
        val rows =
            listOf(
                """{"id":"e1","account":"euro","amount":-1000,"date":"2026-03-03"}""",
                """{"id":"g1","account":"pound","amount":-4000,"date":"2026-03-03"}""",
            )
        val card = calendarCard(dashboardReportMeta(null), budget(rows), currencies)
        val march = card.months!!.single()
        val day = march.days.single { it.date == "2026-03-03" }
        assertEquals(2_000L, day.expenses)
        assertEquals(setOf("GBP"), card.missingRates)
    }

    private fun meta(text: String) = dashboardReportMeta(Json.parseToJsonElement(text) as JsonObject)

    private fun budget(extra: List<String> = emptyList()) =
        FormulaBudget(
            (TRANSACTIONS + extra).map { Json.parseToJsonElement(it) as JsonObject },
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            emptyList(),
            today = "2026-03-20",
        )

    private companion object {
        val TRANSACTIONS =
            listOf(
                """{"id":"t1","account":"main","amount":-10000,"date":"2026-01-10","category":"food"}""",
                """{"id":"t2","account":"main","amount":-20000,"date":"2026-02-05","category":"food"}""",
                """{"id":"t3","account":"main","amount":-30000,"date":"2026-03-02","category":"rent"}""",
                """{"id":"t4","account":"main","amount":100000,"date":"2026-03-15","category":"salary"}""",
                """{"id":"t5","account":"main","amount":20000,"date":"2026-03-15","category":"bonus"}""",
                """{"id":"t6","account":"main","amount":-5000,"date":"2026-03-25","category":"food"}""",
                """{"id":"t7","account":"main","amount":-999,"date":"2026-03-05","category":"food","isParent":true}""",
            )
    }
}
