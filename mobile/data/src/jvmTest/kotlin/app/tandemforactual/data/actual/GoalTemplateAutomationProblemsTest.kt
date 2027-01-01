package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertEquals

/** The cases of Actual's `checkByAndSchedule`, `checkPercentage` and ignored automation lines. */
class GoalTemplateAutomationProblemsTest {
    private val f =
        GoalTemplateParityTest().fixture("envelope").also {
            it.db.execute("DELETE FROM notes")
            it.db.execute("UPDATE categories SET goal_def = NULL, template_settings = NULL")
        }

    private fun note(
        category: String,
        text: String,
    ) = f.db.execute("INSERT INTO notes (id, note) VALUES (?, ?)", f.id(category), text)

    private fun automate(
        category: String,
        vararg templates: String,
    ) = f.db.execute(
        "UPDATE categories SET template_settings = ?, goal_def = ? WHERE id = ?",
        """{"source":"ui"}""",
        templates.joinToString(",", "[", "]") { """{"directive":"template",$it}""" },
        f.id(category),
    )

    private fun check(
        release: ActualRelease,
        waitingNotes: Map<String, String> = emptyMap(),
    ) = GoalTemplateEngine(f.db, f.today, release, waitingNotes).check()

    private fun schedule(
        name: String,
        priority: Int,
    ) = """"type":"schedule","name":"$name","priority":$priority"""

    private fun percentage(source: String) = """"type":"percentage","percent":10,"previous":false,"category":"$source","priority":1"""

    private val unreadLine = "Groceries: #template about 400"

    @Test
    fun automationProblemsAreReportedFrom27_1() {
        note("Groceries", "#template about 400")
        automate("Phone", schedule("Internet", 1))
        automate(
            "Car",
            schedule("Phone bill", 1),
            """"type":"by","amount":1200,"month":"2027-06","annual":false,"priority":2""",
        )
        automate("Holiday", percentage("Dividends"))
        automate("Gifts", percentage(f.id("Salary")), percentage("Bonus"), percentage("All income"))
        automate("Annual", """"type":"by","amount":1200,"month":"2025-12","annual":true,"priority":1""")
        note("Water", "Paid quarterly")
        f.db.execute("UPDATE categories SET goal_def = ? WHERE id = ?", "[{}]", f.id("Water"))

        assertEquals(listOf(unreadLine), check(ActualRelease.ACTUAL_26_11))
        assertEquals(listOf(unreadLine), check(ActualRelease.ACTUAL_26_12))
        assertEquals(
            listOf(
                unreadLine,
                "Car: Schedule and By templates must be the same priority level. " +
                    "Fix by setting all Schedule and By templates to priority level 1",
                "Phone: Schedule Internet does not exist",
                "Holiday: Category \"Dividends\" is not found in available income categories",
            ),
            check(ActualRelease.ACTUAL_27_1),
        )
    }

    @Test
    fun linesAnAutomatedCategoryIgnoresAreReportedFrom27_1() {
        automate("Rent", """"type":"simple","monthly":1200,"priority":0""")
        val lines = listOf("Flat on Mill Road", "  #template 1200", "#cleanup", "#Cleanup source", "#cleanups are on Fridays", "#goal 5000")
        note("Rent", lines.joinToString("\n"))
        automate("Phone", """"type":"simple","monthly":45,"priority":0""")
        f.db.execute("UPDATE categories SET goal_def = NULL WHERE id = ?", f.id("Phone"))

        fun ignored(
            category: String,
            line: String,
        ) = "$category: $line\nThis line is ignored because the category uses automations"

        val rent = listOf("#template 1200", "#cleanup", "#Cleanup source", "#goal 5000").map { ignored("Rent", it) }
        assertEquals(emptyList(), check(ActualRelease.ACTUAL_26_11))
        assertEquals(emptyList(), check(ActualRelease.ACTUAL_26_12))
        assertEquals(rent, check(ActualRelease.ACTUAL_27_1))
        val waiting = mapOf(f.id("Rent") to "Flat on Mill Road", f.id("Phone") to "#template 45")
        assertEquals(listOf(ignored("Phone", "#template 45")), check(ActualRelease.ACTUAL_27_1, waiting))
    }

    @Test
    fun hiddenAndIncomeCategoriesAreCheckedButDeletedOnesAreNot() {
        listOf("Rent", "Salary", "Phone", "Water").forEach { automate(it, schedule("Internet", 1)) }
        note("Phone", "#template 45")
        f.db.execute("UPDATE categories SET tombstone = 1 WHERE name = ?", "Phone")
        f.db.execute("UPDATE categories SET hidden = 1 WHERE name = ?", "Rent")
        f.db.execute("UPDATE category_groups SET hidden = 1 WHERE id = (SELECT cat_group FROM categories WHERE name = ?)", "Water")

        assertEquals(
            listOf("Rent", "Salary", "Water").map { "$it: Schedule Internet does not exist" },
            check(ActualRelease.ACTUAL_27_1).sorted(),
        )
    }
}
