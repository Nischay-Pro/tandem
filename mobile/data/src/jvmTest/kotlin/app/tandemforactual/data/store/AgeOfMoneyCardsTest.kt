package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class AgeOfMoneyCardsTest {
    private val usd = SummaryCurrencies(CountingCurrency("USD", emptyList()), emptyMap())

    @Test
    fun withNoTimeFrameTheCardCoversTheLastSixMonthsByMonth() {
        val card = ageOfMoneyCard(dashboardReportMeta(null), budget(), usd)
        assertEquals("2025-10" to "2026-03", card.startMonth to card.endMonth)
        assertEquals(AgeOfMoneyGranularity.MONTHLY, card.granularity)
        assertEquals(listOf(point("2026-01", 10), point("2026-02", 25), point("2026-03", 18)), card.points)
        assertEquals(18, card.days)
        assertEquals(AgeOfMoneyTrend.DOWN, card.trend)
        assertTrue(card.incomplete)
        assertTrue(card.missingRates.isEmpty())
    }

    @Test
    fun anAccountFilterCountsTransfersToAccountsItLeavesOut() {
        val card = ageOfMoneyCard(meta("""{"conditions":[{"field":"account","op":"is","value":"main"}]}"""), budget(), usd)
        assertEquals(17, card.days)
    }

    @Test
    fun dailyAndWeeklyLinesStopAtToday() {
        val march = """"timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}"""
        val daily = ageOfMoneyCard(meta("""{$march,"granularity":"daily"}"""), budget(), usd).points!!
        assertEquals(19, daily.size)
        assertEquals(point("2026-03-02", 10), daily.first())
        assertEquals(point("2026-03-06", 12), daily[4])
        assertEquals(point("2026-03-20", 14), daily.last())
        val weekly = ageOfMoneyCard(meta("""{$march,"granularity":"weekly"}"""), budget(), usd)
        assertEquals(listOf(point("2026-03-02", 12), point("2026-03-09", 14), point("2026-03-16", 14)), weekly.points)
        assertEquals(AgeOfMoneyTrend.STABLE, weekly.trend)
    }

    @Test
    fun aRisingLineTrendsUpAndCoveredSpendingIsComplete() {
        val card = ageOfMoneyCard(meta("""{"timeFrame":{"start":"2026-01","end":"2026-02","mode":"static"}}"""), budget(), usd)
        assertEquals(listOf(point("2026-01", 10), point("2026-02", 25)), card.points)
        assertEquals(AgeOfMoneyTrend.UP, card.trend)
        assertFalse(card.incomplete)
    }

    @Test
    fun withNothingSpentThereIsNoAgeAndUnsupportedFiltersShowNothing() {
        val none = ageOfMoneyCard(meta("""{"conditions":[{"field":"category","op":"is","value":"nothing"}]}"""), budget(), usd)
        assertNull(none.days)
        assertEquals(emptyList(), none.points)
        assertEquals(AgeOfMoneyTrend.STABLE, none.trend)
        for (condition in listOf(""""field":"account_type","op":"is"""", """"field":"account","op":"soundsLike"""")) {
            val unsupported = ageOfMoneyCard(meta("""{"conditions":[{$condition,"value":"x"}]}"""), budget(), usd)
            assertNull(unsupported.points, condition)
            assertNull(unsupported.days, condition)
        }
    }

    @Test
    fun amountsWithoutARateAreLeftOut() {
        val currencies = SummaryCurrencies(CountingCurrency("USD", emptyList()), mapOf("pound" to "GBP"))
        val pound = """{"id":"g1","account":"pound","amount":-4000,"date":"2026-03-12"}"""
        val card = ageOfMoneyCard(dashboardReportMeta(null), budget(listOf(pound)), currencies)
        assertEquals(setOf("GBP"), card.missingRates)
        assertEquals(18, card.days)
    }

    @Test
    fun transfersCountWhenTheirOtherSideIsOffBudgetOrFilteredOut() {
        assertTrue(counts("{}", payee = "p-invest"))
        assertTrue(counts("{}", payee = null))
        assertFalse(counts("{}"))
        assertTrue(counts(account("is", "\"main\"")))
        assertFalse(counts(account("is", "\"card\"")))
        assertTrue(counts(account("isNot", "\"card\"")))
        assertTrue(counts(account("oneOf", "[\"main\"]")))
        assertFalse(counts(account("oneOf", "\"main\"")))
        assertTrue(counts(account("notOneOf", "[\"card\"]")))
        assertFalse(counts(account("onBudget", "null")))
        assertTrue(counts(account("offBudget", "null")))
        assertTrue(counts(account("contains", "\"check\"")))
        assertFalse(counts(account("contains", "5")))
        assertTrue(counts(account("doesNotContain", "\"credit\"")))
        assertFalse(counts(account("matches", "\"x\"")))
        val both = """[{"field":"account","op":"is","value":"main"},{"field":"account","op":"is","value":"card"}]"""
        assertTrue(counts("""{"conditions":$both}"""))
        assertFalse(counts("""{"conditions":$both,"conditionsOp":"or"}"""))
    }

    @Test
    fun accountGroupFiltersCountTransfersToAccountsTheyLeaveOut() {
        fun group(
            op: String,
            value: String,
        ) = counts("""{"conditions":[{"field":"account_group","op":"$op","value":$value}]}""")
        assertTrue(group("is", "\"daily\""))
        assertFalse(group("is", "\"cards\""))
        assertTrue(group("is", "null"))
        assertTrue(group("isNot", "\"cards\""))
        assertTrue(group("oneOf", "[\"daily\"]"))
        assertTrue(group("oneOf", "[]"))
        assertTrue(group("notOneOf", "[\"cards\"]"))
        assertTrue(group("contains", "\"every\""))
        assertFalse(group("contains", "\"card\""))
        assertFalse(group("doesNotContain", "\"every\""))
        assertFalse(group("matches", "\"x\""))
    }

    @Test
    fun aQuestionMarkInAnAccountNameFilterIsLiteralFrom271() {
        val filter = account("doesNotContain", "\"cr?dit\"")
        assertTrue(counts(filter, release = ActualRelease.ACTUAL_26_11))
        assertTrue(counts(filter, release = ActualRelease.ACTUAL_26_12))
        assertFalse(counts(filter, release = ActualRelease.ACTUAL_27_1))
    }

    private fun counts(
        meta: String,
        payee: String? = "p-card",
        release: ActualRelease = ActualRelease.newest,
    ): Boolean {
        val payeeJson = payee?.let { "\"$it\"" } ?: "null"
        val row = """{"id":"x","account":"main","amount":-1000,"date":"2026-03-05","payee":$payeeJson}"""
        val budget =
            FormulaBudget(
                listOf(json(row)),
                emptyList(),
                emptyList(),
                PAYEES.map(::json),
                ACCOUNTS.map(::json),
                emptyList(),
                "2026-03-20",
                release = release,
                accountGroups = listOf(json("""{"id":"daily","name":"Everyday"}"""), json("""{"id":"cards","name":"Cards"}""")),
            )
        return AgeOfMoneyTransfers(budget, meta(meta)).counts(budget.transactions.single())
    }

    private fun account(
        op: String,
        value: String,
    ) = """{"conditions":[{"field":"account","op":"$op","value":$value}]}"""

    private fun point(
        period: String,
        days: Int,
    ) = AgeOfMoneyCardPoint(period, days)

    private fun meta(text: String) = dashboardReportMeta(json(text))

    private fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

    private fun budget(extra: List<String> = emptyList()) =
        FormulaBudget(
            (TRANSACTIONS + extra).map(::json),
            emptyList(),
            emptyList(),
            PAYEES.map(::json),
            (ACCOUNTS + """{"id":"pound","name":"Pounds"}""").map(::json),
            emptyList(),
            today = "2026-03-20",
        )

    private companion object {
        val ACCOUNTS =
            listOf(
                """{"id":"main","name":"Main checking","account_group_id":"daily"}""",
                """{"id":"card","name":"Credit card","offbudget":false,"account_group_id":"cards"}""",
                """{"id":"invest","name":"Investments","offbudget":true}""",
            )
        val PAYEES =
            listOf(
                """{"id":"p-card","transfer_acct":"card"}""",
                """{"id":"p-main","transfer_acct":"main"}""",
                """{"id":"p-invest","transfer_acct":"invest"}""",
            )
        val TRANSACTIONS =
            listOf(
                """{"id":"i1","account":"main","amount":10000,"date":"2026-01-01"}""",
                """{"id":"e1","account":"main","amount":-4000,"date":"2026-01-11"}""",
                """{"id":"e2","account":"main","amount":-6000,"date":"2026-02-10"}""",
                """{"id":"i2","account":"main","amount":5000,"date":"2026-02-20"}""",
                """{"id":"e3","account":"main","amount":-2000,"date":"2026-03-02"}""",
                """{"id":"tr","account":"main","amount":-1000,"date":"2026-03-05","payee":"p-card"}""",
                """{"id":"tc","account":"card","amount":1000,"date":"2026-03-05","payee":"p-main"}""",
                """{"id":"inv","account":"main","amount":-2000,"date":"2026-03-06","payee":"p-invest"}""",
                """{"id":"off","account":"invest","amount":2000,"date":"2026-03-06","payee":"p-main"}""",
                """{"id":"e4","account":"main","amount":-5000,"date":"2026-03-10"}""",
                """{"id":"zero","account":"main","amount":0,"date":"2026-03-11"}""",
                """{"id":"late","account":"main","amount":-100,"date":"2026-03-25"}""",
            )
    }
}
