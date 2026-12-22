package app.tandemforactual.data.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal fun json(text: String) = Json.parseToJsonElement(text) as JsonObject

internal val TEST_BUDGET =
    FormulaBudget(
        transactions =
            listOf(
                """{"id":"t1","account":"a1","amount":-1000,"date":"2026-03-10","payee":"p1","category":"c1","notes":"Lunch","cleared":true}""",
                """{"id":"t2","account":"a1","amount":-2550,"date":"2026-02-05","category":"c2"}""",
                """{"id":"t3","account":"a2","amount":-3000,"date":"2026-03-01","isParent":true}""",
                """{"id":"t4","account":"a2","amount":-3000,"date":"2026-03-01","category":"c1","is_parent":false,"imported_payee":"SHOP","transfer_id":"x"}""",
                """{"id":"t5","account":"a2","amount":50000,"date":"2026-03-01","category":"c3","importedPayee":"WORK","transferId":null}""",
            ).map(::json),
        categories =
            listOf(
                """{"id":"c1","name":"Food","group_id":"g1","is_income":false,"hidden":false}""",
                """{"id":"c2","name":"Rent","group_id":"g1"}""",
                """{"id":"c3","name":"Salary","group_id":"g2","is_income":true}""",
                """{"id":"c4","name":"Fun","group_id":"g1","hidden":true}""",
            ).map(::json),
        categoryGroups = listOf(json("""{"id":"g1","name":"Everyday"}"""), json("""{"id":"g2","name":"Income"}""")),
        payees = listOf(json("""{"id":"p1","name":"Cafe"}""")),
        accounts =
            listOf(
                json("""{"id":"a1","name":"Checking","offbudget":false}"""),
                json("""{"id":"a2","name":"Savings","offbudget":true}"""),
            ),
        budgetMonths =
            listOf(
                json(
                    """{"month":"2026-02","categoryGroups":[
                    {"categories":[{"id":"c1","budgeted":20000,"spent":-5000,"balance":15000,"carryover":false,"goal":20000},
                    {"id":"c2","budgeted":0,"spent":-2550,"balance":-2550,"carryover":true}]},
                    {"categories":[{"id":"c3","received":50000,"goal":7000}]}]}""",
                ),
                json(
                    """{"month":"2026-03","categoryGroups":[
                    {"categories":[{"id":"c1","budgeted":10000,"spent":-4000,"balance":21000,"carryover":false,"goal":12550},
                    {"id":"c2","budgeted":3000,"spent":0,"balance":450,"carryover":false},
                    {"id":"c4","budgeted":0,"spent":-100,"balance":-100,"carryover":false}]}]}""",
                ),
                json("""{"month":"2026-04"}"""),
            ),
        today = "2026-03-20",
    )

class FormulaCardDataTest {
    private val data =
        TEST_BUDGET.card(
            json(
                """{
                "all": {},
                "food": {"conditions":[{"field":"category","op":"is","value":"c1"}],
                    "timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}},
                "either": {"conditions":[{"field":"category","op":"is","value":"c1"},{"field":"category","op":"is","value":"c2"}],
                    "conditionsOp":"or"},
                "noMode": {"timeFrame":{"start":"2026-03","end":"2026-03"}},
                "one": {"conditions":[{"field":"category","op":"is","value":"c3"}]},
                "cats": {"conditions":[{"field":"category","op":"oneOf","value":["c1","c2"]},
                    {"field":"category","op":"notOneOf","value":["c2"]}],"conditionsOp":"and"},
                "groups": {"conditions":[{"field":"category_group","op":"contains","value":"every"},
                    {"field":"category","op":"isNot","value":"c2"},{"field":"notes","op":"contains","value":"x"}]},
                "catsOr": {"conditions":[{"field":"category","op":"doesNotContain","value":"o"},
                    {"field":"category_group","op":"is","value":"g2"},{"field":"category","op":"matches","value":"^f"},
                    {"field":"category","op":"matches","value":"("},
                    {"field":"category","op":"contains","value":"x","customName":"named"}],"conditionsOp":"or"},
                "newField": {"conditions":[{"field":"category","op":"is","value":"c1"},{"field":"account_group","op":"is","value":"x"}]},
                "newOp": {"conditions":[{"field":"category","op":"soundsLike","value":"c1"}]}
                }""",
            ),
        )

    @Test
    fun queriesSumAndCountTheTransactionsTheirFiltersMatch() {
        assertEquals(434.5, data.querySum("all"))
        assertEquals(434.5, data.querySum("noMode"))
        assertEquals(-40.0, data.querySum("food"))
        assertEquals(-65.5, data.querySum("either"))
        assertEquals(0.0, data.querySum("nope"))
        assertEquals(2.0, data.queryCount("food"))
        assertEquals(0.0, data.queryCount("nope"))
        assertEquals(0.0, TEST_BUDGET.card(null).querySum("all"))
    }

    @Test
    fun aQueryWithAnUnknownFieldOrOperatorHasNoFigures() {
        for (query in listOf("newField", "newOp")) {
            assertFailsWith<UnsupportedFilterException>(query) { data.querySum(query) }
            assertFailsWith<UnsupportedFilterException>(query) { data.queryCount(query) }
        }
        assertFailsWith<UnsupportedFilterException> { data.queryCategories("newOp") }
        assertEquals(listOf("c1"), data.queryCategories("newField"))
    }

    @Test
    fun timeFramesAndBalancesComeFromTheBudget() {
        assertEquals("2026-03", data.queryStart("food"))
        assertEquals("2026-03", data.queryEnd("food"))
        assertEquals("2026-03", data.queryStart("all"))
        assertEquals("2026-03", data.queryEnd("nope"))
        assertEquals(-35.5, data.balanceOf("a1"))
        assertEquals(470.0, data.balanceOf("Savings"))
        assertEquals(0.0, data.balanceOf("zzz"))
    }

    @Test
    fun categoriesComeFromAQuerysCategoryConditions() {
        assertEquals(emptyList(), data.queryCategories("nope"))
        assertEquals(listOf("c1", "c2"), data.queryCategories("all"))
        assertEquals(listOf("c3"), data.queryCategories("one"))
        assertEquals(listOf("c1"), data.queryCategories("cats"))
        assertEquals(listOf("c1", "c4"), data.queryCategories("groups"))
        assertEquals(listOf("c2", "c3", "c4", "c1"), data.queryCategories("catsOr"))
    }

    @Test
    fun budgetQueriesSumMonthsAndCarryBalancesForward() {
        assertEquals(330.0, data.budget("budgeted", listOf("c1", "c2"), "2026-02", "2026-03"))
        assertEquals(-90.0, data.budget("spent", listOf("c1"), "2026-02", "2026-03"))
        assertEquals(500.0, data.budget("spent", listOf("c3"), "2026-02", "2026-02"))
        assertEquals(100.0, data.budget("budgeted", listOf("c1"), "2026-03", "2026-02"))
        assertEquals(124.5, data.budget("balance_start", listOf("c1", "c2"), "2026-03", "2026-03"))
        assertEquals(214.5, data.budget("balance_end", listOf("c1", "c2"), "2026-03", "2026-03"))
        assertEquals(214.5, data.budget("balance_end", listOf("c1", "c2"), "2026-02-01", "2026-03"))
        assertEquals(4.5, data.budget("balance_end", listOf("c2", "c4"), "2026-03", "2026-04"))
        assertFailsWith<IllegalArgumentException> { data.budget("other", listOf("c1"), "2026-03", "2026-03") }
        assertFailsWith<IllegalArgumentException> { data.budget("spent", listOf("c1"), "x", "2026-03") }
        assertFailsWith<IllegalArgumentException> { data.budget("spent", listOf("c1"), "2026-03", "x") }
    }

    @Test
    fun budgetQueryGoalsAddUpEachMonthsTemplateGoalAndNoneForIncome() {
        assertEquals(325.5, data.budget("goal", listOf("c1", "c2"), "2026-02", "2026-03"))
        assertEquals(125.5, data.budget("goal", listOf("c1"), "2026-03", "2026-04"))
        assertEquals(0.0, data.budget("goal", listOf("c3", "c4"), "2026-02", "2026-03"))
    }

    @Test
    fun budgetQueriesCountOnlyWhatIncomeCategoriesReceivedAsActualDoes() {
        val tracking =
            FormulaBudget(
                emptyList(),
                listOf(json("""{"id":"c_rent","group_id":"g1"}"""), json("""{"id":"c_pay","group_id":"g2","is_income":true}""")),
                emptyList(),
                emptyList(),
                emptyList(),
                listOf(
                    trackingMonth("2026-02", "10000,-8000,2000,false", "50000,45000,5000,true"),
                    trackingMonth("2026-03", "12000,-15000,-3000,true", "52000,53000,-1000,true"),
                    trackingMonth("2026-04", "9000,-1000,5000,true", "51000,20000,31000,false"),
                ),
                "2026-04-20",
            ).card(null)
        val figures =
            listOf(listOf("c_pay"), listOf("c_rent"), listOf("c_rent", "c_pay")).map { categories ->
                listOf("budgeted", "spent", "balance_start", "balance_end").map { tracking.budget(it, categories, "2026-03", "2026-04") }
            }

        assertEquals(
            listOf(listOf(0.0, 730.0, 0.0, 200.0), listOf(210.0, -160.0, 20.0, 50.0), listOf(210.0, 570.0, 20.0, 250.0)),
            figures,
        )
    }

    private fun trackingMonth(
        month: String,
        rent: String,
        pay: String,
    ): JsonObject =
        json(
            """{"month":"$month","categoryGroups":[{"id":"g1","categories":[${category("c_rent", "spent", rent)}]},
            {"id":"g2","is_income":true,"categories":[${category("c_pay", "received", pay)}]}]}""",
        )

    private fun category(
        id: String,
        spentKey: String,
        values: String,
    ): String {
        val (budgeted, spent, balance, carryover) = values.split(",")
        return """{"id":"$id","budgeted":$budgeted,"$spentKey":$spent,"balance":$balance,"carryover":$carryover}"""
    }
}
