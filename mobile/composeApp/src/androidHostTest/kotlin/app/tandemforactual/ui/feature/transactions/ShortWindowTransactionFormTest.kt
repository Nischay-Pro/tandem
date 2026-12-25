package app.tandemforactual.ui.feature.transactions

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LocalRouteScrollState
import app.tandemforactual.ui.core.state.startAnotherTransaction
import app.tandemforactual.ui.design.templates.AMOUNT_KEYPAD_HEIGHT
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.EditTransactionForm
import app.tandemforactual.ui.feature.transactions.components.NewTransactionForm
import app.tandemforactual.ui.feature.transactions.components.TransactionFormPickerState
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ShortWindowTransactionFormTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val enterAmount =
        SemanticsMatcher("opens the amount keypad") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Enter amount" }

    private fun showNewTransaction(
        state: AppState = AppState(),
        scroll: ScrollState = ScrollState(0),
        onCreateTransaction: (String?, Boolean) -> Unit = { _, _ -> },
    ) {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalRouteScrollState provides scroll) {
                    NewTransactionForm(
                        state,
                        navigation,
                        TandemMobileSession(TandemApiClient(), null, { 0L }),
                        emptyList(),
                        TransactionFormPickerState(),
                        receiptCategories = { CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList()) },
                        onCreateTransaction = onCreateTransaction,
                    )
                }
            }
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aTransactionWithoutAPayeeCanStillBeSaved() {
        val state =
            AppState().apply {
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionPayee = ""
                newTransactionPayeeId = ""
                transactionCategory = "Groceries"
                newTransactionCategoryId = "groceries"
                transactionAmount = "12.34"
            }
        showNewTransaction(state)

        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun savingWithoutACategoryPointsAtTheCategoryInsteadOfSaving() {
        val saves = mutableListOf<Boolean>()
        val state =
            AppState().apply {
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionAmount = "12.34"
            }
        showNewTransaction(state) { _, addAnother -> saves += addAnother }

        composeTestRule.onNodeWithText("Choose a category to save this transaction.").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Save transaction").assertIsEnabled().performClick()

        composeTestRule.onNodeWithText("Choose a category to save this transaction.").assertIsDisplayed()
        assertTrue(saves.isEmpty())

        state.transactionCategory = "Groceries"
        state.newTransactionCategoryId = "groceries"
        composeTestRule.onNodeWithText("Choose a category to save this transaction.").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Save transaction").performTouchInput { longClick() }
        assertEquals(listOf(true), saves)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun saveAndAddAnotherButtonSavesAndKeepsTheAccountAndDate() {
        val saves = mutableListOf<Boolean>()
        val state =
            AppState().apply {
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionDate = "2026-11-06"
                transactionPayee = "Corner Market"
                transactionCategory = "Groceries"
                newTransactionCategoryId = "groceries"
                transactionAmount = "12.34"
            }
        val scroll = ScrollState(0)
        showNewTransaction(state, scroll) { _, addAnother ->
            saves += addAnother
            startAnotherTransaction(state)
        }

        composeTestRule
            .onNodeWithText("Save and add another")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(true), saves)
        assertEquals(0, scroll.value)
        assertEquals("checking", state.newTransactionAccountId)
        assertEquals("2026-11-06", state.transactionDate)
        assertEquals("", state.transactionPayee)
        assertEquals("", state.newTransactionCategoryId)
        composeTestRule.onNodeWithText("Save and add another").assertExists()
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp")
    fun longPressAddAnotherReturnsToTheTopWithTheKeypadOpen() {
        val state =
            AppState().apply {
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionCategory = "Groceries"
                newTransactionCategoryId = "groceries"
                transactionAmount = "12.34"
            }
        val scroll = ScrollState(0)
        showNewTransaction(state, scroll) { _, _ -> startAnotherTransaction(state) }

        composeTestRule.onNodeWithText("Save and add another").performScrollTo()
        assertTrue(scroll.value > 0)
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()

        composeTestRule.onNodeWithContentDescription("Save transaction").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertEquals(0, scroll.value)
        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun saveAndAddAnotherButtonPointsAtAMissingCategoryInsteadOfSaving() {
        val saves = mutableListOf<Boolean>()
        val state =
            AppState().apply {
                newTransactionAccountId = "checking"
                transactionAccount = "Checking"
                transactionAmount = "12.34"
            }
        showNewTransaction(state) { _, addAnother -> saves += addAnother }

        composeTestRule.onNodeWithText("Save and add another").performScrollTo().performClick()

        composeTestRule.onNodeWithText("Choose a category to save this transaction.").assertIsDisplayed()
        assertTrue(saves.isEmpty())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun editingATransactionHasNoSaveAndAddAnother() {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                EditTransactionForm(
                    AppState(),
                    navigation,
                    TandemMobileSession(TandemApiClient(), null, { 0L }),
                    emptyList(),
                    TransactionFormPickerState(),
                    onSaveTransaction = { _, _ -> },
                    onDeleteTransaction = {},
                )
            }
        }

        composeTestRule.onNodeWithText("Notes").assertExists()
        composeTestRule.onNodeWithText("Save and add another").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun tallWindowOpensWithTheFullKeypadUnderTheForm() {
        showNewTransaction()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().assertHeightIsEqualTo(AMOUNT_KEYPAD_HEIGHT)
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w411dp-h500dp")
    fun shortWindowStartsWithTheKeypadClosedAndKeepsActionsVisibleWhenItOpens() {
        showNewTransaction()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()

        composeTestRule.onNode(enterAmount).performClick()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().assertHeightIsEqualTo(200.dp)
        composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp")
    fun wideShortWindowPutsTheKeypadBesideTheForm() {
        showNewTransaction()

        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().assertWidthIsEqualTo(336.dp)
        val cancel = composeTestRule.onNodeWithText("Cancel").assertIsDisplayed()
        val pad = keypad.getBoundsInRoot()
        val button = cancel.getBoundsInRoot()
        assertTrue(button.top >= pad.bottom - 1.dp && button.left >= pad.left - 1.dp, "the buttons $button sit under the keypad $pad")
    }

    private fun assertNarrowestBesideWindowShowsEverything() {
        showNewTransaction()

        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()
        assertEquals(280.dp, keypad.getBoundsInRoot().width)
        "0123456789".forEach { digit ->
            val key =
                composeTestRule
                    .onNode(hasText(digit.toString()) and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
                    .getBoundsInRoot()
            assertTrue(key.width >= 48.dp && key.height >= 48.dp, "the $digit key is ${key.width} x ${key.height}")
        }
        composeTestRule.onNode(enterAmount).assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Save transaction").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w530dp-h360dp")
    fun theNarrowestBesideWindowKeepsEveryKeyTheAmountAndBothButtons() = assertNarrowestBesideWindowShowsEverything()

    @Test
    @Config(qualifiers = "w530dp-h360dp", fontScale = 2f)
    fun theNarrowestBesideWindowKeepsEveryKeyTheAmountAndBothButtonsAtBigText() = assertNarrowestBesideWindowShowsEverything()
}
