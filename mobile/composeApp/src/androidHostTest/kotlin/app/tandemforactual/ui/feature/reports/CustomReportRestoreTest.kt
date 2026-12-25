package app.tandemforactual.ui.feature.reports

import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.ReportGrouping
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomReportRestoreTest {
    private val saved = CustomReport("spending", "Monthly spending")
    private val edited = saved.copy(grouping = ReportGrouping.PAYEE, name = "Spending by payee")

    private fun restored(
        base: CustomReport,
        draft: CustomReport,
    ) = RestoredReport.decode(listOf(draft.id, base.toJson().toString(), draft.toJson().toString()))

    @Test
    fun anEditedReportComesBackWhileTheSavedOneIsUnchanged() {
        val restored = restored(saved, edited)

        assertEquals(edited.grouping, restored.draftOr("spending", saved, saved).grouping)
        assertFalse(restored.changedElsewhere("spending", saved))
    }

    @Test
    fun aReportChangedOnAnotherDeviceStartsAfresh() {
        val restored = restored(saved, edited)
        val other = saved.copy(name = "Spending, all accounts")

        assertEquals(other, restored.draftOr("spending", other, other))
        assertTrue(restored.changedElsewhere("spending", other))
    }

    @Test
    fun aRestoredEditOfAnotherReportIsIgnored() {
        val restored = restored(saved, edited)

        assertEquals(saved, restored.draftOr("other-report", saved, saved))
        assertFalse(restored.changedElsewhere("other-report", saved))
    }

    @Test
    fun aNewReportComesBack() {
        val blank = CustomReport("", "")
        val draft = blank.copy(name = "Eating out")

        assertEquals("Eating out", restored(blank, draft).draftOr("", null, blank).name)
    }

    @Test
    fun malformedValuesGiveNothing() {
        assertNull(RestoredReport.decode(listOf("spending", "{not json", "{}")))
        assertNull(RestoredReport.decode(listOf("spending")))
        assertNotNull(RestoredReport.decode(listOf("spending", "{}", "{}")))
    }
}
