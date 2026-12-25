package app.tandemforactual.ui.core.state

import androidx.compose.material.Text
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.feature.auth.appContentLocked
import app.tandemforactual.ui.feature.budget.GoalTemplateDraft
import app.tandemforactual.ui.feature.budget.GoalTemplateDraftSaver
import app.tandemforactual.ui.feature.budget.GoalTemplateKind
import app.tandemforactual.ui.feature.budget.grid.BudgetGridState
import app.tandemforactual.ui.feature.budget.grid.BulkFill
import app.tandemforactual.ui.feature.budget.grid.BulkFillSaver
import app.tandemforactual.ui.feature.budget.grid.EditedCellsSaver
import app.tandemforactual.ui.feature.budget.grid.GridKey
import app.tandemforactual.ui.feature.budget.grid.MAX_SAVED_EDITED_CELLS
import app.tandemforactual.ui.feature.rules.RuleActionDraft
import app.tandemforactual.ui.feature.rules.RuleActionKind
import app.tandemforactual.ui.feature.rules.RuleConditionDraft
import app.tandemforactual.ui.feature.rules.RuleConditionField
import app.tandemforactual.ui.feature.rules.RuleDraft
import app.tandemforactual.ui.feature.rules.RuleEdit
import app.tandemforactual.ui.feature.rules.RuleEditSaver
import app.tandemforactual.ui.feature.rules.RuleStage
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleSelectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormRestorationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val everything = SaverScope { true }

    private fun savedAppState(state: AppState): MutableMap<String, Any?> {
        val saved = with(appStateSaver) { everything.save(state) } as List<*>
        return saved.chunked(2).associate { (key, value) -> key as String to value }.toMutableMap()
    }

    private fun restoredAppState(saved: Map<String, Any?>): AppState = appStateSaver.restore(saved.flatMap { listOf(it.key, it.value) })!!

    private fun openState(): AppState =
        AppState().apply {
            selectedBudgetId = "household-budget"
            ruleEditorRuleId = "rule-groceries"
            formSnapshots.put("schedule-sheet", "household-budget", listOf("rent", true))
        }

    @Test
    fun theOpenRuleAndSheetsComeBackForTheSameBudget() {
        val restored = restoredAppState(savedAppState(openState()))
        assertEquals("rule-groceries", restored.ruleEditorRuleId)
        assertEquals(listOf<Any?>("rent", true), restored.formSnapshots.take("schedule-sheet", "household-budget"))
    }

    @Test
    fun aFormOfAnotherBudgetIsDroppedQuietly() {
        val saved = savedAppState(openState())
        saved[SELECTED_BUDGET_ID_KEY] = "holiday-budget"
        val restored = restoredAppState(saved)
        assertNull(restored.ruleEditorRuleId)
        assertTrue(restored.formSnapshots.isEmpty())
    }

    @Test
    fun aSnapshotIsHandedOverOnceAndOnlyToItsBudget() {
        val snapshots = FormSnapshots()
        snapshots.put("move-money", "household-budget", listOf(1L))
        assertNull(snapshots.take("move-money", "holiday-budget"))
        assertTrue(snapshots.isEmpty())
        snapshots.put("move-money", "household-budget", listOf(1L))
        assertEquals(listOf<Any?>(1L), snapshots.take("move-money", "household-budget"))
        assertNull(snapshots.take("move-money", "household-budget"))
    }

    @Test
    fun switchingBudgetForgetsTheOpenForms() {
        val state = openState()
        state.forgetBudgetViews()
        assertNull(state.ruleEditorRuleId)
        assertTrue(state.formSnapshots.isEmpty())
    }

    @Test
    fun malformedSavedFormsAreIgnored() {
        val snapshots = FormSnapshots()
        snapshots.restore(listOf("text", listOf("a", "b"), listOf(1, 2, 3, 4)), "household-budget")
        snapshots.restore("nothing", "household-budget")
        assertTrue(snapshots.isEmpty())
    }

    private val draft =
        RuleDraft(
            stage = RuleStage.PRE,
            matchAll = false,
            conditions =
                listOf(
                    RuleConditionDraft(RuleConditionField.PAYEE, ids = listOf("payee-1", "payee-2")),
                    RuleConditionDraft(RuleConditionField.AMOUNT, op = "gt", amountText = "12.50"),
                    RuleConditionDraft(RuleConditionField.IMPORTED_PAYEE, text = "Corner Market\nBakery"),
                ),
            actions =
                listOf(
                    RuleActionDraft(RuleActionKind.SET_CATEGORY, id = "category-1"),
                    RuleActionDraft(RuleActionKind.SET_CLEARED, cleared = false),
                ),
        )

    @Test
    fun aRuleEditSurvivesTheSaverForItsBudgetOnly() {
        val edit = mutableStateOf<RuleEdit?>(RuleEdit(draft, RuleDraft()))
        val forBudget = RuleEditSaver.forBudget("household-budget")
        val saved = with(forBudget) { everything.save(edit) }!!
        assertEquals(edit.value, forBudget.restore(saved)!!.value)
        assertNull(RuleEditSaver.forBudget("holiday-budget").restore(saved))
        val none = with(forBudget) { everything.save(mutableStateOf<RuleEdit?>(null)) }!!
        assertNull(forBudget.restore(none)!!.value)
    }

    @Test
    fun malformedSavedListsGiveNothingInsteadOfThrowing() {
        val forBudget = RuleEditSaver.forBudget("household-budget")
        assertNull(forBudget.restore("text"))
        val badStage = listOf("NO_SUCH_STAGE", true, emptyList<Any>(), emptyList<Any>())
        assertNull(forBudget.restore(listOf("household-budget", listOf(badStage, 5))))
        assertNull(GoalTemplateDraftSaver.restore(listOf("FIXED", 1)))
        assertNull(GoalTemplateDraftSaver.restore(listOf("NO_SUCH_KIND")))
        assertNull(ScheduleDraftValues.decode(listOf("only a name")))
        assertNull(EditedCellsSaver.restore(listOf(1, 2)))
        assertNull(BudgetGridState.Saver.restore(listOf("a|b")))
    }

    @Test
    fun aRuleEditSurvivesTheProcessEnding() {
        val restoration = StateRestorationTester(composeTestRule)
        var edited: MutableState<RuleEdit?>? = null
        var shown: RuleEdit? = null
        restoration.setContent {
            val held = rememberSaveable(saver = RuleEditSaver.forBudget("household-budget")) { mutableStateOf<RuleEdit?>(null) }
            edited = held
            shown = held.value
            val typed = held.value?.typed
            Text(typed?.conditions?.size.toString())
        }
        composeTestRule.onNodeWithText("null").assertExists()
        composeTestRule.runOnIdle { edited!!.value = RuleEdit(draft, RuleDraft()) }

        restoration.emulateSavedInstanceStateRestore()

        composeTestRule.onNodeWithText("3").assertExists()
        assertEquals(RuleEdit(draft, RuleDraft()), shown)
    }

    @Test
    fun theScheduleDraftSurvivesItsSaver() {
        val values = ScheduleDraftValues(name = "Rent", amount = "1200.00")
        assertEquals(values, ScheduleDraftValues.decode(values.encode()))
        val draft = with(ScheduleEditDraft.Saver) { everything.save(ScheduleEditDraft(values)) }!!
        assertTrue(ScheduleEditDraft.Saver.restore(draft)!!.restoredUnchecked)
    }

    @Test
    fun formsNoScreenTookAreDroppedAfterTheRestore() {
        val saved = savedAppState(openState())
        val restored = restoredAppState(saved)
        restored.formSnapshots.dropUntaken()
        assertTrue(restored.formSnapshots.isEmpty())
        restored.formSnapshots.put("schedule-sheet", "household-budget", listOf(1))
        restored.formSnapshots.dropUntaken()
        assertFalse(restored.formSnapshots.isEmpty())
    }

    @Test
    fun aGoalTemplateDraftSurvivesTheSaver() {
        val goal = GoalTemplateDraft(GoalTemplateKind.BY_DATE, amount = "1200", month = "2027-06", repeatYearly = true, months = 6)
        val saved = with(GoalTemplateDraftSaver) { everything.save(mutableStateOf(goal)) }!!
        assertEquals(goal, GoalTemplateDraftSaver.restore(saved)!!.value)
    }

    @Test
    fun theFillSheetKeepsAllEditedCellsOrNoneBeyondTheCap() {
        val cells = mutableStateMapOf<GridKey, String>()
        repeat(MAX_SAVED_EDITED_CELLS) { cells[GridKey("category-$it", "2027-01")] = "$it.00" }
        val all = EditedCellsSaver.restore(with(EditedCellsSaver) { everything.save(cells) }!!)!!
        assertEquals(MAX_SAVED_EDITED_CELLS, all.size)
        assertEquals("0.00", all[GridKey("category-0", "2027-01")])
        cells[GridKey("category-extra", "2027-01")] = "1.00"
        assertEquals(0, EditedCellsSaver.restore(with(EditedCellsSaver) { everything.save(cells) }!!)!!.size)
        val fill = with(BulkFillSaver) { everything.save(mutableStateOf(BulkFill.PERCENT)) }!!
        assertEquals(BulkFill.PERCENT, BulkFillSaver.restore(fill)!!.value)
        assertNull(BulkFillSaver.restore("gone"))
    }

    @Test
    fun theGridKeepsItsSelectionAndOpenFillSheet() {
        val grid =
            BudgetGridState().apply {
                focusOn(GridKey("category-1", "2027-01"))
                bulkOpen = true
            }
        val saved = with(BudgetGridState.Saver) { everything.save(grid) }!!
        val restored = BudgetGridState.Saver.restore(saved)!!
        assertEquals(GridKey("category-1", "2027-01"), restored.focus)
        assertTrue(restored.bulkOpen)
        assertFalse(restored.editing)
    }

    @Test
    fun aRestoredFormIsStillBehindTheAppLock() {
        val restored = restoredAppState(savedAppState(openState().apply { biometricLockEnabled = true }))
        assertEquals("rule-groceries", restored.ruleEditorRuleId)
        assertTrue(appContentLocked(restored, AppRoute.BUDGET_RULES, canAuthenticate = true, unlocked = false, holdsData = true))
        assertFalse(appContentLocked(restored, AppRoute.BUDGET_RULES, canAuthenticate = true, unlocked = true, holdsData = true))
    }

    @Test
    fun theScheduleSheetComesBackInTheModeItWasIn() {
        val open =
            ScheduleSelectionState().apply {
                selectedScheduleId = "rent"
                showScheduleEditor = true
                editKey = 2
                createValues = ScheduleDraftValues(name = "Rent")
            }
        val restored = ScheduleSelectionState()
        restored.restore(open.snapshot("edit"))
        assertEquals("rent", restored.selectedScheduleId)
        assertTrue(restored.isOpen)
        assertEquals(2, restored.editKey)
        assertEquals("Rent", restored.createValues.name)
        assertEquals("edit", restored.takeRestoredMode())
        assertEquals("menu", restored.takeRestoredMode())
        val ignored = ScheduleSelectionState().apply { restore(listOf("rent")) }
        assertFalse(ignored.isOpen)
    }
}
