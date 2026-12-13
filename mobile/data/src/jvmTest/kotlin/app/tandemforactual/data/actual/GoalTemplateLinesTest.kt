package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class GoalTemplateLinesTest {
    private val parity = GoalTemplateParityTest()

    @Test
    fun linesAreWrittenAsActualRendersThem() {
        val path = "/actual/goal-templates/${parity.folder}/actual-golden.json"
        val golden = Json.parseToJsonElement(checkNotNull(javaClass.getResource(path)).readText()).jsonObject
        val problems =
            golden.getValue("lines").jsonArray.map { it.jsonObject }.filter { it["rendered"] != null }.mapNotNull { entry ->
                val template = GoalTemplate.fromJson(entry.getValue("template") as JsonObject)
                val expected = entry.getValue("rendered").jsonPrimitive.content
                val written = goalTemplateLine(template)
                if (written == expected) null else """$template: Actual "$expected", Tandem "$written""""
            }
        assertEquals(emptyList(), problems)
        assertNull(goalTemplateLine(GoalTemplate("error", directive = "error")))
    }

    @Test
    fun templateLinesAreAddedAndRemovedWithoutTouchingTheRest() {
        assertEquals("#template 10", noteWithTemplateLine(" ", "#template 10"))
        assertEquals("Rent\n#template 10", noteWithTemplateLine("Rent\n\n", "#template 10"))
        val note = listOf("Rent for the flat", "#template 1200", "Paid on the 1st #goal 50", "#template up to 10").joinToString("\n")
        assertEquals("Rent for the flat\n#template 1200\n#template up to 10", noteWithoutTemplateLine(note, 1))
        assertEquals("Rent for the flat\nPaid on the 1st #goal 50\n#template up to 10", noteWithoutTemplateLine(note, 0))
    }

    @Test
    fun removingARowFromTheNotesTemplatesRemovesThatTemplate() {
        val note =
            listOf("Rent for the flat", "#template 1200", "#template nonsense", "Paid on the 1st #goal 50", "#template up to 10")
                .joinToString("\n")
        val rows = goalTemplatesFromNote(note).map { it.copy(description = null) }
        assertEquals(4, rows.size)
        rows.indices.forEach { index ->
            assertEquals(
                rows.filterIndexed { other, _ -> other != index },
                goalTemplatesFromNote(noteWithoutTemplateLine(note, index)).map { it.copy(description = null) },
            )
        }
    }

    @Test
    fun statusComesFromTheTemplatesUntilActualHasAGoal() {
        val f = parity.fixture("envelope")
        val rent = f.engine().status("2026-09", f.id("Rent"))
        assertEquals(120_000L, rent.needed)
        assertEquals(120_000L, rent.goal)
        assertEquals(120_000L, rent.shortfall(budgeted = 0, balance = 0))
        assertEquals(0L, rent.shortfall(budgeted = 130_000, balance = 0))
        f.apply("2026-09", force = false)
        val emergency = f.engine().status("2026-09", f.id("Emergency"))
        assertEquals(true, emergency.longGoal)
        assertEquals(400_000L, emergency.shortfall(budgeted = 0, balance = 100_000))
        val bonus = f.engine().status("2026-09", f.id("Bonus"))
        assertEquals(emptyList(), bonus.templates)
        assertNull(bonus.shortfall(0, 0))
    }
}
