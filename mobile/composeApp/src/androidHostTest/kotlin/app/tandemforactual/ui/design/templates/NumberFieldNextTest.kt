package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class NumberFieldNextTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var minimum by mutableStateOf<String?>(null)
    private var maximum by mutableStateOf<String?>(null)
    private lateinit var keypad: NumberKeypadState

    private fun show(tone: String?) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ProvideNumberKeypad(DecimalSeparators('.', ',')) { state ->
                    keypad = state
                    Column {
                        FormNumberField(
                            "min",
                            "Minimum",
                            NumberFieldSpec(NumberKind.MONEY, 2),
                            minimum,
                            { minimum = it },
                            prominentTone = tone,
                        )
                        FormNumberField(
                            "max",
                            "Maximum",
                            NumberFieldSpec(NumberKind.MONEY, 2),
                            maximum,
                            { maximum = it },
                            prominentTone = tone,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun nextFromMinimum() {
        composeTestRule.runOnIdle { keypad.open("min") }
        composeTestRule.runOnIdle {
            val actions = keypad.actionsFor(requireNotNull(keypad.active))
            assertTrue(actions.hasNext, "a field below is reachable")
            actions.onDone()
        }
        composeTestRule.waitForIdle()
        assertEquals("max", keypad.activeId)
    }

    @Test
    fun nextOnTheFirstProminentAmountGoesToTheSecond() {
        show(INCOME)
        nextFromMinimum()
    }

    @Test
    fun nextOnTheFirstPlainFieldGoesToTheSecond() {
        show(null)
        nextFromMinimum()
    }
}
