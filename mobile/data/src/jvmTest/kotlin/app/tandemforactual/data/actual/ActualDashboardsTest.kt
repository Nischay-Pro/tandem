package app.tandemforactual.data.actual

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

class ActualDashboardsTest {
    private fun fixtureDb(): ActualDatabase {
        val entries = ZipArchive.read(checkNotNull(javaClass.getResource("/actual/parity-envelope/budget.zip")).readBytes())
        val file = File.createTempFile("actual-dashboards", ".sqlite").apply { writeBytes(entries.getValue("db.sqlite")) }
        file.deleteOnExit()
        return ActualDatabase(BundledSQLiteDriver().open(file.path))
    }

    @Test
    fun readsDashboardPagesAndTheirCardsInLayoutOrder() {
        val db = fixtureDb()
        db.execute("DROP TABLE IF EXISTS dashboard")
        db.execute("DROP TABLE IF EXISTS dashboard_pages")
        assertTrue(ActualBudgetReader(db).read("2026-11-21").records.none { it.type.startsWith("dashboard") })

        db.execute("CREATE TABLE dashboard_pages (id TEXT PRIMARY KEY, name TEXT, tombstone INTEGER DEFAULT 0)")
        db.execute(
            "CREATE TABLE dashboard (id TEXT PRIMARY KEY, type TEXT, width INTEGER, height INTEGER, x INTEGER, y INTEGER, " +
                "meta TEXT, tombstone INTEGER DEFAULT 0, dashboard_page_id TEXT)",
        )
        db.execute("INSERT INTO dashboard_pages (id, name, tombstone) VALUES ('main', 'Main', 0), ('old', 'Old', 1)")
        db.execute(
            "INSERT INTO dashboard (id, type, width, height, x, y, meta, tombstone, dashboard_page_id) VALUES " +
                "('worth', 'net-worth-card', 6, 2, 0, 2, NULL, 0, 'main'), " +
                "('note', 'markdown-card', 4, 2, 0, 0, '{\"content\":\"## Tips\"}', 0, 'main'), " +
                "('gone', 'summary-card', 3, 2, 3, 0, NULL, 1, 'main'), " +
                "('sum', 'formula-card', 3, 2, 0, 9, '{\"formula\":\"=1\"}', 0, 'main')",
        )
        val records = ActualBudgetReader(db).read("2026-11-21").records
        assertEquals(listOf("Main"), records.filter { it.type == "dashboard-page" }.map { (it.body["name"] as JsonPrimitive).content })
        val cards = records.filter { it.type == "dashboard-card" }
        assertEquals(listOf("note", "worth"), cards.map { it.id })
        assertEquals(JsonPrimitive("main"), cards.first().body["page"])
        assertEquals(JsonPrimitive("{\"content\":\"## Tips\"}"), cards.first().body["meta"])
        assertEquals(JsonPrimitive(6L), cards.last().body["width"])

        db.execute("INSERT OR REPLACE INTO preferences (id, value) VALUES ('flags.formulaMode', 'true')")
        val withFormulas = ActualBudgetReader(db).read("2026-11-21").records.filter { it.type == "dashboard-card" }
        assertEquals(listOf("note", "worth", "sum"), withFormulas.map { it.id })
    }
}
