@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.presentBudgetAssignment
import app.tandemforactual.ui.design.templates.AmountEntryState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real hold sheet with its keypad open, as a phone and a small phone show it at the largest text size. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class HoldSheetKeypadTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    private val session = databases.track(TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L }))

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h923dp")
    fun aTallPhoneHoldsAnAmountTypedOnTheOpenKeypad() = holdTypedAmount()

    @Test
    @Config(qualifiers = "en-rUS-w360dp-h640dp")
    fun aSmallPhoneHoldsAnAmountTypedOnTheOpenKeypad() = holdTypedAmount()

    private fun holdTypedAmount() {
        val hold = HoldSheetState(mutableStateOf(true), mutableStateOf(true), mutableStateOf(0L), AmountEntryState(keypadVisible = true))
        val figures =
            HoldSheetFigures(50_000, presentBudgetAssignment(50_000), 0, heldPending = false, heldByHandMinor = 0, autoHeldMinor = 0)
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    HoldForNextMonthSheet(
                        hold,
                        AppState().apply { selectedBudgetId = "budget" },
                        session,
                        figures,
                        rememberCoroutineScope(),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()
        "0123456789".forEach { key(it).assertIsDisplayed() }
        listOf('1', '2', '5').forEach { key(it).performClick() }
        assertEquals(125L, hold.amountMinor)
        composeTestRule.onNodeWithText("Hold amount").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) { !hold.showDialog }
        assertFalse(hold.showDialog)
    }

    private fun key(digit: Char) = composeTestRule.onNode(hasText(digit.toString()) and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
}
