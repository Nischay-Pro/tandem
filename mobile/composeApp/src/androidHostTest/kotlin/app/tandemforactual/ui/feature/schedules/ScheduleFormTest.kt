package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.ISAPPROX_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.format.budgetSeparators
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.NumberKeypadState
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.actionsFor
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftProblem
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormActions
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormBody
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormFooter
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ScheduleFormTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var saved = 0
    private var cancelled = 0

    private lateinit var keypad: NumberKeypadState

    private fun show(
        draft: ScheduleEditDraft,
        fontScale: Float = 1f,
        state: AppState = AppState(),
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    val session = TandemMobileSession(TandemApiClient(), null, { 0L })
                    val options = ScheduleFormOptions(emptyList(), emptyList(), emptyList())
                    ProvideNumberKeypad(budgetSeparators(state.budgetDisplaySettings?.numberFormat)) { shared ->
                        keypad = shared
                        Column {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                ScheduleFormBody(state, session, draft, options, shared)
                            }
                            ScheduleFormFooter(false, ScheduleFormActions("Save schedule") { saved += 1 }, shared) { cancelled += 1 }
                        }
                    }
                }
            }
        }
    }

    private fun type(vararg keys: String) {
        composeTestRule.runOnIdle {
            val actions = keypad.actionsFor(requireNotNull(keypad.active))
            keys.forEach { key ->
                when (key) {
                    "." -> requireNotNull(actions.onDecimal).invoke()
                    "+", "÷" -> actions.onOperator(key)
                    else -> actions.onDigit(key.toInt())
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun draft(rule: String = IS_OPERATOR) = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = rule))

    @Test
    fun aNewFormShowsNoErrorBeforeAnythingIsTypedOrSaved() {
        show(draft())
        composeTestRule.onNodeWithText("Fix the problem shown above, then save again.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Enter a schedule name.").assertDoesNotExist()
    }

    @Test
    fun aFailedSaveShowsTheProblemOnTheForm() {
        val failed =
            draft().also {
                it.editError = ScheduleDraftProblem.AMOUNT_INVALID
                it.editErrorField = AMOUNT_FIELD
            }
        show(failed)
        composeTestRule.onNodeWithText("Enter a valid amount.").assertExists()
    }

    @Test
    fun theMaximumAmountShowsOnlyForBetweenTwoAmounts() {
        show(draft(IS_OPERATOR))
        composeTestRule.onNodeWithText("Maximum amount").assertDoesNotExist()
        composeTestRule.onNodeWithText("Amount").assertExists()
    }

    @Test
    fun betweenTwoAmountsAsksForAMinimumAndAMaximum() {
        show(draft(IS_BETWEEN_OPERATOR))
        composeTestRule.onNodeWithText("Minimum amount").assertExists()
        composeTestRule.onNodeWithText("Maximum amount").performScrollTo().assertExists()
    }

    @Test
    fun cancelAndSaveAreInTheFooter() {
        show(draft())
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, saved)
        assertEquals(1, cancelled)
    }

    @Test
    fun anAboutAmountAsksForOneAmount() {
        show(draft(ISAPPROX_OPERATOR))
        composeTestRule.onNodeWithText("Amount").assertExists()
        composeTestRule.onNodeWithText("Maximum amount").assertDoesNotExist()
    }

    @Test
    fun anExistingScheduleShowsItsName() {
        show(ScheduleEditDraft(ScheduleDraftValues(name = "Rent", amount = "1200.00", date = "2026-03-01", amountRule = IS_OPERATOR)))
        composeTestRule.onNodeWithText("Rent").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp")
    fun theFooterStaysReachableInTheSmallestWindow() {
        show(draft())
        composeTestRule.onNodeWithContentDescription("Save schedule").assertExists()
        composeTestRule.onNodeWithText("Cancel").assertExists()
    }

    @Test
    @Config(qualifiers = "w320dp-h470dp")
    fun theFormWorksAtDoubleTextSizeInTheSmallestWindow() {
        show(draft(IS_BETWEEN_OPERATOR), fontScale = 2f)
        composeTestRule.onNodeWithText("Maximum amount").performScrollTo().assertExists()
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        assertEquals(1, saved)
    }

    @Test
    fun savingWorksOutAWaitingSumFirst() {
        val values = draft()
        show(values)
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        type("1", "5", "+", "2")
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        assertEquals(1, saved)
        assertTrue("0.17" in values.amountDraft, values.amountDraft)
        assertNull(keypad.activeId)
    }

    @Test
    fun aSumThatCannotBeWorkedOutKeepsTheKeypadOpenAndSavesNothing() {
        val values = draft()
        show(values)
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        type("1", "5", "÷", "0")
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        assertEquals(0, saved)
        assertEquals(AMOUNT_FIELD, keypad.activeId)
    }

    @Test
    fun anAmountIsTypedInTheBudgetsOwnNumberFormat() {
        val values = draft()
        val state = AppState().apply { budgetDisplaySettings = BudgetDisplaySettings("EUR", "€", 2, "dot-comma", false, "before", false) }
        show(values, state = state)
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        type("1", "2", "3", "4", "5", "6")
        assertTrue("1.234,56" in values.amountDraft, values.amountDraft)
    }

    @Test
    fun anEmptyAmountStaysEmptyAndZeroStaysZero() {
        val values = draft()
        show(values)
        assertEquals("", values.amountDraft)
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        type("0")
        assertTrue(values.amountDraft.isEmpty() || "0.00" in values.amountDraft, values.amountDraft)
        composeTestRule.runOnIdle { keypad.close() }
        assertEquals(false, values.hasChanges && values.amountDraft.isEmpty())
    }

    @Test
    fun anAmountPastedThatCannotBeReadKeepsTheOldAmount() {
        val values = ScheduleEditDraft(ScheduleDraftValues(amount = "50.00", date = "2026-03-01", amountRule = IS_OPERATOR))
        show(values)
        composeTestRule.runOnIdle {
            keypad.open(AMOUNT_FIELD)
            keypad.paste(AMOUNT_FIELD, "abc")
        }
        composeTestRule.waitForIdle()
        assertEquals("50.00", values.amountDraft)
    }

    @Test
    fun anExistingRangeThatCrossesZeroOpensAndClosesUnchanged() {
        val values =
            ScheduleEditDraft(
                ScheduleDraftValues(amount = "-10.00", amountMax = "20.00", date = "2026-03-01", amountRule = IS_BETWEEN_OPERATOR),
            )
        show(values)
        composeTestRule.runOnIdle {
            keypad.open(AMOUNT_FIELD)
            keypad.close()
            keypad.open("maximum")
            keypad.close()
        }
        assertEquals("-10.00", values.amountDraft)
        assertEquals("20.00", values.amountMaxDraft)
        assertEquals(false, values.hasChanges)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun nextOnTheMinimumAmountGoesToTheMaximumAmount() {
        show(draft(IS_BETWEEN_OPERATOR))
        composeTestRule.runOnIdle { keypad.open(AMOUNT_FIELD) }
        composeTestRule.runOnIdle {
            val actions = keypad.actionsFor(requireNotNull(keypad.active))
            assertTrue(actions.hasNext, "a field below is reachable")
            actions.onDone()
        }
        composeTestRule.waitForIdle()
        assertEquals("maximum", keypad.activeId)
    }
}
