package app.tandemforactual.data.store

import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.planning.ExchangeRate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SummaryCardsTest {
    private val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    @Test
    fun missingOrUnreadableContentIsASumAndOtherShapesAreUnknown() {
        val empty = summaryCardMeta(null)
        assertEquals(SummaryKind.SUM, empty.kind)
        assertEquals(JsonObject(emptyMap()), empty.timeFrame)
        assertTrue(empty.conditions.isEmpty())
        assertNull(empty.conditionsOp)
        assertTrue(empty.divisorConditions.isEmpty())
        assertNull(empty.divisorConditionsOp)
        assertFalse(empty.divisorAllTime)
        assertEquals(SummaryKind.SUM, meta("{}", "").kind)
        assertEquals(SummaryKind.SUM, meta("{}", "{not json").kind)
        assertNull(meta("{}", "5").kind)
        assertNull(meta("{}", """{"type":"median"}""").kind)
        assertEquals(SummaryKind.AVERAGE_PER_TRANSACTION, meta("{}", """{"type":"avgPerTransact","fontSize":20}""").kind)
    }

    @Test
    fun savedFiltersAndThePercentageDivisorAreRead() {
        val meta =
            meta(
                """{"timeFrame":{"start":"2026-01","end":"2026-02","mode":"static"},"conditionsOp":"or",
                "conditions":[{"field":"category","op":"is","value":"food"},{"field":"payee","op":"is","customName":"saved"}]}""",
                """{"type":"percentage","divisorConditionsOp":"or","divisorAllTimeDateRange":true,
                "divisorConditions":[{"field":"amount","op":"lt","value":0},{"field":"notes","customName":"x"}]}""",
            )
        assertEquals(SummaryKind.PERCENTAGE, meta.kind)
        assertEquals(1, meta.conditions.size)
        assertEquals("or", meta.conditionsOp)
        assertEquals(1, meta.divisorConditions.size)
        assertEquals("or", meta.divisorConditionsOp)
        assertTrue(meta.divisorAllTime)
        assertEquals("static", (meta.timeFrame["mode"] as? JsonPrimitive)?.content)
    }

    @Test
    fun onlyAStaticNumberSizeIsFixed() {
        fun size(meta: String) = summaryCardMeta(Json.parseToJsonElement(meta) as JsonObject).staticFontSize

        assertEquals(48.0, size("""{"fontSizeMode":"static","staticFontSize":48}"""))
        assertEquals(32.0, size("""{"fontSizeMode":"static"}"""))
        assertEquals(0.5, size("""{"fontSizeMode":"static","staticFontSize":0.5}"""))
        assertEquals(1e9, size("""{"fontSizeMode":"static","staticFontSize":1e9}"""))
        assertNull(size("""{"fontSizeMode":"matched","staticFontSize":48}"""))
        assertNull(size("""{"fontSizeMode":"dynamic","staticFontSize":48}"""))
        assertNull(size("""{"staticFontSize":48}"""))
    }

    @Test
    fun withNoTimeFrameACardCoversThisMonthToToday() {
        val card = summaryCard(meta("{}"), budget(), usd)
        assertEquals("2026-03" to "2026-03", card.startMonth to card.endMonth)
        assertEquals(70_000.0, card.value)
        assertTrue(card.missingRates.isEmpty())
    }

    @Test
    fun aFullRangeRunsToTheLatestTransactionsMonth() {
        val card = summaryCard(meta("""{"timeFrame":{"start":"2026-01","mode":"full"}}"""), budget(FUTURE), usd)
        assertEquals("2026-01" to "2026-05", card.startMonth to card.endMonth)
        assertEquals(45_000.0, card.value)
    }

    @Test
    fun sumsAndAveragesFollowActualsArithmetic() {
        val sum = summaryCard(meta(FOOD_JAN_FEB), budget(), usd)
        assertEquals("2026-01" to "2026-02", sum.startMonth to sum.endMonth)
        assertEquals(-30_000.0, sum.value)
        assertEquals(-15_000.0, value(FOOD_JAN_FEB, "avgPerTransact"))
        assertEquals(-30_000.0 / (2 + 20.0 / 31), value(FOOD_THIS_YEAR, "avgPerMonth"))
        assertEquals(-30_000.0 / (79 / 365.25), value(FOOD_THIS_YEAR, "avgPerYear"))
        assertEquals(-20_000.0, value(FOOD_LAST_MONTH, "avgPerMonth"))
    }

    @Test
    fun averagesOfNothingAreZero() {
        listOf("avgPerTransact", "avgPerMonth", "avgPerYear").forEach { type -> assertEquals(0.0, value(NOTHING, type)) }
    }

    @Test
    fun aPercentageDividesByTheDivisorFiltersInRangeOrAllTime() {
        val spent = """"divisorConditions":[{"field":"amount","op":"lt","value":0}]"""
        assertEquals(100.0, summaryCard(meta(FOOD_JAN_FEB, """{"type":"percentage",$spent}"""), budget(), usd).value)
        val allTime = """{"type":"percentage",$spent,"divisorAllTimeDateRange":true}"""
        assertEquals(46.15, summaryCard(meta(FOOD_JAN_FEB, allTime), budget(), usd).value)
        val nothing = """{"type":"percentage","divisorConditions":[{"field":"category","op":"is","value":"nothing"}]}"""
        assertFalse(
            summaryCard(meta(FOOD_JAN_FEB, nothing), budget(), usd)
                .value!!
                .isFinite(),
        )
    }

    @Test
    fun aPercentageRoundsHalvesAsActualDoes() {
        val rows =
            listOf(
                """{"id":"a","account":"main","amount":-2991,"date":"2026-03-01","category":"tea"}""",
                """{"id":"b","account":"main","amount":160,"date":"2026-03-01","category":"pay"}""",
            )
        val content = """{"type":"percentage","divisorConditions":[{"field":"category","op":"is","value":"pay"}]}"""
        val card = summaryCard(meta("""{"conditions":[{"field":"category","op":"is","value":"tea"}]}""", content), budget(rows), usd)
        assertEquals(-1869.37, card.value)
    }

    @Test
    fun slidingWindowsMoveWithToday() {
        val days = summaryCard(meta("""{"timeFrame":{"start":"2026-01-01","end":"2026-01-31","mode":"sliding-window"}}"""), budget(), usd)
        assertEquals("2026-02" to "2026-03", days.startMonth to days.endMonth)
        val months = summaryCard(meta("""{"timeFrame":{"start":"2025-01","end":"2025-03","mode":"sliding-window"}}"""), budget(), usd)
        assertEquals("2026-01" to "2026-03", months.startMonth to months.endMonth)
    }

    @Test
    fun unsupportedFiltersTypesAndBackwardRangesAreFlagged() {
        assertNull(summaryCard(meta("""{"conditions":[{"field":"payee_name","op":"is","value":"x"}]}"""), budget(), usd).value)
        assertNull(summaryCard(meta("""{"conditions":[{"field":"account_type","op":"is","value":"g"}]}"""), budget(), usd).value)
        assertNull(summaryCard(meta("""{"conditions":[{"field":"payee","op":"soundsLike","value":"x"}]}"""), budget(), usd).value)
        assertNull(summaryCard(meta("{}", "5"), budget(), usd).value)
        val backward = summaryCard(meta("""{"timeFrame":{"start":"2026-05","end":"2026-02","mode":"static"}}"""), budget(), usd)
        assertTrue(backward.value!!.isNaN())
    }

    @Test
    fun amountsInOtherCurrenciesAreConvertedOrLeftOutByTheCountingModule() {
        val rates = listOf(ExchangeRate("EUR", "USD", "2", "2026-01-01"))
        val currencies = SummaryCurrencies(CountingCurrency("USD", rates), mapOf("euro" to "EUR", "pound" to "GBP"))
        val card = summaryCard(meta("{}"), budget(FOREIGN), currencies)
        assertEquals(68_000.0, card.value)
        assertEquals(setOf("GBP"), card.missingRates)
    }

    private fun meta(
        text: String,
        content: String? = null,
    ): SummaryCardMeta {
        val saved = Json.parseToJsonElement(text) as JsonObject
        return summaryCardMeta(if (content == null) saved else JsonObject(saved + ("content" to JsonPrimitive(content))))
    }

    private fun value(
        text: String,
        type: String,
    ): Double? = summaryCard(meta(text, """{"type":"$type"}"""), budget(), usd).value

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
                """{"id":"t5","account":"main","amount":-5000,"date":"2026-03-25","category":"food"}""",
                """{"id":"t6","account":"main","amount":-999,"date":"2026-03-05","category":"food","isParent":true}""",
                """{"id":"t7","account":"main","amount":20000,"date":"2025-12-01","category":"food"}""",
            )
        const val FOOD = """"conditions":[{"field":"category","op":"is","value":"food"}]"""
        const val FOOD_JAN_FEB = """{$FOOD,"timeFrame":{"start":"2026-01","end":"2026-02","mode":"static"}}"""
        const val FOOD_THIS_YEAR = """{$FOOD,"timeFrame":{"mode":"yearToDate"}}"""
        const val FOOD_LAST_MONTH = """{$FOOD,"timeFrame":{"mode":"lastMonth"}}"""
        const val NOTHING = """{"conditions":[{"field":"category","op":"is","value":"nothing"}]}"""
        val FUTURE = listOf("""{"id":"f1","account":"main","amount":10000,"date":"2026-05-02","category":"food"}""")
        val FOREIGN =
            listOf(
                """{"id":"e1","account":"euro","amount":-1000,"date":"2026-03-03","category":"food"}""",
                """{"id":"g1","account":"pound","amount":-4000,"date":"2026-03-04","category":"food"}""",
            )
    }
}
