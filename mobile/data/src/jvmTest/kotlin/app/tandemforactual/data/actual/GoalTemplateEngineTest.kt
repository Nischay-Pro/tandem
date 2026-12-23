package app.tandemforactual.data.actual

import app.tandemforactual.data.planning.TargetSnooze
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalTemplateEngineTest {
    private val parity = GoalTemplateParityTest()

    @Test
    fun aPreviewChangesNothing() {
        val f = parity.fixture("envelope")
        val before = f.cell("2026-09", "Rent")
        val preview = f.engine().preview("2026-09", force = false)
        assertEquals(26, preview.applied)
        assertEquals(120_000L, preview.values.first { it.categoryId == f.id("Rent") }.budgeted)
        assertEquals(before, f.cell("2026-09", "Rent"))
        val single = f.engine().preview("2026-09", force = true, listOf(f.id("Emergency")))
        assertEquals(listOf(GoalTemplateValues(f.id("Emergency"), 20_000, 500_000, true)), single.values)
    }

    @Test
    fun aNoteWaitingToSyncStandsInForTheOneActualHas() {
        val f = parity.fixture("envelope")
        val plain =
            f.db
                .query(
                    "SELECT id FROM categories WHERE tombstone = 0 AND is_income = 0 " +
                        "AND id NOT IN (SELECT id FROM notes WHERE lower(note) LIKE '%#template%' OR lower(note) LIKE '%#goal%')",
                ).first()["id"] as String
        val waiting = f.engine().preview("2026-09", force = false)
        assertEquals(26, waiting.applied)

        val added = GoalTemplateEngine(f.db, f.today, f.release, mapOf(plain to "#template 75")).preview("2026-09", force = false)
        assertEquals(27, added.applied)
        assertEquals(75_00L, added.values.first { it.categoryId == plain }.budgeted)

        val removed = GoalTemplateEngine(f.db, f.today, f.release, mapOf(f.id("Rent") to "")).preview("2026-09", force = false)
        assertEquals(25, removed.applied)
        assertTrue(removed.values.none { it.categoryId == f.id("Rent") })

        val replaced = GoalTemplateEngine(f.db, f.today, f.release, mapOf(f.id("Rent") to "#template 10")).preview("2026-09", force = false)
        assertEquals(10_00L, replaced.values.first { it.categoryId == f.id("Rent") }.budgeted)
    }

    @Test
    fun aPreviewReportsProblemsInsteadOfAmountsAndSkipsPassedTargets() {
        val preview = parity.fixture("errors").engine().preview("2026-11", force = false)
        assertEquals(0, preview.applied)
        assertTrue(preview.errors.any { it.startsWith("Ghost: ") })
        assertEquals(emptyList(), preview.values)
        assertTrue(preview.errors.none { it.startsWith("Past: ") })
        val warning = "Past: Ignoring 100 by 2026-01 because the target month has passed. You can remove it."
        assertEquals(listOf(warning), preview.warnings)
    }

    @Test
    fun anUnknownRepeatPeriodStopsTheRun() {
        val f = parity.fixture("editor")
        f.db.execute(
            "UPDATE categories SET goal_def = ? WHERE id = ?",
            """[{"type":"periodic","amount":5,"period":{"period":"fortnight","amount":1},"starting":"2026-01-01","priority":0,"directive":"template"}]""",
            f.id("Odd"),
        )
        val error = assertFailsWith<GoalTemplateException> { f.apply("2026-10", force = false) }
        assertEquals("Unrecognized periodic period: fortnight", error.message)
    }

    @Test
    fun aHugeRepeatIntervalBudgetsOnlyTheStartingMonth() {
        val f = parity.fixture("editor")

        fun budgeted(
            period: String,
            count: Long,
            month: String,
        ): Long? {
            f.db.execute(
                "UPDATE categories SET goal_def = ? WHERE id = ?",
                """[{"type":"periodic","amount":5,"period":{"period":"$period","amount":$count},"starting":"2026-10-01","priority":0,"directive":"template"}]""",
                f.id("Odd"),
            )
            return f
                .engine()
                .preview(month, force = true, listOf(f.id("Odd")))
                .values
                .singleOrNull()
                ?.budgeted
        }

        val once = budgeted("year", 1, "2026-10")
        assertTrue(once != null)
        assertEquals(once, budgeted("year", 300_000_000, "2026-10"))
        assertEquals(once, budgeted("month", 2_000_000_000, "2026-10"))
        assertEquals(once, budgeted("week", 2_000_000_000, "2026-10"))
        assertEquals(once, budgeted("day", 2_000_000_000, "2026-10"))
        assertEquals(budgeted("year", 1, "2026-11"), budgeted("year", 300_000_000, "2026-11"))
    }

    @Test
    fun aSnoozedTargetIsSkippedInItsMonthOnly() {
        val f = parity.fixture("envelope")
        val rent = f.id("Rent")
        val snoozes = listOf(TargetSnooze(rent, "2026-09"))
        val september = f.engine().preview("2026-09", force = false, skipped = TargetSnooze.snoozedIn(snoozes, "2026-09"))
        assertEquals(25, september.applied)
        assertTrue(september.values.none { it.categoryId == rent })
        val october = f.engine().preview("2026-10", force = false, skipped = TargetSnooze.snoozedIn(snoozes, "2026-10"))
        assertEquals(120_000L, october.values.first { it.categoryId == rent }.budgeted)

        val before = f.cell("2026-09", "Rent")
        assertEquals(25, f.apply("2026-09", force = false, skipped = setOf(rent)).applied)
        assertEquals(before, f.cell("2026-09", "Rent"))
        assertEquals(listOf(40_000L, 40_000L, null), f.cell("2026-09", "Groceries"))
        f.apply("2026-10", force = false)
        assertEquals(listOf(120_000L, 120_000L, null), f.cell("2026-10", "Rent"))
    }

    @Test
    fun aBadMonthIsRefused() {
        val error = assertFailsWith<ActualEditException> { parity.fixture("yen").apply("2026-13", force = false) }
        assertEquals("Choose a valid budget month", error.message)
    }

    @Test
    fun editorTemplatesThatAreNotJsonAreIgnored() {
        assertNull(GoalTemplate.fromGoalDef("not json"))
        assertNull(GoalTemplate.fromGoalDef(null))
        assertNull(GoalTemplate.fromGoalDef("""{}"""))
        assertNull(GoalTemplate.fromGoalDef("""[1]"""))
        assertNull(GoalTemplate.fromGoalDef("""[null]"""))
        assertNull(GoalTemplate.fromGoalDef("""["bad"]"""))
        assertNull(GoalTemplate.fromGoalDef("""[1, {"type":"simple","amount":10}]"""))
        assertEquals(listOf(GoalTemplate("error", priority = null)), GoalTemplate.fromGoalDef("""[{}]"""))
    }

    @Test
    fun descriptionsAndCleanupLinesFollowActualsRules() {
        val templates =
            goalTemplatesFromNote(
                listOf(
                    "Rent for the flat",
                    "Paid on the 1st",
                    "#template 1200",
                    "",
                    "note",
                    "#cleanup source",
                    "#goal 50",
                ).joinToString("\n"),
            )
        assertEquals("Rent for the flat\nPaid on the 1st", templates[0].description)
        assertNull(templates[1].description)
        assertEquals(
            "Invalid adjustment percentage (1000.5%). Must be between -100% and 1000%",
            goalTemplatesFromNote("#template average 2 months [increase 1000.5%]")[0].error,
        )
    }

    @Test
    fun aScheduleWithoutAnAmountBudgetsNothingAndOneWithoutItsRuleIsReported() {
        val f = parity.fixture("editor")
        val rule = f.db.first("SELECT rule FROM schedules WHERE name = 'Phone bill'")!!["rule"]
        f.db.execute("UPDATE rules SET conditions = ? WHERE id = ?", """[{"op":"isapprox","field":"date","value":"2026-12-10"}]""", rule)
        assertEquals(0L, phonePreview(f).values.single().budgeted)
        f.db.execute("DELETE FROM rules WHERE id = ?", rule)
        assertEquals("Schedule Phone bill has no rule", assertFailsWith<GoalTemplateException> { phonePreview(f) }.message)
    }

    @Test
    fun anEditorScheduleNameWithSurroundingSpacesFindsItsSchedule() {
        val f = parity.fixture("editor")
        val expected = phonePreview(f).values.single().budgeted
        f.db.execute(
            "UPDATE categories SET template_settings = ?, goal_def = ? WHERE id = ?",
            """{"source":"ui"}""",
            """[{"type":"schedule","name":"  Phone bill ","priority":0,"directive":"template"}]""",
            f.id("Phone"),
        )
        assertEquals(expected, phonePreview(f).values.single().budgeted)
    }

    @Test
    fun templatesSetInActualAreListedByNameAndNotFromTheNote() {
        val f = parity.fixture("editor")
        f.edits.setCategoryNote(f.id("Pct"), "#template 25")
        val percent = f.engine().status("2026-11", f.id("Pct"))
        assertTrue(percent.setInActual)
        assertEquals(listOf("percentage" to "Salary"), percent.templates.map { it.type to it.category })
        val bill = f.db.first("SELECT id FROM schedules WHERE name = 'Phone bill'")!!["id"]
        f.db.execute(
            "UPDATE categories SET goal_def = ? WHERE id = ?",
            """[{"type":"schedule","scheduleId":"$bill","priority":0,"directive":"template"}]""",
            f.id("Phone"),
        )
        val phone = f.engine().status("2026-11", f.id("Phone"))
        assertEquals(listOf<String?>("Phone bill"), phone.templates.map { it.name })
        val limited = f.engine().status("2026-11", f.id("Rent"))
        assertEquals(listOf("refill", "limit"), limited.templates.map { it.type })
        val inNote = f.engine().status("2026-11", f.id("Late"))
        assertEquals(listOf("average"), inNote.templates.map { it.type })
        assertTrue(!inNote.setInActual)
    }

    @Test
    fun aScheduleWithoutADateAddsNothing() {
        val f = parity.fixture("editor")
        val rule = f.db.first("SELECT rule FROM schedules WHERE name = 'Phone bill'")!!["rule"]
        f.db.execute("UPDATE rules SET conditions = ? WHERE id = ?", """[{"op":"is","field":"amount","value":-4500}]""", rule)
        assertEquals(0L, phonePreview(f).values.single().budgeted)
    }
}

internal fun phonePreview(f: GoalTemplateParity.Fixture) = f.engine().preview("2026-11", force = true, listOf(f.id("Phone")))
