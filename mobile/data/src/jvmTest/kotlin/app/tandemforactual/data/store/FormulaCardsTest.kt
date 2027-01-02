package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.data.counting.CountingCurrency
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.counting.CountingWindow
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.flow.sankeyCard
import app.tandemforactual.data.flow.sankeyCardMeta
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.formula.FormulaErrorType
import app.tandemforactual.data.formula.FormulaNumberFormat
import app.tandemforactual.data.formula.FormulaOutcome
import app.tandemforactual.data.formula.FormulaValue
import app.tandemforactual.data.queued.QueuedBudgetEdit
import app.tandemforactual.data.queued.QueuedEditKind
import app.tandemforactual.data.queued.WaitingEdits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class FormulaCardsTest {
    private val format = formulaNumberFormat(null)

    private fun meta(json: String?) = formulaCardMeta(json?.let { Json.parseToJsonElement(it) as JsonObject })

    @Test
    fun cardSettingsFallBackToActualsDefaults() {
        assertEquals(FormulaCardMeta("", "=SUM(1, 2, 3)", "", true, null, null), meta(null))
        assertEquals(32.0, meta("""{"fontSizeMode":"static","staticFontSize":0}""").staticFontSize)
        val saved =
            meta("""{"formula":"=1","colorFormula":"=2","showTitle":false,"fontSizeMode":"static","staticFontSize":20,"queries":{}}""")
        assertEquals(FormulaCardMeta("", "=1", "=2", false, 20.0, JsonObject(emptyMap())), saved)
        assertNull(meta("""{"fontSizeMode":"dynamic","staticFontSize":20}""").staticFontSize)
    }

    @Test
    fun staticFontSizesKeepActualsPositiveValues() {
        fun size(saved: String) = meta("""{"fontSizeMode":"static","staticFontSize":$saved}""").staticFontSize

        assertEquals(32.0, size("-12"))
        assertEquals(32.0, size("\"NaN\""))
        assertEquals(32.0, size("\"Infinity\""))
        assertEquals(32.0, size("\"big\""))
        assertEquals(0.5, size("0.5"))
        assertEquals(1e9, size("1e9"))
    }

    @Test
    fun aQueryFilterTandemDoesNotKnowShowsNoResultAndPicksNoColour() {
        val budget = FormulaBudget(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "2026-03-20")
        for (condition in listOf(""""field":"account_type","op":"is"""", """"field":"account","op":"soundsLike"""")) {
            val queries = """"queries":{"q":{"conditions":[{$condition,"value":"x"}]}}"""
            val used = evaluateFormulaCard(meta("""{"formula":"=IFERROR(QUERY(\"q\"),0)",$queries}"""), budget, format)
            assertEquals(FormulaCardResult(FormulaOutcome.UnsupportedFilter, null), used, condition)
            val coloured = evaluateFormulaCard(meta("""{"formula":"=1","colorFormula":"=QUERY(\"q\")",$queries}"""), budget, format)
            assertEquals(FormulaCardResult(FormulaOutcome.Value(FormulaValue.Number(1.0)), null), coloured, condition)
        }
    }

    @Test
    fun cardsReadTheBudgetOnThisDevice() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                val records =
                    listOf(
                        "transaction" to """{"id":"t1","account":"a1","amount":-1250,"date":"2026-03-10","category":"c1"}""",
                        "category" to """{"id":"c1","name":"Food","group_id":"g1"}""",
                        "category-group" to """{"id":"g1","name":"Everyday"}""",
                        "payee" to """{"id":"p1","name":"Cafe"}""",
                        "account" to """{"id":"a1","name":"Checking"}""",
                        "budget-month" to """{"id":"2026-03","month":"2026-03"}""",
                    )
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records = records.mapIndexed { i, (type, body) -> RemoteBudgetRecord("budget", type, "r$i", "v$i", body, "g") },
                )
                val budget = repository.readFormulaBudget("budget", "2026-03-20", WaitingEdits(), ActualRelease.newest)
                val card = meta("""{"formula":"=QUERY(\"all\")+BALANCE_OF(\"Checking\")","queries":{"all":{}}}""")
                assertEquals(FormulaOutcome.Value(FormulaValue.Number(-25.0)), evaluateFormulaCard(card, budget, format).outcome)
            } finally {
                database.close()
            }
        }

    @Test
    fun cardsReadAQueuedCategoryDeleteAsSynced() =
        runBlocking {
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val repository = LocalBudgetRepository(database) { 1L }
                val records =
                    listOf(
                        "transaction" to """{"id":"t1","account":"a1","amount":-1250,"date":"2026-03-10","category":"c1"}""",
                        "transaction" to """{"id":"t2","account":"a1","amount":-60738,"date":"2026-03-12","category":"c2"}""",
                        "category" to """{"id":"c1","name":"Holiday travel","group_id":"g1"}""",
                        "category" to """{"id":"c2","name":"Gifts","group_id":"g2"}""",
                        "category-group" to """{"id":"g1","name":"Everyday"}""",
                        "category-group" to """{"id":"g2","name":"Fun"}""",
                        "account" to """{"id":"a1","name":"Checking"}""",
                        "budget-month" to
                            """{"id":"2026-03","month":"2026-03","categoryGroups":[""" +
                            """{"id":"g1","categories":[{"id":"c1","budgeted":229400}]},{"id":"g2","categories":[{"id":"c2","budgeted":5000}]}]}""",
                    )
                repository.applyFullSnapshot(
                    budgetId = "budget",
                    generation = "g",
                    cursor = "1",
                    expectedCheckpoint = null,
                    records = records.mapIndexed { i, (type, body) -> RemoteBudgetRecord("budget", type, "r$i", "v$i", body, "g") },
                )
                val deletes =
                    WaitingEdits(
                        listOf(delete("c2", "c1"), QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY_GROUP, "g2", null, null, "group")),
                        mapOf("c1" to "g1", "c2" to "g2"),
                    )
                val budget = repository.readFormulaBudget("budget", "2026-03-20", deletes, ActualRelease.newest)
                val march = CountingWindow("2026-03-01", "2026-03-31", soFar = false)
                val flows = Counting.flows(budget.forCounting(emptyMap()), march, CountingCurrency("USD", emptyList()), CountingOptions())
                assertEquals(mapOf("c1" to 61_988L), flows.spendingByCategory)
                assertEquals(listOf("c1"), budget.categories.map { (it["id"] as JsonPrimitive).content })
                assertEquals<Map<String?, String?>>(mapOf("g1" to "Everyday"), budget.groupNames)
                assertEquals(
                    """[{"id":"g1","categories":[{"id":"c1","budgeted":234400,"activity":0,"balance":234400}]},""" +
                        """{"id":"g2","categories":[]}]""",
                    budget.monthRecords.single()["categoryGroups"].toString(),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun budgetQueriesAndTheBudgetedSankeyReadAQueuedDeleteAsSynced() =
        runBlocking {
            val records =
                listOf(
                    "category" to """{"id":"c1","name":"Holiday travel","group_id":"g1"}""",
                    "category" to """{"id":"c2","name":"Gifts","group_id":"g1"}""",
                    "category" to """{"id":"c3","name":"Salary","group_id":"g3","is_income":true}""",
                    "category" to """{"id":"c4","name":"Bonus","group_id":"g3","is_income":true}""",
                    "category-group" to """{"id":"g1","name":"Fun"}""",
                    "category-group" to """{"id":"g3","name":"Income","is_income":true}""",
                    "budget-month" to
                        """{"id":"2026-03","month":"2026-03","toBudget":0,"categoryGroups":[{"id":"g1","categories":[""" +
                        """{"id":"c1","budgeted":229400,"spent":-18400,"balance":211000},""" +
                        """{"id":"c2","budgeted":5000,"spent":-60738,"balance":-55738}]},""" +
                        """{"id":"g3","is_income":true,"categories":[{"id":"c3","received":300000},{"id":"c4","received":50000}]}]}""",
                )
            val deletes =
                WaitingEdits(listOf(delete("c2", "c1"), delete("c4", "c3")), mapOf("c1" to "g1", "c2" to "g1", "c3" to "g3", "c4" to "g3"))
            withStoredBudget(records.mapIndexed { i, (type, body) -> storedRecord(type, "r$i", body) }) { repository ->
                val budget = repository.readFormulaBudget("budget", "2026-03-20", deletes, ActualRelease.newest)

                fun query(dimension: String): Double {
                    val card = meta("""{"formula":"=BUDGET_QUERY(\"$dimension\",\"c1\",\"2026-03\",\"2026-03\")"}""")
                    val outcome = evaluateFormulaCard(card, budget, format).outcome as FormulaOutcome.Value
                    return (outcome.value as FormulaValue.Number).value
                }
                assertEquals(-791.38, query("spent"), CENT)
                assertEquals(1_552.62, query("balance_end"), CENT)
                val sankey = sankeyCardMeta(Json.parseToJsonElement(SANKEY) as JsonObject)
                val links = sankeyCard(sankey, budget, 20, ActualRelease.ACTUAL_26_12).flow!!.links
                assertEquals(350_000L, links.single { it.from == "category:c3" }.amount)
                assertEquals(234_400L, links.single { it.to == "category:c1" }.amount)
            }
        }

    @Test
    fun colourFormulasReadTheResultAndThemeColours() {
        val budget = app.tandemforactual.data.formula.TEST_BUDGET

        fun color(
            formula: String,
            colorFormula: String,
        ) = evaluateFormulaCard(FormulaCardMeta("", formula, colorFormula, true, null, null), budget, format).color
        assertNull(color("=5", ""))
        assertEquals("theme:noticeText", color("=5", "=IF(RESULT>0, theme_noticeText, \"#ff0000\")"))
        assertEquals("hi", color("=\"hi\"", "=RESULT"))
        assertEquals("true", color("=TRUE()", "=RESULT"))
        assertEquals("1", color("=1/0", "=RESULT+1"))
        assertNull(color("=0", "=RESULT"))
        assertEquals("true", color("=1", "=TRUE()"))
        assertNull(color("=1", "=FALSE()"))
        assertNull(color("=1", "=\"\""))
        assertNull(color("=1", "=1/0"))
        assertNull(color("=1", "=other"))
        assertNull(color("=1", "=A1"))
        assertEquals(
            FormulaOutcome.Failed(FormulaErrorType.DIV_BY_ZERO),
            evaluateFormulaCard(FormulaCardMeta("", "=1/0", "", true, null, null), budget, format).outcome,
        )
        assertEquals(
            FormulaOutcome.Failed(FormulaErrorType.NAME),
            evaluateFormulaCard(FormulaCardMeta("", "=RESULT", "", true, null, null), budget, format).outcome,
        )
    }

    @Test
    fun numberFormatsComeFromTheBudgetsSettings() {
        assertEquals(FormulaNumberFormat(2, ",", ".", "$", 2, symbolAfter = false, spaceBetween = false), format)

        fun settings(
            numberFormat: String?,
            hideFraction: Boolean = false,
        ) = BudgetDisplaySettings("EUR", "€", 2, numberFormat, hideFraction, "after", true)
        assertEquals(
            FormulaNumberFormat(2, ".", ",", "€", 2, symbolAfter = true, spaceBetween = true),
            formulaNumberFormat(settings("dot-comma")),
        )
        assertEquals(" " to ",", formulaNumberFormat(settings("space-comma")).let { it.thousandsSeparator to it.decimalSeparator })
        assertEquals("’" to ".", formulaNumberFormat(settings("apostrophe-dot")).let { it.thousandsSeparator to it.decimalSeparator })
        assertEquals("," to ".", formulaNumberFormat(settings("comma-dot-in")).let { it.thousandsSeparator to it.decimalSeparator })
        assertEquals(0, formulaNumberFormat(settings("comma-dot", hideFraction = true)).decimals)
    }

    private fun delete(
        category: String,
        transferTo: String,
    ) = QueuedBudgetEdit(QueuedEditKind.DELETE_CATEGORY, category, transferTo, null, "delete:$category")

    @Test
    fun recordsStreamedFromOneStatementComeInTheOrderOfAWholeRead() =
        runBlocking {
            val records = (1..7).map { i -> "transaction" to """{"id":"t$i","account":"a1","amount":-$i,"date":"2026-03-${10 - i % 3}"}""" }
            withStoredBudget(records.mapIndexed { i, (type, body) -> storedRecord(type, "r$i", body) }) { repository ->
                val read = mutableListOf<VisibleRecord>()
                repository.forEachVisibleRecord("budget", "transaction") { read += it }
                val whole = repository.findRecords("budget", "transaction")

                assertEquals(whole.map { it.recordId }, read.map { it.recordId })
                assertEquals(whole.map { it.remoteJson }, read.map { it.remoteJson })
                assertEquals(whole.map { it.localJson }, read.map { it.localJson })
                assertEquals(whole.map { it.isParent }, read.map { it.isParent })
                assertEquals(whole.map { it.transfer }, read.map { it.transfer })
                read.clear()
                repository.forEachVisibleRecord("budget", "category") { read += it }
                assertEquals(emptyList(), read.map { it.recordId })
            }
        }

    private companion object {
        const val CENT = 0.001
        const val SANKEY = """{"mode":"budgeted","timeFrame":{"start":"2026-03","end":"2026-03","mode":"static"}}"""
    }
}
