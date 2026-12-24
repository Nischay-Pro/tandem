package app.tandemforactual.ui.design.templates

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.numberFieldText
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NumberFieldEmptyTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(value: String?) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                    FormNumberField("limit", "Credit limit", NumberFieldSpec(NumberKind.MONEY, 2), value, {}, optional = true)
                }
            }
        }
    }

    @Test
    fun anEmptyFieldIsAnnouncedAsEmptyWithItsHint() {
        show(null)

        assertEquals("Credit limit (optional): Empty (0.00)", composeTestRule.numberFieldText("Credit limit"))
        composeTestRule.onAllNodesWithText("0.00", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun aRealZeroIsAnnouncedAsAValue() {
        show("0")

        assertEquals("Credit limit (optional): 0.00", composeTestRule.numberFieldText("Credit limit"))
    }
}
