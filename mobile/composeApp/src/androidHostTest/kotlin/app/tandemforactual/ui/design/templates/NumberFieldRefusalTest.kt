package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NumberFieldRefusalTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var year by mutableStateOf<String?>(null)

    @Test
    fun aRefusedDigitSaysSoForAMomentAndThenLeavesTheValidValueAlone() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(null) {
                    FormNumberField("year", "Birth year", NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0, integerDigits = 4), year, {
                        year =
                            it
                    })
                }
            }
        }

        composeTestRule.pressNumber("Birth year", "19851")

        assertEquals("1985", year)
        composeTestRule.onAllNodesWithText("That number is too large.").assertCountEquals(1)

        composeTestRule.mainClock.advanceTimeBy(3_500)
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText("That number is too large.").assertCountEquals(0)
        assertEquals("Birth year: 1985", composeTestRule.numberFieldText("Birth year"))
    }
}
