package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Actual 26.11's fixtures, replayed with its rules. Delete with [Legacy2611]. */
class GoalTemplateParity2611Test : GoalTemplateParity(ActualRelease.ACTUAL_26_11)

/** What 26.11 did differently. Delete with [Legacy2611]. */
class Legacy2611Test {
    private val actual2611 = GoalTemplateParity2611Test()

    @Test
    fun aPassedTargetStopsTheRun() {
        val preview = actual2611.fixture("errors").engine().preview("2026-11", force = false)
        assertTrue(preview.errors.any { it.startsWith("Past: ") })
        assertEquals(emptyList(), preview.warnings)
    }

    @Test
    fun theGrammarHasNegativeTargetsAndNoWeeklyAverages() {
        assertEquals("error", goalTemplatesFromNote("#template average 4 weeks on Friday", ActualRelease.ACTUAL_26_11).single().type)
        assertEquals(-100.0, goalTemplatesFromNote("#template -100 by 2027-01", ActualRelease.ACTUAL_26_11).single().amount)
    }

    @Test
    fun aScheduleWithoutItsRuleOrAmountIsReported() {
        val f = actual2611.fixture("editor")
        val rule = f.db.first("SELECT rule FROM schedules WHERE name = 'Phone bill'")!!["rule"]
        f.db.execute("UPDATE rules SET conditions = ? WHERE id = ?", """[{"op":"isapprox","field":"date","value":"2026-12-10"}]""", rule)
        assertEquals("Schedule Phone bill has no amount", assertFailsWith<GoalTemplateException> { phonePreview(f) }.message)
        f.db.execute("DELETE FROM rules WHERE id = ?", rule)
        assertEquals("Schedule Phone bill has no rule", assertFailsWith<GoalTemplateException> { phonePreview(f) }.message)
    }

    @Test
    fun aScheduleWithoutADateAddsNothing() {
        val f = actual2611.fixture("editor")
        val rule = f.db.first("SELECT rule FROM schedules WHERE name = 'Phone bill'")!!["rule"]
        f.db.execute("UPDATE rules SET conditions = ? WHERE id = ?", """[{"op":"is","field":"amount","value":-4500}]""", rule)
        assertEquals(0L, phonePreview(f).values.single().budgeted)
    }

    @Test
    fun aYearlyScheduleIsSpreadOverItsYear() {
        val f = actual2611.fixture("editor")
        val rule = f.db.first("SELECT rule FROM schedules WHERE name = 'Phone bill'")!!["rule"]
        f.db.execute(
            "UPDATE rules SET conditions = ? WHERE id = ?",
            """[{"op":"isapprox","field":"date","value":{"frequency":"yearly","start":"2027-05-20","interval":1,"endMode":"never"}},""" +
                """{"op":"is","field":"amount","value":-1200}]""",
            rule,
        )
        f.edits.setBudgetAmount(f.id("Phone"), "2026-10", 100_000)
        assertEquals(100L, phonePreview(f).values.single().budgeted)
    }
}
