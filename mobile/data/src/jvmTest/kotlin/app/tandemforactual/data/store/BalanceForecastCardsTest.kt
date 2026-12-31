package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class BalanceForecastCardsTest {
    private val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    @Test
    fun namedLinesCompareTheirOwnAccountsFromActual2612() {
        val lines = """[{"id":"a","name":"Mine","accounts":["chk"]},{"id":"b","name":7,"accounts":["sav",3]},4]"""
        val saved = """{"accounts":["chk"],"series":$lines}"""
        val card = card(ActualRelease.ACTUAL_26_12, saved, """{"start":"2026-03","end":"2026-05","mode":"static"}""")
        assertTrue(card.compared)
        assertEquals(listOf("Mine", ""), card.lines.map { it.name })
        assertEquals(listOf("2026-03", "2026-04", "2026-05"), card.dates)
        assertEquals(listOf(100_000L, 70_000L, 70_000L), card.lines[0].values)
        assertEquals(listOf(50_000L, 50_000L, 50_000L), card.lines[1].values)
        assertEquals(BalanceForecastPoint("2026-05", 70_000), card.lines[0].ending)
        assertEquals(BalanceForecastPoint("2026-04", 70_000), card.lines[0].lowest)
        assertEquals(1, card.scheduled)
        assertFalse(card.filtered)
        val older = card(ActualRelease.ACTUAL_26_11, saved, """{"start":"2026-03","end":"2026-05","mode":"static"}""")
        assertFalse(older.compared)
        assertEquals(listOf(""), older.lines.map { it.name })
        assertEquals(card.lines[0].values, older.lines.single().values)
    }

    @Test
    fun startingTodayAndTheOlderDateFieldsComeWithActual2612() {
        val today = card(ActualRelease.ACTUAL_26_12, """{"monthsFromToday":2,"granularity":"Daily","yAxisBase":"Zero-Based"}""")
        assertTrue(today.fromToday)
        assertEquals("2026-03-10" to "2026-05-09", today.start to today.end)
        assertEquals("2026-03-10", today.today)
        assertTrue(today.zeroBased)
        assertEquals(61, today.dates.size)
        val older = card(ActualRelease.ACTUAL_26_11, """{"monthsFromToday":2,"granularity":"Daily"}""")
        assertFalse(older.fromToday)
        assertEquals("2026-03" to "2027-02", older.start to older.end)
        assertEquals("2026-03", older.today)
        val dates = """{"startDate":"2026-01","endDate":"2026-02"}"""
        assertEquals("2026-01" to "2026-02", card(ActualRelease.ACTUAL_26_12, dates).let { it.start to it.end })
        assertEquals("2026-03" to "2027-02", card(ActualRelease.ACTUAL_26_11, dates).let { it.start to it.end })
        assertEquals("2026-01" to "2027-02", card(ActualRelease.ACTUAL_26_12, """{"startDate":"2026-01"}""").let { it.start to it.end })
        listOf("0", "1.5", "\"2\"", "-3").forEach { months ->
            assertFalse(card(ActualRelease.ACTUAL_26_12, """{"monthsFromToday":$months}""").fromToday)
        }
    }

    @Test
    fun accountFiltersPickTheAccountsAForecastCovers() {
        fun balance(
            conditions: String,
            op: String = "and",
        ) = card(
            ActualRelease.ACTUAL_26_12,
            """{"conditions":$conditions,"conditionsOp":"$op"}""",
            MARCH,
        ).lines.single().values.firstOrNull()

        assertEquals(-150_000L, balance("""[{"field":"account","op":"isNot","value":"chk"}]"""))
        assertEquals(150_000L, balance("""[{"field":"account","op":"oneOf","value":["chk","sav"]}]"""))
        assertEquals(-200_000L, balance("""[{"field":"account","op":"notOneOf","value":["chk","sav"]}]"""))
        assertEquals(100_000L, balance("""[{"field":"account","op":"contains","value":"CHECK"}]"""))
        assertEquals(-150_000L, balance("""[{"field":"account","op":"doesNotContain","value":"check"}]"""))
        assertEquals(50_000L, balance("""[{"field":"account","op":"matches","value":"avings$"}]"""))
        assertNull(balance("""[{"field":"account","op":"matches","value":"("}]"""))
        assertEquals(150_000L, balance("""[{"field":"account","op":"onBudget"}]"""))
        assertEquals(-200_000L, balance("""[{"field":"account","op":"offBudget"}]"""))
        assertEquals(150_000L, balance("""[{"field":"account","op":"onBudget"},{"field":"account","op":"is","value":"chk"}]""", "or"))
        assertEquals(150_000L, balance("""[{"field":"account","op":"is","value":"chk"},{"field":"amount","op":"gt","value":0}]""", "or"))
    }

    @Test
    fun accountGroupFiltersPickTheAccountsAForecastCovers() {
        fun balance(
            op: String,
            value: String,
        ) = card(
            ActualRelease.ACTUAL_26_12,
            """{"conditions":[{"field":"account_group","op":"$op","value":$value}]}""",
            MARCH,
        ).lines.single().values.firstOrNull()

        assertEquals(100_000L, balance("is", "\"daily\""))
        assertEquals(-200_000L, balance("is", "null"))
        assertEquals(-150_000L, balance("isNot", "\"daily\""))
        assertEquals(150_000L, balance("oneOf", """["daily","long"]"""))
        assertEquals(-200_000L, balance("notOneOf", """["daily","long"]"""))
        assertEquals(100_000L, balance("contains", "\"EVERY\""))
        assertEquals(-150_000L, balance("doesNotContain", "\"every\""))
        assertEquals(50_000L, balance("matches", "\"^long\""))
    }

    @Test
    fun aForecastRuleSeesTheGroupOfTheAccountAnEarlierRuleMovedTo() {
        fun rule(
            id: String,
            group: String,
            field: String,
            value: String,
        ) = """
            {"id":"$id","stage":null,"conditionsOp":"and","conditions":[{"op":"is","field":"account_group","value":"$group","type":"id"}],
            "actions":[{"op":"set","field":"$field","value":"$value","type":"string"}]}
            """
        val rules = "[${rule("r1", "daily", "account", "sav")},${rule("r2", "long", "notes", "moved")}]"
        val loaded = Json.parseToJsonElement(rules).jsonArray.map { it.jsonObject }
        val engine = ForecastRules(loaded, emptyList(), budget(), percentSplitsAddUp = true)
        val run = engine.run(mapOf("account" to "chk", "amount" to -1L))
        assertEquals(listOf<Any?>("sav", "moved", "long"), listOf(run["account"], run["notes"], run["account_group"]))
    }

    @Test
    fun aRuleThatNamesAPayeeReusesAnExistingOneAndNeverAddsOne() {
        val rules =
            """
            [{"id":"r1","stage":null,"conditionsOp":"and","conditions":[{"op":"is","field":"payee","value":"gym","type":"id"}],
            "actions":[{"op":"set","field":"payee_name","value":"landlord","type":"string"}]},
            {"id":"r2","stage":null,"conditionsOp":"and","conditions":[{"op":"is","field":"payee","value":"shop","type":"id"}],
            "actions":[{"op":"set","field":"payee_name","value":"Nobody yet","type":"string"}]}]
            """
        val schedules = listOf(schedule("gym", "gym", "chk", -1_000, "2026-03-20"), schedule("shop", "shop", "chk", -2_000, "2026-03-21"))
        val cards =
            BalanceForecastCards(
                ActualRelease.ACTUAL_26_12,
                false,
                schedules,
                Json.parseToJsonElement(rules).jsonArray.map { it.jsonObject },
            )

        fun count(
            payee: String,
            op: String = "is",
        ) = cards
            .card(
                meta("""{"conditions":[{"field":"payee","op":"$op","value":"$payee"}],"timeFrame":$MARCH}"""),
                budget(),
                usd,
            ).scheduled
        assertEquals(1, count("landlord"))
        assertEquals(0, count("shop"))
        assertEquals(1, count("nobody", "contains"))
        assertEquals(1, count("landlord", "contains"))
    }

    @Test
    fun aFilterOrRuleTandemCannotRunMarksTheCardUnsupported() {
        val filter = card(ActualRelease.ACTUAL_26_12, """{"conditions":[{"field":"payee_name","op":"is","value":"x"}]}""")
        assertTrue(filter.unsupported)
        assertTrue(card(ActualRelease.ACTUAL_26_12, """{"conditions":[{"field":"account_type","op":"is","value":"g"}]}""").unsupported)
        assertTrue(card(ActualRelease.ACTUAL_26_12, """{"conditions":[{"field":"account","op":"soundsLike","value":"chk"}]}""").unsupported)
        assertTrue(filter.lines.isEmpty())
        assertEquals(0, filter.scheduled)
        val formula =
            """
            [{"id":"r1","stage":null,"conditionsOp":"and","conditions":[{"op":"is","field":"payee","value":"gym","type":"id"}],
            "actions":[{"op":"set","field":"notes","value":"","type":"string","options":{"formula":"=1"}}]}]
            """
        val schedules = listOf(schedule("gym", "gym", "chk", -1_000, "2026-03-20"))
        val cards =
            BalanceForecastCards(
                ActualRelease.ACTUAL_26_12,
                false,
                schedules,
                Json.parseToJsonElement(formula).jsonArray.map { it.jsonObject },
            )
        assertTrue(cards.card(meta("{}"), budget(), usd).unsupported)
    }

    @Test
    fun accountsInAnotherCurrencyAreConvertedOrNamedWhenARateIsMissing() {
        val rates = CountingCurrency("USD", listOf(ExchangeRate("EUR", "USD", "2", "2025-01-01")))
        val currencies = SummaryCurrencies(rates, mapOf("sav" to "EUR", "loan" to "GBP"))
        val card =
            BalanceForecastCards(
                ActualRelease.ACTUAL_26_12,
                false,
                emptyList(),
                emptyList(),
            ).card(meta("""{"timeFrame":$MARCH}"""), budget(), currencies)
        assertEquals(listOf(200_000L), card.lines.single().values)
        assertEquals(setOf("GBP"), card.missingRates)
    }

    @Test
    fun aCardWithNoAccountsDrawsNothingAndATrackingCardNeedsATrackingBudget() {
        val none =
            card(
                ActualRelease.ACTUAL_26_12,
                """{"accounts":[],"conditions":[{"field":"notes","op":"is","value":"x","customName":"Saved"}]}""",
            )
        assertTrue(
            none.lines
                .single()
                .values
                .isEmpty(),
        )
        assertNull(none.lines.single().ending)
        assertTrue(none.filtered)
        assertFalse(card(ActualRelease.ACTUAL_26_12, """{"source":"tracking-budget"}""").trackingBudget)
        assertTrue(card(ActualRelease.ACTUAL_26_12, """{"conditions":[{"field":"notes","op":"is","value":"x"}]}""").filtered)
        assertTrue(balanceForecastCardMeta(null).series.isEmpty())
    }

    private fun card(
        release: ActualRelease,
        saved: String,
        timeFrame: String? = null,
    ): BalanceForecastCardData {
        val json = Json.parseToJsonElement(saved).jsonObject
        val withFrame = timeFrame?.let { JsonObject(json + ("timeFrame" to Json.parseToJsonElement(it))) } ?: json
        val schedules = listOf(schedule("rent", "landlord", "chk", -30_000, "2026-04-01"))
        return BalanceForecastCards(release, false, schedules, emptyList()).card(balanceForecastCardMeta(withFrame), budget(), usd)
    }

    private fun meta(saved: String) = balanceForecastCardMeta(Json.parseToJsonElement(saved).jsonObject)

    private fun schedule(
        id: String,
        payee: String,
        account: String,
        amount: Long,
        date: String,
    ) = Json
        .parseToJsonElement(
            """
            {"id":"$id","name":"$id","rule":null,"next_date":"$date","completed":false,"posts_transaction":false,
            "payee":"$payee","account":"$account","amount":$amount,"amountOp":"is","date":"$date"}
            """,
        ).jsonObject

    private fun budget(): FormulaBudget {
        fun json(text: String) = Json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
        return FormulaBudget(
            json(
                """
                [{"id":"t1","account":"chk","amount":100000,"date":"2026-02-01","payee":"gym"},
                {"id":"t2","account":"sav","amount":50000,"date":"2026-01-01"},
                {"id":"t3","account":"loan","amount":-200000,"date":"2026-01-01"}]
                """,
            ),
            emptyList(),
            emptyList(),
            json(
                """
                [{"id":"gym","name":"Gym"},{"id":"landlord","name":"Landlord"},{"id":"shop","name":"Shop"},
                {"id":"dup","name":"LANDLORD"},{"id":"nameless"}]
                """,
            ),
            json(
                """
                [{"id":"chk","name":"Everyday Checking","offbudget":false,"account_group_id":"daily"},
                {"id":"sav","name":"Savings","offbudget":false,"account_group_id":"long"},
                {"id":"loan","name":"Car Loan","offbudget":true}]
                """,
            ),
            emptyList(),
            "2026-03-10",
            accountGroups = json("""[{"id":"daily","name":"Everyday"},{"id":"long","name":"Long term"}]"""),
        )
    }

    private companion object {
        const val MARCH = """{"start":"2026-03","end":"2026-03","mode":"static"}"""
    }
}
