package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateStatus
import app.tandemforactual.data.actual.goalTemplatesFromNote
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_category_templates_none
import app.tandemforactual.ui.generated.resources.budget_templates_set_in_actual
import app.tandemforactual.ui.generated.resources.budget_templates_unreadable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShownTemplatesTest {
    private val note = "Groceries\n#template 25"

    private fun status(
        setInActual: Boolean,
        vararg templates: GoalTemplate,
    ) = GoalTemplateStatus(templates.toList(), null, null, false, emptyList(), setInActual)

    @Test
    fun templatesInTheNoteCanChangeHere() {
        val shown = shownTemplates(note, status(false), checked = true)
        assertEquals(goalTemplatesFromNote(note), shown.templates)
        assertTrue(shown.editable)
        assertNull(shown.message)
        val none = shownTemplates("Groceries", status(false), checked = true)
        assertTrue(none.editable)
        assertEquals(Res.string.budget_category_templates_none, none.message)
    }

    @Test
    fun templatesSetInActualAreShownInsteadOfTheNoteAndCannotChangeHere() {
        val refill = GoalTemplate("refill")
        for (text in listOf(note, "")) {
            val shown = shownTemplates(text, status(true, refill), checked = true)
            assertEquals(listOf(refill), shown.templates)
            assertFalse(shown.editable)
            assertEquals(Res.string.budget_templates_set_in_actual, shown.message)
        }
        assertEquals(Res.string.budget_templates_set_in_actual, shownTemplates("", status(true), checked = true).message)
    }

    @Test
    fun nothingCanChangeUntilTandemKnowsWhereTheTemplatesAre() {
        val checking = shownTemplates("", null, checked = false)
        assertFalse(checking.editable)
        assertNull(checking.message)
        val failed = shownTemplates(note, null, checked = true)
        assertEquals(goalTemplatesFromNote(note), failed.templates)
        assertFalse(failed.editable)
        assertEquals(Res.string.budget_templates_unreadable, failed.message)
    }
}
