package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChangeSentencesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState()
    private val names = mapOf("cat-1" to "Groceries", "acct-1" to "Checking")
    private val december = reportMonthLabel("2026-12")

    private fun field(
        column: String,
        after: CrdtValue,
        before: CrdtValue? = null,
    ) = FieldChange(column, before, after, "t")

    private fun number(value: Long) = CrdtValue.Number(value.toDouble())

    private fun describe(row: RowChange) = describeAll(listOf(row)).single()

    private fun describeAll(rows: List<RowChange>): List<Pair<String, List<Pair<String, String>>>> {
        var described = emptyList<Pair<String, List<Pair<String, String>>>>()
        composeTestRule.setContent {
            val describer = ChangeDescriber(names, state)
            described = rows.map { describer.title(ChangeSet("id", 0L, "node", listOf(it))) to describer.details(it) }
        }
        composeTestRule.waitForIdle()
        return described
    }

    @Test
    fun aBudgetEditNamesTheCategoryMonthAndAmounts() {
        val row =
            RowChange(
                "zero_budgets",
                "202612-cat-1",
                listOf(field("amount", number(4_500), number(4_000))),
                mapOf("month" to "202612", "category" to "cat-1"),
            )

        val (title, details) = describe(row)

        assertEquals("Changed Groceries in $december from ${state.maskedCurrency(4_000)} to ${state.maskedCurrency(4_500)}", title)
        assertEquals(listOf("Budgeted" to "${state.maskedCurrency(4_000)} → ${state.maskedCurrency(4_500)}"), details)
    }

    @Test
    fun aFirstBudgetForTheMonthSaysWhatItWasSetTo() {
        val row =
            RowChange(
                "zero_budgets",
                "202612-cat-1",
                listOf(field("month", number(202_612)), field("category", CrdtValue.Text("cat-1")), field("amount", number(4_500))),
            )

        assertEquals("Set Groceries in $december to ${state.maskedCurrency(4_500)}", describe(row).first)
    }

    @Test
    fun aRuleEditUsesWordsInsteadOfColumnNames() {
        val row =
            RowChange(
                "rules",
                "rule-1",
                listOf(
                    field("stage", CrdtValue.Text("pre"), CrdtValue.Null),
                    field("conditions_op", CrdtValue.Text("or"), CrdtValue.Text("and")),
                    field("conditions", CrdtValue.Text("[]")),
                    field("custom_field", CrdtValue.Text("x")),
                ),
            )

        val (title, details) = describe(row)

        assertEquals("Edited a rule: run order, condition matching and more", title)
        assertEquals(
            listOf(
                "Run order" to "None → First",
                "Condition matching" to "All match → Any match",
                "Conditions" to "Updated",
                "Other details" to "x",
            ),
            details,
        )
    }

    @Test
    fun aNoteSaysWhatItBelongsTo() {
        val note = { id: String -> RowChange("notes", id, listOf(field("note", CrdtValue.Text("Hi")))) }

        assertEquals(
            listOf("Changed the note for $december", "Changed the note on Checking", "Changed the note on Groceries", "Changed a note"),
            describeAll(listOf("budget-2026-12", "account-acct-1", "cat-1", "group-unknown").map(note)).map { it.first },
        )
    }

    @Test
    fun aNamedRecordSaysWhichFieldsChanged() {
        val row = RowChange("categories", "cat-1", listOf(field("hidden", number(1), number(0))), mapOf("name" to "Groceries"))

        assertEquals("Edited Groceries: hidden", describe(row).first)
    }
}
