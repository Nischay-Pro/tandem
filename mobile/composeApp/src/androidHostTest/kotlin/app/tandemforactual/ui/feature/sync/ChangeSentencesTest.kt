package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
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
    private val names = mapOf("cat-1" to "Groceries", "acct-1" to "Checking", "card-1" to "Rewards credit card")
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

    private fun describeExtension(rows: List<RowChange>): List<String> {
        var described = emptyList<String>()
        composeTestRule.setContent {
            val describer = ExtensionChangeDescriber(names, state)
            described = rows.map { describer.title(it) }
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

        assertEquals("Edited rule: run order, condition matching and more", title)
        assertEquals(
            listOf(
                "Run order" to "None → First",
                "Condition matching" to "All match → Any match",
                "Conditions" to "Updated",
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

    @Test
    fun aTagIsNamedWhenAddedEditedOrDeleted() {
        val added =
            RowChange(
                "tags",
                "tag-1",
                listOf(
                    field("tag", CrdtValue.Text("zztest")),
                    field("color", CrdtValue.Text("#FF0000")),
                    field("description", CrdtValue.Null),
                ),
            )
        val edited =
            RowChange(
                "tags",
                "tag-1",
                listOf(field("color", CrdtValue.Text("#00FF00"), CrdtValue.Text("#FF0000")), field("description", CrdtValue.Text("Trips"))),
                mapOf("tag" to "zztest"),
            )
        val deleted = RowChange("tags", "tag-1", listOf(field("tombstone", number(1), number(0))), mapOf("tag" to "zztest"))

        val described = describeAll(listOf(added, edited, deleted))

        assertEquals(
            listOf("Added tag #zztest", "Edited #zztest: color and description", "Deleted tag #zztest"),
            described.map { it.first },
        )
        assertEquals(listOf("Name" to "zztest", "Color" to "#FF0000", "Description" to "None"), described[0].second)
    }

    @Test
    fun internalIdsStayOutOfATransactionChange() {
        val row =
            RowChange(
                "transactions",
                "tx-1",
                listOf(
                    field("financial_id", CrdtValue.Text("tandem:341c0eb2"), CrdtValue.Null),
                    field("sort_order", number(2), number(1)),
                    field("notes", CrdtValue.Text("lunch"), CrdtValue.Null),
                ),
            )
        val idOnly = RowChange("transactions", "tx-1", listOf(field("financial_id", CrdtValue.Text("tandem:341c0eb2"))))

        val (edited, idChanged) = describeAll(listOf(row, idOnly))

        assertEquals("Edited transaction: notes", edited.first)
        assertEquals(listOf("Notes" to "None → lunch"), edited.second)
        assertEquals("Edited transaction" to emptyList(), idChanged)
    }

    @Test
    fun debtDetailsNameTheirAccount() {
        val account = CrdtValue.Text("\"card-1\"")
        val added =
            RowChange(
                DebtTerms.TYPE,
                "d",
                listOf(
                    field("accountId", account, CrdtValue.Null),
                    field("aprBasisPoints", CrdtValue.Text("1999"), CrdtValue.Null),
                    field("tombstone", number(0), CrdtValue.Null),
                ),
            )
        val current = mapOf("accountId" to "card-1")
        val both =
            RowChange(
                DebtTerms.TYPE,
                "d",
                listOf(
                    field("aprBasisPoints", CrdtValue.Text("2199"), CrdtValue.Text("1999")),
                    field("minimumPaymentMinor", CrdtValue.Text("3500"), CrdtValue.Text("2500")),
                ),
                current,
            )
        val rate = RowChange(DebtTerms.TYPE, "d", listOf(field("aprBasisPoints", CrdtValue.Text("2199"), CrdtValue.Text("1999"))), current)
        val deleted = RowChange(DebtTerms.TYPE, "d", listOf(field("tombstone", number(1), number(0))), current)

        assertEquals(
            listOf(
                "Added debt details for Rewards credit card",
                "Edited debt details for Rewards credit card: interest rate and minimum payment",
                "Interest rate for Rewards credit card changed from ${formatRateBasisPoints(1_999)} to ${formatRateBasisPoints(2_199)}",
                "Deleted debt details for Rewards credit card",
            ),
            describeExtension(listOf(added, both, rate, deleted)),
        )
    }
}
