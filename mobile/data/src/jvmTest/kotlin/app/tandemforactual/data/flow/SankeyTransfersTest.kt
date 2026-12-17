package app.tandemforactual.data.flow

import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.formula.FormulaBudget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Transfer bands and node labels checked against the graphs Actual 26.11 and 26.12's own Sankey code builds from the same
 * budgets, with their queries run by SQLite on Actual's schema.
 */
class SankeyTransfersTest {
    private fun card(
        month: String,
        release: ActualRelease,
        budget: FormulaBudget = chainBudget,
        extra: String = "",
    ) = sankeyCard(
        sankeyCardMeta(flowJson("""{"showTransfers":true$extra,"timeFrame":{"start":"$month","end":"$month","mode":"static"}}""")),
        budget,
        20,
        release,
    )

    @Test
    fun transfersThatGoRoundInACircleCancelOutAndTheRestRunAcrossAccountColumns() {
        val flow = card("2026-03", ActualRelease.ACTUAL_26_12).flow!!

        assertEquals(
            setOf(
                "account:a1>account:a2=200",
                "account:a1>account:a3=100",
                "account:a2>account:a3=200",
                "account:a3>group:g_every=700",
                "category:c_salary>account:a1=9000",
                "group:g_every>category:c_food=700",
                "payee:p_work>category:c_salary=9000",
            ),
            flow.linkText(),
        )
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 6),
            listOf("payee:p_work", "category:c_salary", "account:a1", "account:a2", "account:a3", "group:g_every", "category:c_food")
                .map(flow.columns::getValue),
        )
        assertEquals(7, flow.columnCount)
        assertNull(flow.filters(flow.links.first { it.from == "account:a1" && it.to == "account:a2" }))
        assertEquals(2, flow.filters(flow.links.first { it.from == "category:c_salary" })?.size)
    }

    @Test
    fun actual2611CannotDrawTransfersThatGoRoundInACircleSoTheyAreLeftOut() {
        val march = card("2026-03", ActualRelease.ACTUAL_26_11)
        val categories = card("2026-03", ActualRelease.ACTUAL_26_11, extra = ""","layerFrom":"category_group","layerTo":"category"""")

        assertTrue(march.transfersLeftOut)
        assertEquals(
            setOf(
                "account:a3>group:g_every=700",
                "category:c_salary>account:a1=9000",
                "group:g_every>category:c_food=700",
                "payee:p_work>category:c_salary=9000",
            ),
            march.flow!!.linkText(),
        )
        assertFalse(categories.transfersLeftOut)
    }

    @Test
    fun aCardWithOnlyTransfersDrawsThemAndPairsThatEvenOutDisappear() {
        ActualRelease.entries.forEach { release ->
            assertEquals(setOf("account:a1>account:a2=1000"), card("2026-04", release).flow!!.linkText())
            val may = card("2026-05", release)
            assertEquals(setOf("account:a1>account:a3=150", "account:a2>account:a3=250"), may.flow!!.linkText())
            assertFalse(may.transfersLeftOut)
        }
    }

    @Test
    fun groupedAccountsDrawNoTransfers() {
        ActualRelease.entries.forEach { release ->
            val grouped = card("2026-04", release, extra = ""","groupAccounts":true""")

            assertTrue(grouped.flow!!.links.isEmpty())
            assertFalse(grouped.transfersLeftOut)
        }
    }

    @Test
    fun reversedIncomeAndActual2611RefundsTakeTheirFirstRowsPayee() {
        val older = card("2026-03", ActualRelease.ACTUAL_26_11, labelBudget).flow!!
        val latest = card("2026-03", ActualRelease.ACTUAL_26_12, labelBudget).flow!!
        val names = { flow: MoneyFlow -> listOf("c_food__negative", "c_salary__negative", "c_bonus__negative").map { flow.node(it)?.name } }

        assertEquals(listOf("Zero payee", "HR two", "Bonus"), names(older))
        assertEquals(listOf("Food", "HR two", "Bonus"), names(latest))
        assertEquals(
            setOf(
                "account:a1>c_salary__negative=650",
                "account:a1>group:g_every=3500",
                "account:a2>c_bonus__negative=70",
                "c_food__negative>account:a2=1000",
                "c_food__negative>account:a3=300",
                "category:c_salary>account:a1=100000",
                "group:g_every>category:c_food=3500",
                "payee:p_work>category:c_salary=100000",
            ),
            older.linkText(),
        )
        assertEquals(
            setOf(
                "account:a1>c_salary__negative=650",
                "account:a1>group:g_every=5000",
                "account:a2>c_bonus__negative=70",
                "c_food__negative>account:a1=1500",
                "c_food__negative>account:a2=1000",
                "c_food__negative>account:a3=300",
                "category:c_salary>account:a1=100000",
                "group:g_every>category:c_food=5000",
                "payee:p_other>c_food__negative=1700",
                "payee:p_ret>c_food__negative=800",
                "payee:p_two>c_food__negative=300",
                "payee:p_work>category:c_salary=100000",
            ),
            latest.linkText(),
        )
    }

    @Test
    fun onTheSameDayTheTransactionMadeFirstNamesTheRefund() {
        val sameDay =
            budget(
                listOf(
                    """{"id":"x1","account":"a1","amount":200,"date":"2026-03-09","payee":"p_other","category":"c_food","sortOrder":5}""",
                    """{"id":"x2","account":"a1","amount":100,"date":"2026-03-09","payee":"p_ret","category":"c_food","sortOrder":2}""",
                ),
                listOf("""{"id":"c_food","name":"Food","group_id":"g_every"}"""),
                listOf("""{"id":"p_other","name":"Other shop"}""", """{"id":"p_ret","name":"Returns desk"}"""),
                CHAIN_ACCOUNTS,
            )

        assertEquals("Returns desk", card("2026-03", ActualRelease.ACTUAL_26_11, sameDay).flow!!.node("c_food__negative")?.name)
    }

    @Test
    fun labelsStayTheSameWhenAccountsAreGrouped() {
        val older = card("2026-03", ActualRelease.ACTUAL_26_11, labelBudget, ""","groupAccounts":true""").flow!!
        val latest = card("2026-03", ActualRelease.ACTUAL_26_12, labelBudget, ""","groupAccounts":true""").flow!!

        assertEquals("Zero payee", older.node("c_food__negative")?.name)
        assertEquals("HR two", latest.node("c_salary__negative")?.name)
        assertTrue("c_food__negative>all_accounts=1300" in older.linkText())
        assertTrue("c_food__negative>all_accounts=2800" in latest.linkText())
    }

    @Test
    fun nodesThatSendMoneyRoundInACircleWithinAColumnKeepTheirPlaceAndThoseBandsArentDrawn() {
        val flow =
            MoneyFlow(
                listOf(
                    testNode("in", FlowNodeKind.INCOME_CATEGORY, FlowLayer.INCOME_CATEGORY),
                    testNode("x", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT),
                    testNode("y", FlowNodeKind.OTHER, FlowLayer.ACCOUNT),
                ),
                listOf(FlowLink("in", "x", 100), FlowLink("x", "y", 40), FlowLink("y", "x", 10), FlowLink("x", "x", 5)),
            )
        val spec = FlowLayoutSpec(300f, 200f, 50f, 100f, 10f, 8f, 2f, 4f, emptyMap())

        assertEquals(mapOf("in" to 0, "x" to 1, "y" to 1), flow.columns)
        assertEquals(setOf(0), layoutMoneyFlow(flow, spec).bands.map { it.link }.toSet())
    }
}

private fun budget(
    transactions: List<String>,
    categories: List<String>,
    payees: List<String>,
    accounts: List<String>,
) = FormulaBudget(
    transactions.map(::flowJson),
    categories.map(::flowJson),
    listOf("""{"id":"g_every","name":"Everyday"}""", """{"id":"g_inc","name":"Income","is_income":true}""").map(::flowJson),
    payees.map(::flowJson),
    accounts.map(::flowJson),
    emptyList(),
    today = "2026-06-20",
)

private fun transfer(
    id: String,
    from: String,
    to: String,
    amount: Long,
    date: String,
) = listOf(
    """{"id":"$id-out","account":"$from","amount":${-amount},"date":"$date","transfer_id":"$id-in"}""",
    """{"id":"$id-in","account":"$to","amount":$amount,"date":"$date","transfer_id":"$id-out"}""",
)

private val CHAIN_ACCOUNTS =
    listOf(
        """{"id":"a1","name":"Checking","offbudget":false}""",
        """{"id":"a2","name":"Savings","offbudget":false}""",
        """{"id":"a3","name":"Card","offbudget":false}""",
    )

/** March: a circle of transfers with a shortcut, April: one transfer and nothing else, May: a round trip and two more. */
private val chainBudget =
    budget(
        listOf(
            """{"id":"m0","account":"a1","amount":9000,"date":"2026-03-01","payee":"p_work","category":"c_salary"}""",
            """{"id":"m9","account":"a3","amount":-700,"date":"2026-03-20","payee":"p_shop","category":"c_food"}""",
        ) + transfer("m1", "a1", "a2", 500, "2026-03-02") + transfer("m3", "a2", "a3", 500, "2026-03-03") +
            transfer("m5", "a3", "a1", 300, "2026-03-04") + transfer("m7", "a1", "a3", 100, "2026-03-05") +
            transfer("n1", "a1", "a2", 1000, "2026-04-02") + transfer("k1", "a1", "a2", 400, "2026-05-02") +
            transfer("k3", "a2", "a1", 400, "2026-05-03") + transfer("k5", "a2", "a3", 250, "2026-05-04") +
            transfer("k7", "a1", "a3", 150, "2026-05-05") + transfer("k9", "a1", "a2", 0, "2026-05-06"),
        listOf(
            """{"id":"c_food","name":"Food","group_id":"g_every"}""",
            """{"id":"c_salary","name":"Salary","group_id":"g_inc","is_income":true}""",
        ),
        listOf("""{"id":"p_shop","name":"Shop"}""", """{"id":"p_work","name":"Work"}"""),
        CHAIN_ACCOUNTS,
    )

/** Refunds and reversed income from several payees, where the label comes from the row SQLite returns first. */
private val labelBudget =
    budget(
        listOf(
            """{"id":"s1","account":"a1","amount":100000,"date":"2026-03-01","payee":"p_work","category":"c_salary"}""",
            """{"id":"s2","account":"a1","amount":-300,"date":"2026-03-05","payee":"p_boss","category":"c_salary"}""",
            """{"id":"s3","account":"a1","amount":-100,"date":"2026-03-25","payee":"p_boss","category":"c_salary"}""",
            """{"id":"s4","account":"a1","amount":-200,"date":"2026-03-15","payee":"p_hr","category":"c_salary"}""",
            """{"id":"s5","account":"a1","amount":-50,"date":"2026-03-15","payee":"p_hr2","category":"c_salary","sortOrder":9}""",
            """{"id":"b1","account":"a2","amount":-70,"date":"2026-03-18","payee":"p_blank","category":"c_bonus"}""",
            """{"id":"f1","account":"a1","amount":-5000,"date":"2026-03-02","payee":"p_shop","category":"c_food"}""",
            """{"id":"f2","account":"a1","amount":1500,"date":"2026-03-04","payee":"p_other","category":"c_food"}""",
            """{"id":"f3","account":"a2","amount":800,"date":"2026-03-10","payee":"p_ret","category":"c_food"}""",
            """{"id":"f4","account":"a2","amount":200,"date":"2026-03-25","payee":"p_other","category":"c_food"}""",
            """{"id":"f5","account":"a3","amount":300,"date":"2026-03-20","payee":"p_two","category":"c_food"}""",
            """{"id":"f6","account":"a4","amount":100,"date":"2026-03-28","payee":"p_zero","category":"c_food"}""",
            """{"id":"f7","account":"a4","amount":-100,"date":"2026-03-29","payee":"p_zero","category":"c_food"}""",
        ),
        listOf(
            """{"id":"c_food","name":"Food","group_id":"g_every"}""",
            """{"id":"c_salary","name":"Salary","group_id":"g_inc","is_income":true}""",
            """{"id":"c_bonus","name":"Bonus","group_id":"g_inc","is_income":true}""",
        ),
        listOf(
            """{"id":"p_shop","name":"Shop"}""",
            """{"id":"p_other","name":"Other shop"}""",
            """{"id":"p_ret","name":"Returns desk"}""",
            """{"id":"p_two","name":"Shop two"}""",
            """{"id":"p_zero","name":"Zero payee"}""",
            """{"id":"p_work","name":"Work"}""",
            """{"id":"p_boss","name":"Boss"}""",
            """{"id":"p_hr","name":"HR"}""",
            """{"id":"p_hr2","name":"HR two"}""",
            """{"id":"p_blank","name":""}""",
        ),
        CHAIN_ACCOUNTS + """{"id":"a4","name":"Wallet","offbudget":false}""",
    )
