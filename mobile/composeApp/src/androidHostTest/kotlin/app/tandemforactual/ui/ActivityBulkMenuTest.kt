package app.tandemforactual.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.store.BulkTransactionEdit
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.activity.components.ActivityBulkAction
import app.tandemforactual.ui.feature.activity.components.ActivityBulkChoice
import app.tandemforactual.ui.feature.activity.components.ActivityBulkItem
import app.tandemforactual.ui.feature.activity.components.ActivityBulkMenu
import app.tandemforactual.ui.feature.activity.components.ActivityBulkNoneLabels
import app.tandemforactual.ui.feature.activity.components.ActivityBulkOption
import app.tandemforactual.ui.feature.activity.components.ActivityBulkPicker
import app.tandemforactual.ui.feature.activity.components.ActivityBulkPickerSheet
import app.tandemforactual.ui.feature.activity.components.ActivityBulkSources
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.activityBulkMenuEntries
import app.tandemforactual.ui.feature.activity.components.activityBulkOptions
import app.tandemforactual.ui.feature.activity.components.activityBulkPickedEdit
import app.tandemforactual.ui.feature.activity.components.request
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_bulk_mark_uncleared
import app.tandemforactual.ui.generated.resources.activity_bulk_merge_select_two
import app.tandemforactual.ui.generated.resources.activity_bulk_remove_tag
import app.tandemforactual.ui.generated.resources.rules_merge
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActivityBulkMenuTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun item(
        id: String,
        amount: Long = -500,
        cleared: Boolean = false,
        reconciled: Boolean = false,
        notes: String = "",
    ) = ActivityBulkItem(id, amount, cleared, reconciled, notes)

    @Test
    fun theMenuShowsTheSelectionTotalAndOffersMergeOnlyForTwoOfTheSameAmount() {
        var chosen: ActivityBulkChoice? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkMenu(true, listOf(item("a"), item("b", amount = -700)), "−$12.00", onDismiss = {}) { chosen = it }
            }
        }
        composeTestRule.onNodeWithText("Edit 2 transactions").assertExists()
        composeTestRule.onNodeWithText("−$12.00").assertExists()
        composeTestRule.onNodeWithText("Only transactions with the same amount merge").assertExists()
        composeTestRule.onNode(hasText("Merge") and hasClickAction() and !hasScrollAction()).assertDoesNotExist()
        composeTestRule.onNodeWithText("Remove tag").assertExists()
        composeTestRule.onNodeWithText("Set category").performClick()
        assertEquals(ActivityBulkChoice.Pick(ActivityBulkPicker.CATEGORY), chosen)
        composeTestRule.onNodeWithText("Mark cleared").performClick()
        assertEquals(ActivityBulkChoice.Run(ActivityBulkAction.Edit(BulkTransactionEdit.SetCleared(true))), chosen)
    }

    @Test
    fun menuEntriesFollowTheSelection() {
        val entries = activityBulkMenuEntries(listOf(item("a", cleared = true, notes = "#work"), item("b", cleared = true)))
        assertEquals(Res.string.activity_bulk_mark_uncleared, entries[3].title)
        assertNull(entries.first { it.title == Res.string.activity_bulk_remove_tag }.unavailable)
        assertNull(entries.first { it.title == Res.string.rules_merge }.unavailable)
        val single = activityBulkMenuEntries(listOf(item("a")))
        assertEquals(Res.string.activity_bulk_merge_select_two, single.first { it.title == Res.string.rules_merge }.unavailable)
    }

    @Test
    fun addingATagOffersTheTypedOneAndPicksIt() {
        var picked: Pair<ActivityBulkPicker, ActivityBulkOption>? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(ActivityBulkPicker.ADD_TAG, listOf(ActivityBulkOption("home", "#home")), onDismiss = {}) { a, b ->
                    picked = a to b
                }
            }
        }
        composeTestRule.onNodeWithText("#home").assertExists()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("work")
        composeTestRule.onNodeWithText("Add #work").performClick()
        assertEquals(ActivityBulkPicker.ADD_TAG to ActivityBulkOption("work", "#work"), picked)
    }

    @Test
    fun removingATagListsTagsThatDifferOnlyInCapitals() {
        val options = listOf(ActivityBulkOption("Home", "#Home"), ActivityBulkOption("home", "#home"))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(ActivityBulkPicker.REMOVE_TAG, options, onDismiss = {}) { _, _ -> }
            }
        }
        composeTestRule.onNodeWithText("#Home").assertExists()
        composeTestRule.onNodeWithText("#home").assertExists()
    }

    @Test
    fun otherPickersSearchIgnoringCase() {
        val options = listOf(ActivityBulkOption("food", "Food"), ActivityBulkOption("fuel", "Fuel"))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(ActivityBulkPicker.CATEGORY, options, onDismiss = {}) { _, _ -> }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("fO")
        composeTestRule.onNodeWithText("Food").assertExists()
        composeTestRule.onNodeWithText("Fuel").assertDoesNotExist()
    }

    private fun searchPicker(
        picker: ActivityBulkPicker,
        options: List<ActivityBulkOption>,
        query: String,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(picker, options, onDismiss = {}) { _, _ -> }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput(query)
    }

    @Test
    fun payeesMatchTheLettersInOrderWithAccentsIgnored() {
        searchPicker(ActivityBulkPicker.PAYEE, listOf(ActivityBulkOption("t", "Tea"), ActivityBulkOption("c", "Café Nero")), "cfe nro")
        composeTestRule.onNodeWithText("Café Nero").assertExists()
        composeTestRule.onNodeWithText("Tea").assertDoesNotExist()
    }

    @Test
    fun schedulesMatchTheirPayeeAndCategoriesTheirGroup() {
        val rent = ActivityBulkOption("r", "Rent", keywords = listOf("Rent", "Landlord", "Checking", "1200"))
        searchPicker(ActivityBulkPicker.SCHEDULE, listOf(rent, ActivityBulkOption("g", "Gym", keywords = listOf("Gym"))), "landlord")
        composeTestRule.onNodeWithText("Rent").assertExists()
        composeTestRule.onNodeWithText("Gym").assertDoesNotExist()
    }

    @Test
    fun categoriesAlsoMatchTheirGroupName() {
        val options = listOf(ActivityBulkOption("r", "Rent", group = "Bills"), ActivityBulkOption("f", "Food", group = "Everyday"))
        searchPicker(ActivityBulkPicker.CATEGORY, options, "bills")
        composeTestRule.onNodeWithText("Rent").assertExists()
        composeTestRule.onNodeWithText("Food").assertDoesNotExist()
    }

    @Test
    fun accountsHoldTheTypedTextWithAccentsIgnored() {
        searchPicker(ActivityBulkPicker.ACCOUNT, listOf(ActivityBulkOption("e", "Épargne"), ActivityBulkOption("s", "Savings")), "EPAR")
        composeTestRule.onNodeWithText("Épargne").assertExists()
        composeTestRule.onNodeWithText("Savings").assertDoesNotExist()
    }

    @Test
    fun aCapitalInATagSearchMatchesOnlyThatCase() {
        val options = listOf(ActivityBulkOption("Home", "#Home"), ActivityBulkOption("home", "#home"))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(ActivityBulkPicker.ADD_TAG, options, onDismiss = {}) { _, _ -> }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Ho")
        composeTestRule.onNodeWithText("#Home").assertExists()
        composeTestRule.onNodeWithText("#home").assertDoesNotExist()
    }

    @Test
    fun aTagThatDiffersOnlyInCapitalsIsANewTagAsInActual() {
        var picked: ActivityBulkOption? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ActivityBulkPickerSheet(ActivityBulkPicker.ADD_TAG, listOf(ActivityBulkOption("home", "#home")), onDismiss = {}) { _, b ->
                    picked = b
                }
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("Home")
        composeTestRule.onNodeWithText("Add #Home").performClick()
        assertEquals(ActivityBulkOption("Home", "#Home"), picked)
    }

    @Test
    fun pickersListUsableValuesAndTurnThemIntoEdits() {
        fun record(
            id: String,
            name: String,
            body: String = "{}",
        ) = BudgetRecordEntity(
            budgetId = "b",
            recordType = "x",
            recordId = id,
            remoteJson = body,
            remoteRevision = "1",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "g",
            recordDate = null,
            accountId = null,
            categoryId = null,
            payeeId = null,
            amountMinor = null,
            budgetMonth = null,
            displayName = name,
        )
        val sources =
            ActivityBulkSources(
                categories =
                    listOf(
                        record("food", "Food", """{"cat_group":"bills"}"""),
                        record("old", "Old", """{"hidden":true}"""),
                        record("deleted", "Deleted", """{"deleted":true}"""),
                    ),
                categoryGroups = listOf(record("bills", "Bills")),
                payees = listOf(record("zed", "Zed"), record("cafe", "Cafe"), record("move", "Savings", """{"transfer_acct":"s"}""")),
                accounts =
                    listOf(
                        record("loan", "Car loan", """{"offbudget":true}"""),
                        record("chk", "Checking"),
                        record("gone", "Gone", """{"closed":true}"""),
                    ),
                schedules =
                    listOf(
                        LiveScheduleSummary("rent", "Rent", "2026-12-01", "{}", null, "Checking", "zed", -1200, null, "isapprox", false),
                        LiveScheduleSummary("gym", "Gym", "2026-12-01", "{}", null, null, null, null, -3001L to -2000L, "isbetween", false),
                        LiveScheduleSummary("pay", "Pay", "2026-12-01", "{}", null, null, null, 500, null, "is", false),
                    ),
                knownTags = listOf("Home", "home", "bills"),
                formatAmount = { it.toString() },
            )
        val items = listOf(item("a", notes = "#work trip"))

        val none = ActivityBulkNoneLabels("No category", "No payee", "No schedule", "Unlink them from any schedule", "Off budget")

        fun titles(picker: ActivityBulkPicker) = activityBulkOptions(picker, sources, items, none).map { it.title }
        assertEquals(listOf("No category", "Food"), titles(ActivityBulkPicker.CATEGORY))
        assertEquals(listOf("No payee", "Cafe", "Zed"), titles(ActivityBulkPicker.PAYEE))
        assertEquals(listOf("Checking", "Car loan"), titles(ActivityBulkPicker.ACCOUNT))
        assertEquals(
            listOf(null, "Off budget"),
            activityBulkOptions(ActivityBulkPicker.ACCOUNT, sources, items, none).map { it.subtitle },
        )
        assertEquals(listOf("No schedule", "Rent", "Gym", "Pay"), titles(ActivityBulkPicker.SCHEDULE))
        assertEquals(
            listOf(
                listOf("No schedule"),
                listOf("Rent", "Zed", "Checking", "~1200"),
                listOf("Gym", null, null, "±2500"),
                listOf("Pay", null, null, "+500"),
            ),
            activityBulkOptions(ActivityBulkPicker.SCHEDULE, sources, items, none).map { it.keywords },
        )
        assertEquals(listOf(null, "Bills"), activityBulkOptions(ActivityBulkPicker.CATEGORY, sources, items, none).map { it.group })
        assertEquals(listOf("#bills", "#Home", "#home", "#work"), titles(ActivityBulkPicker.ADD_TAG))
        assertEquals(listOf("#work"), titles(ActivityBulkPicker.REMOVE_TAG))

        val option = ActivityBulkOption("x", "X")
        assertEquals(BulkTransactionEdit.SetCategory("x"), activityBulkPickedEdit(ActivityBulkPicker.CATEGORY, option))
        val noPayee = ActivityBulkOption(null, "No payee")
        assertEquals(BulkTransactionEdit.SetPayee(null), activityBulkPickedEdit(ActivityBulkPicker.PAYEE, noPayee))
        assertEquals(BulkTransactionEdit.MoveToAccount("x"), activityBulkPickedEdit(ActivityBulkPicker.ACCOUNT, option))
        assertEquals(BulkTransactionEdit.LinkSchedule("x"), activityBulkPickedEdit(ActivityBulkPicker.SCHEDULE, option))
        assertEquals(BulkTransactionEdit.AddTag("x"), activityBulkPickedEdit(ActivityBulkPicker.ADD_TAG, option))
        assertEquals(BulkTransactionEdit.RemoveTag("x"), activityBulkPickedEdit(ActivityBulkPicker.REMOVE_TAG, option))
    }

    @Test
    fun reconciledTransactionsAreAskedAboutExceptWhenClearingLeavesThemAlone() {
        val selection = ActivitySelectionState()
        val reconciled = listOf(item("a", reconciled = true))
        selection.request(ActivityBulkAction.Duplicate, reconciled)
        assertEquals(ActivityBulkAction.Duplicate, selection.confirmingBulkAction)
        assertNull(selection.runningBulkAction)
        val clear = ActivityBulkAction.Edit(BulkTransactionEdit.SetCleared(true))
        selection.request(clear, reconciled)
        assertEquals(clear, selection.runningBulkAction)
        selection.request(ActivityBulkAction.Merge, listOf(item("b")))
        assertEquals(ActivityBulkAction.Merge, selection.runningBulkAction)
    }
}
