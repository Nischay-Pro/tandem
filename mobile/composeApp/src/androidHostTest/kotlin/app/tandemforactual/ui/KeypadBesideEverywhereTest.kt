package app.tandemforactual.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.AccountForeignFeeSection
import app.tandemforactual.ui.feature.budget.components.HoldForNextMonthSheet
import app.tandemforactual.ui.feature.budget.components.HoldSheetFigures
import app.tandemforactual.ui.feature.budget.components.HoldSheetState
import app.tandemforactual.ui.feature.retirement.RetirementSetupScreen
import app.tandemforactual.ui.feature.schedules.UpcomingSchedulesScreen
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PORTRAIT = "en-rUS-w411dp-h923dp"
private const val LANDSCAPE = "en-rUS-w923dp-h411dp"
private const val BIG_TEXT = 2f

/** The real screens with a number field, in a portrait and a landscape window, at normal and double text size. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class KeypadBesideEverywhereTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
    private val accounts = listOf(LiveAccountSummary("checking", "Checking", 120_000, AccountKind.BANK, offBudget = false))
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private fun budget(format: String = "comma-dot") = BudgetDisplaySettings("USD", "$", 2, format, false, null, false)

    private fun transactionState(format: String = "comma-dot") =
        AppState().apply {
            selectedBudgetId = BUDGET
            budgetDisplaySettings = budget(format)
            newTransactionAccountId = "checking"
            transactionAccount = "Checking"
            transactionCategory = "Groceries"
            newTransactionCategoryId = "groceries"
            transactionAmount = ""
        }

    private fun show(
        fontScale: Float,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun showNewTransaction(
        state: AppState,
        fontScale: Float,
    ) = show(fontScale) {
        CompositionLocalProvider(LocalRouteScrollState provides ScrollState(0)) {
            NewTransactionForm(
                state,
                navigation,
                session,
                emptyList(),
                TransactionFormPickerState(),
                receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                onCreateTransaction = { _, _ -> },
            )
        }
    }

    private fun showSchedule(fontScale: Float) {
        val state = AppState().apply { selectedBudgetId = BUDGET }
        show(fontScale) { UpcomingSchedulesScreen(state, session, emptyList(), accounts, emptyList()) }
        composeTestRule.onNodeWithText("Add schedule").performClick()
        composeTestRule.waitForIdle()
    }

    private fun keypad() = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()

    private fun field(label: String) = composeTestRule.onAllNodes(hasContentDescription(label, substring = true) and hasClickAction())[0]

    private fun key(description: String) =
        composeTestRule
            .onNode(hasContentDescription(description) and hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
            .getUnclippedBoundsInRoot()

    private fun bounds(node: SemanticsNodeInteraction): DpRect = node.getUnclippedBoundsInRoot()

    private fun assertDocked(
        label: String,
        save: SemanticsNodeInteraction,
        windowHeight: Int,
    ) {
        composeTestRule.waitForIdle()
        val pad = keypad()
        val at = bounds(field(label))
        val button = bounds(save)
        assertTrue(pad.bottom <= windowHeight.dp + 1.dp, "the keypad $pad ends inside the window")
        assertTrue(at.top >= 0.dp && (at.top + at.bottom) / 2 <= pad.top, "the field $at sits above the keypad $pad")
        assertTrue(button.bottom <= pad.top + 1.dp || button.top >= pad.bottom - 1.dp, "Save $button isn't covered by the keypad $pad")
        assertTrue(button.top >= 0.dp && button.bottom <= windowHeight.dp + 1.dp, "Save $button is inside the window")
    }

    private fun assertApart(
        label: String,
        save: SemanticsNodeInteraction,
        windowHeight: Int,
    ) {
        composeTestRule.waitForIdle()
        val pad = keypad()
        val at = bounds(field(label))
        val button = bounds(save)
        assertTrue(at.top >= 0.dp && at.bottom <= windowHeight.dp, "the field $at is in the window")
        assertTrue(at.right <= pad.left + 1.dp || at.left >= pad.right - 1.dp, "the field $at doesn't overlap the keypad $pad")
        assertTrue(button.top >= pad.bottom - 1.dp && button.bottom <= windowHeight.dp + 1.dp, "Save $button sits under the keypad $pad")
    }

    private fun assertBeside(
        label: String,
        save: SemanticsNodeInteraction,
        windowHeight: Int,
    ) {
        composeTestRule.waitForIdle()
        val pad = keypad()
        val at = bounds(field(label))
        val button = bounds(save)
        assertTrue(at.top >= 0.dp && at.bottom <= windowHeight.dp, "the field $at is in the window")
        assertTrue(at.right <= pad.left + 1.dp, "the field $at sits left of the keypad $pad")
        assertTrue(pad.top >= 0.dp, "the keypad $pad starts inside the window")
        assertTrue(button.top >= pad.bottom - 1.dp && button.bottom <= windowHeight.dp + 1.dp, "Save $button sits under the keypad $pad")
        assertTrue(button.left >= pad.left - 1.dp, "Save $button sits in the keypad's column $pad")
    }

    private fun step(
        name: String,
        action: () -> Unit,
    ) {
        try {
            action()
        } catch (error: Throwable) {
            throw AssertionError(
                "$name: " + error.toString().replace('\n', ' ').take(400) + " AT " + error.stackTrace.take(3).joinToString(),
                error,
            )
        }
    }

    private fun saveTransaction() = composeTestRule.onNodeWithContentDescription("Save transaction")

    private fun openAmount() {
        composeTestRule.onNodeWithContentDescription("Enter amount", substring = true).performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun addTransactionPutsTheKeypadAndSaveOnTheRightInALandscapeWindow() {
        showNewTransaction(transactionState(), 1f)
        assertBeside("Amount", saveTransaction(), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun addTransactionPutsTheKeypadAndSaveOnTheRightInALandscapeWindowAtDoubleTextSize() {
        showNewTransaction(transactionState(), BIG_TEXT)
        assertBeside("Amount", saveTransaction(), 411)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun addTransactionDocksTheKeypadInAPortraitWindow() {
        showNewTransaction(transactionState(), 1f)
        assertDocked("Amount", saveTransaction(), 923)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun addTransactionDocksTheKeypadInAPortraitWindowAtDoubleTextSize() {
        showNewTransaction(transactionState(), BIG_TEXT)
        val pad = keypad()
        assertTrue(pad.bottom <= 923.dp + 1.dp, "the keypad $pad ends inside the window")
        bounds(saveTransaction()).also { assertTrue(it.bottom <= 923.dp + 1.dp, "Save $it is inside the window") }
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theScheduleFormKeepsItsFieldKeypadAndSaveTogetherInTheLandscapePane() {
        showSchedule(1f)
        composeTestRule.pressNumber("Amount", "1")
        assertApart("Amount", composeTestRule.onNodeWithContentDescription("Add schedule"), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theScheduleFormKeepsItsFieldKeypadAndSaveTogetherInTheLandscapePaneAtDoubleTextSize() {
        showSchedule(BIG_TEXT)
        composeTestRule.pressNumber("Amount", "1")
        assertApart("Amount", composeTestRule.onNodeWithContentDescription("Add schedule"), 411)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theScheduleFormKeepsTheKeypadUnderItsFieldInAPortraitWindow() {
        showSchedule(1f)
        composeTestRule.pressNumber("Amount", "1")
        assertDocked("Amount", composeTestRule.onNodeWithContentDescription("Add schedule"), 923)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theScheduleFormKeepsTheKeypadUnderItsFieldAtDoubleTextSize() {
        showSchedule(BIG_TEXT)
        composeTestRule.pressNumber("Amount", "1")
        assertTrue(keypad().bottom <= 923.dp + 1.dp)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun hardwareKeysEditTheAmountOnTheNewGrid() =
        step("hardwareKeysEditTheAmountOnTheNewGrid") {
            val state = transactionState()
            showNewTransaction(state, 1f)
            step("first key") { composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput { pressKey(Key.Four) } }
            step("more keys") {
                composeTestRule.onRoot().performKeyInput { listOf(Key.Two, Key.Period, Key.Five, Key.Nine).forEach { pressKey(it) } }
            }
            assertEquals("42.59", state.transactionAmount)
            step("backspace") { composeTestRule.onRoot().performKeyInput { pressKey(Key.Backspace) } }
            assertEquals("42.50", state.transactionAmount)
        }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aCommaDecimalSeparatorShowsAndTypesOnTheGrid() =
        step("aCommaDecimalSeparatorShowsAndTypesOnTheGrid") {
            val state = transactionState("dot-comma")
            showNewTransaction(state, 1f)
            key("Decimal separator")
            step("first key") { composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput { pressKey(Key.Four) } }
            step("more keys") { composeTestRule.onRoot().performKeyInput { listOf(Key.Two, Key.Comma, Key.Five).forEach { pressKey(it) } } }
            assertEquals("42.50", state.transactionAmount.replace(',', '.'))
        }

    @Test
    @Config(qualifiers = "ar-rEG-ldrtl-w411dp-h923dp")
    fun anArabicWindowKeepsTheDigitsInTheSamePlaces() {
        showNewTransaction(transactionState(), 1f)
        val keys = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        val bounds = (0 until keys.fetchSemanticsNodes().size).map { keys[it].getUnclippedBoundsInRoot() }
        val topRow = bounds.filter { it.top == bounds.minOf { key -> key.top } }.sortedBy { it.left }
        val delete = key("Delete last digit")
        assertTrue(delete.right >= bounds.maxOf { it.right }, "the delete key $delete stays on the right")
        assertTrue(topRow.size >= 4 && topRow.last().left == delete.left, "the top row ends with delete: $topRow")
    }

    private fun splitState() =
        transactionState().apply {
            transactionAmount = "50.00"
            transactionSplit =
                TransactionSplitDraft(listOf(SplitLine(1, "30.00", "food", "Food"), SplitLine(2, "", "home", "Home")))
        }

    private fun openHomePart() {
        composeTestRule
            .onNode(hasContentDescription("Amount for Home", substring = true) and hasClickAction())
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aSplitPartsKeypadAndSaveSitOnTheRight() {
        showNewTransaction(splitState(), 1f)
        openHomePart()
        assertBeside("Amount for Home", saveTransaction(), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun aSplitPartsKeypadAndSaveSitOnTheRightAtDoubleTextSize() {
        showNewTransaction(splitState(), BIG_TEXT)
        openHomePart()
        assertBeside("Amount for Home", saveTransaction(), 411)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aSplitPartsKeypadDocksInAPortraitWindow() {
        showNewTransaction(splitState(), 1f)
        openHomePart()
        assertDocked("Amount for Home", saveTransaction(), 923)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun aSplitPartsKeypadDocksInAPortraitWindowAtDoubleTextSize() {
        showNewTransaction(splitState(), BIG_TEXT)
        openHomePart()
        assertTrue(keypad().bottom <= 923.dp + 1.dp)
    }

    private fun showFeeSheet(fontScale: Float) {
        val card = LiveAccountSummary("visa", "Travel card", -12_000L, AccountKind.CREDIT_CARD, offBudget = false)
        val state =
            AppState().apply {
                selectedBudgetId = BUDGET
                budgetDisplaySettings = budget()
            }
        with(session.planning) { databases.scope().observe(BUDGET) }
        show(fontScale) { AccountForeignFeeSection(card, null, null, state, session) }
        composeTestRule.onNodeWithText("Fee and how it’s recorded").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.pressNumber("Percent of each purchase", "2")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theForeignFeePercentFieldKeypadAndSaveSitOnTheRight() {
        showFeeSheet(1f)
        assertBeside("Percent of each purchase", composeTestRule.onNodeWithText("Save fee"), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theForeignFeePercentFieldKeypadAndSaveSitOnTheRightAtDoubleTextSize() {
        showFeeSheet(BIG_TEXT)
        assertBeside("Percent of each purchase", composeTestRule.onNodeWithText("Save fee"), 411)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theForeignFeePercentFieldKeypadDocksInAPortraitWindow() {
        showFeeSheet(1f)
        assertDocked("Percent of each purchase", composeTestRule.onNodeWithText("Save fee"), 923)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theForeignFeePercentFieldKeypadDocksInAPortraitWindowAtDoubleTextSize() {
        showFeeSheet(BIG_TEXT)
        assertTrue(keypad().bottom <= 923.dp + 1.dp)
    }

    private fun showHold(fontScale: Float) {
        val hold = HoldSheetState(mutableStateOf(true), mutableStateOf(true), mutableStateOf(0L))
        val state = AppState().apply { budgetDisplaySettings = budget() }
        val figures =
            HoldSheetFigures(50_000, presentBudgetAssignment(50_000), 0, heldPending = false, heldByHandMinor = 0, autoHeldMinor = 0)
        show(fontScale) { HoldForNextMonthSheet(hold, state, session, figures, rememberCoroutineScope()) }
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theHoldKeypadAndHoldButtonSitOnTheRight() {
        showHold(1f)
        assertBeside("Amount", composeTestRule.onNodeWithText("Hold amount"), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theHoldKeypadAndHoldButtonSitOnTheRightAtDoubleTextSize() {
        showHold(BIG_TEXT)
        assertBeside("Amount", composeTestRule.onNodeWithText("Hold amount"), 411)
    }

    private fun showWizard(fontScale: Float) {
        val profiles = listOf(RetirementProfile(Hsa.id, family = true))
        val state = AppState().apply { selectedBudgetId = BUDGET }
        with(session.planning) { databases.scope().observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, null)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
        show(fontScale) { RetirementSetupScreen(state, navigation, session, emptyList()) }
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasContentDescription("Year you were born", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.pressNumber("Year you were born", "1")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theRetirementSetupKeypadAndFinishSitOnTheRight() {
        showWizard(1f)
        assertBeside("Year you were born", composeTestRule.onNodeWithText("Finish"), 411)
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun theRetirementSetupKeypadAndFinishSitOnTheRightAtDoubleTextSize() {
        showWizard(BIG_TEXT)
        assertBeside("Year you were born", composeTestRule.onNodeWithText("Finish"), 411)
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun theRetirementSetupKeypadDocksAboveItsButtonsInAPortraitWindow() {
        showWizard(1f)
        assertDocked("Year you were born", composeTestRule.onNodeWithText("Finish"), 923)
    }

    private fun foldWithAKeyboardAndCheckSave(windowHeight: Int) {
        val state = transactionState()
        showNewTransaction(state, 1f)
        val before = bounds(saveTransaction())
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).performKeyInput { pressKey(Key.Four) }
        composeTestRule.waitForIdle()
        assertEquals("0.04", state.transactionAmount)
        assertEquals(0.dp, keypad().let { it.bottom - it.top }, "the keypad has folded away")
        val after = bounds(saveTransaction().assertIsDisplayed())
        assertTrue(after.bottom <= windowHeight.dp + 1.dp, "Save $after is inside the window")
        assertEquals(before.left, after.left, "Save stays in its column")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun saveStaysReachableWhenAKeyboardFoldsTheKeypadInALandscapeWindow() = foldWithAKeyboardAndCheckSave(411)

    @Test
    @Config(qualifiers = PORTRAIT)
    fun saveStaysReachableWhenAKeyboardFoldsTheKeypadInAPortraitWindow() = foldWithAKeyboardAndCheckSave(923)
}
