package app.tandemforactual.data.store

import app.tandemforactual.data.formula.FormulaActualFunctions
import app.tandemforactual.data.formula.FormulaFunctions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class FormulaCardDraftsTest {
    private fun meta(json: String) = formulaCardMeta(Json.parseToJsonElement(json) as JsonObject)

    @Test
    fun aLiveRangeIsEditedAsTheDaysItCoversToday() {
        val saved = newFormulaQuery("food", "2026-01-10").withDates("2026-01-15", "2026-03-02")

        assertEquals("2027-01-01" to "2027-03-31", saved.datesOn("2027-03-05"))
        assertEquals("2026-01-15" to "2026-03-02", saved.withMode(FormulaTimeFrameMode.STATIC, "2027-03-05").datesOn("2027-03-05"))
        assertEquals(null to null, FormulaQuery("bare", JsonObject(emptyMap())).datesOn("2027-03-05"))
    }

    @Test
    fun newQueriesMatchActualsQueryManager() {
        val query = newFormulaQuery(" food ", "2026-11-21")
        assertEquals("food", query.name)
        assertEquals(FormulaTimeFrameMode.SLIDING_WINDOW, query.mode)
        assertEquals("2026-11-01" to "2026-11-21", query.start to query.end)
        assertEquals(0, query.filterCount)
        assertFalse(query.matchesAny)
        assertTrue(query.withMatchesAny(true).matchesAny)
        assertFalse(query.withMatchesAny(true).withMatchesAny(false).matchesAny)
    }

    @Test
    fun timeFramesKeepTheirDatesAndGainActualsWhenMissing() {
        val bare = FormulaQuery("all", JsonObject(emptyMap()))
        assertNull(bare.mode)
        assertNull(bare.start)
        val yearly = bare.withMode(FormulaTimeFrameMode.YEAR_TO_DATE, "2026-11-21")
        assertEquals("""{"timeFrame":{"start":"2026-11-01","end":"2026-11-21","mode":"yearToDate"}}""", yearly.body.toString())
        assertFalse(FormulaTimeFrameMode.YEAR_TO_DATE.usesDates)
        assertTrue(FormulaTimeFrameMode.STATIC.usesDates)
        assertTrue(FormulaTimeFrameMode.SLIDING_WINDOW.usesDates)
        val fixed = yearly.withMode(FormulaTimeFrameMode.STATIC, "2027-01-05").withDates("2026-01-01", "2026-06-30")
        assertEquals(FormulaTimeFrameMode.STATIC, fixed.mode)
        assertEquals("2026-01-01" to "2026-06-30", fixed.start to fixed.end)
        assertEquals(FormulaTimeFrameMode.SLIDING_WINDOW, bare.withDates("2026-01-01", "2026-02-01").mode)
        assertNull(FormulaQuery("odd", Json.parseToJsonElement("""{"timeFrame":{"mode":"someday"}}""") as JsonObject).mode)
        val filtered = FormulaQuery("f", Json.parseToJsonElement("""{"conditions":[{},{}],"conditionsOp":"or"}""") as JsonObject)
        assertEquals(2, filtered.filterCount)
        assertTrue(filtered.matchesAny)
    }

    @Test
    fun draftsComeFromTheCardAndPreviewOverIt() {
        val saved = meta("""{"name":"Spent","formula":"=QUERY(\"a\")","showTitle":false,"queries":{"a":{"conditions":[]},"b":1}}""")
        val draft = saved.draft()
        assertEquals("Spent", draft.name)
        assertEquals(listOf("a"), draft.queries.map { it.name })
        val preview = draft.copy(name = " Spent less ", formula = "=2").applyTo(saved)
        assertEquals("Spent less", preview.name)
        assertEquals("=2", preview.formula)
        assertFalse(preview.showTitle)
        assertEquals("""{"a":{"conditions":[]}}""", preview.queries.toString())
        assertEquals(FormulaCardDraft("", "=SUM(1, 2, 3)", emptyList()), newFormulaCardDraft())
        assertTrue(newFormulaCardDraft().applyTo(null).showTitle)
    }

    @Test
    fun theFunctionHelpOffersOnlyFunctionsTandemCalculates() {
        val known = FormulaFunctions.BUILT_IN.keys + FormulaActualFunctions.ALL.keys
        assertTrue(FORMULA_HELP_FUNCTIONS.isNotEmpty())
        assertTrue(FORMULA_HELP_FUNCTIONS.all { it in known })
    }
}
