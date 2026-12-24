package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommitSumWhenLeavingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var amount by mutableStateOf<String?>(null)
    private var present by mutableStateOf(true)
    private var focused by mutableStateOf(true)
    private lateinit var keypad: NumberKeypadState

    private val window =
        object : WindowInfo {
            override val isWindowFocused: Boolean get() = focused
        }

    private fun show() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    ProvideNumberKeypad(DecimalSeparators('.', ',')) { state ->
                        keypad = state
                        if (present) {
                            CommitSumWhenLeaving(state)
                            FormNumberField("amount", "Amount", NumberFieldSpec(NumberKind.MONEY, 2), amount, { amount = it })
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { keypad.open("amount") }
    }

    private fun type(vararg keys: String) {
        composeTestRule.runOnIdle {
            val actions = keypad.actionsFor(requireNotNull(keypad.active))
            keys.forEach { if (it.length == 1 && it[0].isDigit()) actions.onDigit(it.toInt()) else actions.onOperator(it) }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun aSumWaitingWhenTheFormLeavesIsWorkedOut() {
        show()
        type("1", "5", "+", "2")
        present = false
        composeTestRule.waitForIdle()
        assertEquals("0.17", amount)
    }

    @Test
    fun aSumWaitingWhenTheWindowLosesFocusIsWorkedOut() {
        show()
        type("1", "5", "+", "2")
        focused = false
        composeTestRule.waitForIdle()
        assertEquals("0.17", amount)
    }

    @Test
    fun anUnfinishedSumCommitsNothingMoreThanTheFirstNumber() {
        show()
        type("1", "5", "+")
        focused = false
        composeTestRule.waitForIdle()
        assertEquals("0.15", amount)
    }
}
