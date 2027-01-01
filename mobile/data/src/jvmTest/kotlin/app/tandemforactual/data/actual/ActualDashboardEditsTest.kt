package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.draft
import app.tandemforactual.data.store.formulaCardMeta
import app.tandemforactual.data.store.newFormulaQuery
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class ActualDashboardEditsTest {
    private val page = "4187165f-8df3-4db9-bb72-af47f2318908"

    private class Budget(
        val db: ActualDatabase,
        val writer: ActualWriter,
        val edits: ActualBudgetEdits,
    ) {
        fun card(id: String) = db.first("SELECT * FROM dashboard WHERE id = ?", id)!!

        fun rejects(
            message: String,
            block: ActualBudgetEdits.() -> Unit,
        ) = assertEquals(message, assertFailsWith<ActualEditException> { edits.block() }.message)
    }

    private fun budget(): Budget {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file = File.createTempFile("actual-dashboard", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        file.deleteOnExit()
        val db = ActualDatabase(BundledSQLiteDriver().open(file.path))
        val store = ActualMessageStore(db)
        val clock = store.loadClock()
        store.resetNode(clock)
        var now = System.currentTimeMillis()
        val writer = ActualWriter(store, clock, { (now + 1_000).also { now = it } }) { UUID.randomUUID().toString() }
        return Budget(db, writer, ActualBudgetEdits(writer, { "2026-11-21" }))
    }

    private val draft = FormulaCardDraft(" Spent ", "=QUERY(\"food\")", listOf(newFormulaQuery("food", "2026-11-21")))

    @Test
    fun addsFormulaCardsAfterThePageLastCardAsActualDoes() {
        val b = budget()
        val first = b.edits.addFormulaCard(page, draft)
        val card = b.card(first)
        assertEquals("formula-card", card["type"])
        assertEquals(listOf(4L, 2L, 0L, 12L), listOf(card["width"], card["height"], card["x"], card["y"]))
        assertEquals(page, card["dashboard_page_id"])
        assertEquals(0L, card["tombstone"])
        assertEquals(
            """{"name":"Spent","formula":"=QUERY(\"food\")","queries":{"food":{"conditions":[],"conditionsOp":"and",""" +
                """"timeFrame":{"start":"2026-11-01","end":"2026-11-21","mode":"sliding-window"}}}}""",
            card["meta"],
        )
        val second = b.card(b.edits.addFormulaCard(page, draft.copy(name = "")))
        assertEquals(listOf(4L, 12L), listOf(second["x"], second["y"]))
        assertTrue((second["meta"] as String).startsWith("""{"formula":"=QUERY(\"food\")","queries":{"food":"""))
        val third = b.card(b.edits.addFormulaCard(page, draft))
        assertEquals(listOf(8L, 12L), listOf(third["x"], third["y"]))
        val fourth = b.card(b.edits.addFormulaCard(page, draft))
        assertEquals(listOf(0L, 14L), listOf(fourth["x"], fourth["y"]))

        b.db.execute("INSERT INTO dashboard_pages (id, name, tombstone) VALUES ('empty', 'Empty', 0), ('old', 'Old', 1)")
        val alone = b.card(b.edits.addFormulaCard("empty", draft))
        assertEquals(listOf(0L, 0L), listOf(alone["x"], alone["y"]))
        b.rejects("Choose a dashboard in this budget") { addFormulaCard("old", draft) }
        b.rejects("Choose a dashboard in this budget") { addFormulaCard("", draft) }
    }

    @Test
    fun savesKeepActualsOtherSettingsAndUndoPutsThemBack() {
        val b = budget()
        val id = b.edits.addFormulaCard(page, draft)
        val saved = """{"name":"Old","formula":"=1","colorFormula":"=\"#f00\"","fontSize":20,"queriesVersion":2}"""
        b.db.execute("UPDATE dashboard SET meta = ? WHERE id = ?", saved, id)
        val previous = b.edits.saveFormulaCard(id, FormulaCardDraft("", "=2", emptyList()))
        assertEquals(saved, previous)
        assertEquals("""{"formula":"=2","colorFormula":"=\"#f00\"","fontSize":20,"queriesVersion":2,"queries":{}}""", b.card(id)["meta"])
        b.edits.restoreDashboardCardMeta(id, previous)
        assertEquals(saved, b.card(id)["meta"])

        b.db.execute("UPDATE dashboard SET meta = NULL WHERE id = ?", id)
        assertNull(b.edits.saveFormulaCard(id, FormulaCardDraft("New", "=3", emptyList())))
        assertEquals("""{"name":"New","formula":"=3","queries":{}}""", b.card(id)["meta"])
        b.db.execute("UPDATE dashboard SET meta = 'not json' WHERE id = ?", id)
        b.edits.saveFormulaCard(id, FormulaCardDraft("", "=4", emptyList()))
        assertEquals("""{"formula":"=4","queries":{}}""", b.card(id)["meta"])
        b.rejects("Choose a card on this dashboard") { saveFormulaCard("missing", draft) }
        b.rejects("Choose a card on this dashboard") { restoreDashboardCardMeta("missing", null) }
    }

    @Test
    fun savesKeepWhatTandemDoesNotKnowInsideTheSettingsAndQueries() {
        val b = budget()
        val id = b.edits.addFormulaCard(page, draft)
        val saved =
            """{"formula":"=1","later":{"a":[1.5,null]},"queries":{"food":{"conditions":[{"op":"new"}],"sortBy":"x",""" +
                """"timeFrame":{"mode":"sliding-window","start":"2026-01-01","end":"2026-02-01","step":2}},"next":[1],"off":null}}"""
        b.db.execute("UPDATE dashboard SET meta = ? WHERE id = ?", saved, id)
        val read = formulaCardMeta(Json.parseToJsonElement(saved) as JsonObject).draft()
        val moved = read.queries.map { it.withDates("2026-03-01", "2026-04-01").withMatchesAny(true) }

        b.edits.saveFormulaCard(id, read.copy(formula = "=2", queries = moved))

        assertEquals(
            """{"formula":"=2","later":{"a":[1.5,null]},"queries":{"next":[1],"off":null,"food":{"conditions":[{"op":"new"}],""" +
                """"sortBy":"x","timeFrame":{"mode":"sliding-window","start":"2026-03-01","end":"2026-04-01","step":2},""" +
                """"conditionsOp":"or"}}}""",
            b.card(id)["meta"],
        )
    }

    @Test
    fun deletesAndRestoresCardsAndHistoryCountsANewCardAsAdded() {
        val b = budget()
        val id = b.edits.addFormulaCard(page, draft)
        val history = ActualChangeHistory(b.writer)
        assertTrue(
            history
                .recent(1)
                .single()
                .rows
                .single()
                .created,
        )
        b.rejects("Choose a card on this dashboard") { restoreDashboardCard(id) }
        b.edits.deleteDashboardCard(id)
        assertEquals(1L, b.card(id)["tombstone"])
        assertTrue(
            history
                .recent(1)
                .single()
                .rows
                .single()
                .deleted,
        )
        b.rejects("Choose a card on this dashboard") { deleteDashboardCard(id) }
        b.edits.restoreDashboardCard(id)
        assertEquals(0L, b.card(id)["tombstone"])
        history.undo(history.recent(3).last())
        assertEquals(1L, b.card(id)["tombstone"])
    }

    @Test
    fun budgetsWithoutDashboardsAreRefused() {
        val b = budget()
        b.db.execute("DROP TABLE dashboard")
        val message = "Open this budget in Actual once to start using dashboards"
        b.rejects(message) { addFormulaCard(page, draft) }
        b.rejects(message) { saveFormulaCard("card", draft) }
        b.rejects(message) { restoreDashboardCardMeta("card", null) }
        b.rejects(message) { deleteDashboardCard("card") }
        b.rejects(message) { restoreDashboardCard("card") }
    }
}
