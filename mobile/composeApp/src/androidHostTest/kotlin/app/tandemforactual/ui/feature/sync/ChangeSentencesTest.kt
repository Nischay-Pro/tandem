package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.core.format.reportMonthLabel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChangeSentencesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState()
    private val names =
        mapOf(
            "cat-1" to "Groceries",
            "acct-1" to "Checking",
            "card-1" to "Rewards credit card",
            "sched-1" to "Phone plan",
            "payee-1" to "Taco Stand",
        )
    private val december = reportMonthLabel("2026-12")

    private fun field(
        column: String,
        after: CrdtValue,
        before: CrdtValue? = null,
    ) = FieldChange(column, before, after, "t")

    private fun number(value: Long) = CrdtValue.Number(value.toDouble())

    private val content = mutableStateOf<@Composable () -> Unit>({})
    private var started = false

    private fun show(body: @Composable () -> Unit) {
        content.value = body
        if (!started) {
            started = true
            composeTestRule.setContent { content.value() }
        }
        composeTestRule.waitForIdle()
    }

    private fun describe(row: RowChange) = describeAll(listOf(row)).single()

    private fun describeAll(rows: List<RowChange>): List<Pair<String, List<Pair<String, String>>>> {
        var described = emptyList<Pair<String, List<Pair<String, String>>>>()
        show {
            val describer = ChangeDescriber(names, state)
            described = rows.map { describer.title(ChangeSet("id", 0L, "node", listOf(it))) to describer.details(it) }
        }
        return described
    }

    private fun describeExtension(rows: List<RowChange>): List<String> {
        var described = emptyList<String>()
        show {
            val describer = ExtensionChangeDescriber(names, state)
            described = rows.map { describer.title(it) }
        }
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
    fun aFieldWrittenWithTheValueItHadIsNotListed() {
        val row =
            RowChange(
                "transactions",
                "t",
                listOf(field("amount", number(-2_500), number(-2_500)), field("notes", CrdtValue.Text("Milk"), CrdtValue.Text("Bread"))),
            )

        assertEquals(1, describe(row).second.size)
    }

    @Test
    fun hiddenAmountsAndNamesDoNotHideThatTheyChanged() {
        state.privacyModeEnabled = true
        state.privacyMaskNames = true
        val row =
            RowChange(
                "transactions",
                "t",
                listOf(
                    field("amount", number(-3_000), number(-2_500)),
                    field("category", CrdtValue.Text("cat-1"), CrdtValue.Text("cat-2")),
                    field("notes", CrdtValue.Text("Milk"), CrdtValue.Text("Milk")),
                ),
            )
        var hidden = emptyList<Pair<String, String>>()
        show { hidden = ChangeDescriber(names.mapValues { "•••" } + ("cat-2" to "•••"), state).details(row) }

        assertEquals(2, hidden.size)
    }

    @Test
    fun anExtensionValueThatReadsTheSameAsBeforeIsStillListedWhenItChanged() {
        val row =
            RowChange(
                "planning.savings_goal",
                "g",
                listOf(field("accounts", CrdtValue.Text("""[{"a":1},{"a":2}]"""), CrdtValue.Text("""[{"a":1},{"a":3}]"""))),
            )
        var listed = emptyList<Pair<String, String>>()
        show { listed = ExtensionChangeDescriber(names, state).details(row) }

        assertEquals(1, listed.size)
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
    fun aCopiedMonthNamesEachCategoryItChanged() {
        val changed =
            RowChange(
                "zero_budgets",
                "202612-cat-1",
                listOf(field("amount", number(4_500), number(4_000))),
                mapOf("month" to "202612", "category" to "cat-1"),
            )
        val written =
            RowChange(
                "zero_budgets",
                "202612-gone",
                listOf(field("month", number(202_612)), field("category", CrdtValue.Text("gone")), field("amount", number(700))),
            )
        val rollover = changed.copy(fields = listOf(field("carryover", number(1), number(0))))
        val payee = RowChange("payees", "p", listOf(field("name", CrdtValue.Text("Shop"))))
        var details = emptyList<List<Pair<String, String>>>()
        composeTestRule.setContent {
            val describer = ChangeDescriber(names, state)
            details = listOf(changed, written, rollover, payee).map { describer.details(it, severalRows = true) }
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(
                listOf("Groceries in $december" to "${state.maskedCurrency(4_000)} → ${state.maskedCurrency(4_500)}"),
                listOf("a category in $december" to state.maskedCurrency(700)),
                listOf("Groceries in $december · Overspending rollover" to "No → Yes"),
                listOf("Name" to "Shop"),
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
    fun undoingADeleteSaysTheTransactionIsRestored() {
        val current = mapOf("description" to "payee-1", "amount" to "-7999")
        val restored = RowChange("transactions", "tx-1", listOf(field("tombstone", number(0), number(1))), current)
        val another = RowChange("transactions", "tx-2", listOf(field("tombstone", number(0), number(1))), current)
        val deleted = RowChange("transactions", "tx-3", listOf(field("tombstone", number(1), number(0))), current)

        val titles = mutableListOf<String>()
        composeTestRule.setContent {
            val describer = ChangeDescriber(names, state)
            titles += describer.title(ChangeSet("id", 0L, "node", listOf(restored)))
            titles += describer.title(ChangeSet("id", 0L, "node", listOf(restored, another)))
            titles += describer.title(ChangeSet("id", 0L, "node", listOf(restored, deleted)))
        }
        composeTestRule.waitForIdle()
        assertEquals(
            listOf("Restored transaction Taco Stand · ${state.maskedCurrency(-7999)}", "Restored 2 transactions", "Changed 2 transactions"),
            titles,
        )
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

    @Test
    fun aSkippedDateNamesTheScheduleAndItsNewDate() {
        val skip = { schedule: String ->
            RowChange(
                "schedules_next_date",
                "nd-1",
                listOf(field("local_next_date", number(20_270_118), number(20_261_218)), field("local_next_date_ts", number(2), number(1))),
                mapOf("schedule_id" to schedule),
            )
        }
        val phone = mapOf("schedule_id" to "sched-1")
        val reset = RowChange("schedules_next_date", "nd-1", listOf(field("base_next_date", number(20_261_230))), phone)
        val stampOnly = RowChange("schedules_next_date", "nd-1", listOf(field("local_next_date_ts", number(2))), phone)

        val described = describeAll(listOf(skip("sched-1"), skip("gone"), reset, stampOnly))

        val january = formatLiveDate("2027-01-18")
        assertEquals("Moved the next date of Phone plan to $january", described[0].first)
        assertEquals(listOf("Next date" to "${formatLiveDate("2026-12-18")} → $january"), described[0].second)
        assertEquals("Moved a schedule’s next date to $january", described[1].first)
        assertEquals("Moved the next date of Phone plan to ${formatLiveDate("2026-12-30")}", described[2].first)
        assertEquals("Edited Phone plan", described[3].first)
    }

    @Test
    fun aNextDateShowsOnlyWhenNothingElseChangedWithIt() {
        val nextDate = RowChange("schedules_next_date", "nd-1", listOf(field("local_next_date", number(20_270_118))))
        val schedule = RowChange("schedules", "sched-1", listOf(field("name", CrdtValue.Text("Phone"))))
        val mapping = RowChange("payee_mapping", "p", listOf(field("targetId", CrdtValue.Text("p"))))

        assertEquals(listOf(nextDate), visibleRows(listOf(nextDate, mapping)))
        assertEquals(listOf(schedule), visibleRows(listOf(schedule, nextDate)))
        assertEquals(emptyList(), visibleRows(listOf(mapping)))
    }

    @Test
    fun hideNamesTooMasksTheNameOfAnEditedRecordInBothKindsOfHistory() {
        state.privacyModeEnabled = true
        state.privacyMaskNames = true
        val payee = RowChange("payees", "p", listOf(field("name", CrdtValue.Text("Taco Stand"))))
        val goal = RowChange(SavingsGoal.TYPE, "g", listOf(field("name", CrdtValue.Text("\"Holiday fund\""))))

        val budget = describe(payee).first
        val extension = describeExtension(listOf(goal)).single()

        assertEquals(false, "Taco Stand" in budget)
        assertEquals(false, "Holiday fund" in extension)
        assertTrue(state.conflictPrivacy.name("Taco Stand") in budget, "history: $budget")
        assertTrue(state.conflictPrivacy.name("Holiday fund") in extension, "extension: $extension")
    }

    @Test
    fun namesStayVisibleInHistoryWhenOnlyAmountsAreHidden() {
        state.privacyModeEnabled = true
        val payee = RowChange("payees", "p", listOf(field("name", CrdtValue.Text("Taco Stand"))))

        assertEquals(true, "Taco Stand" in describe(payee).first)
    }
}
