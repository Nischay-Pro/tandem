package app.tandemforactual.ui.design.templates

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionAmountFieldAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun amountErrorIsAssociatedWithTheControlAndClearsWhenCorrected() {
        val error = mutableStateOf<String?>("Enter a positive amount")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionAmountField("1.00", 100, "expense", onShowKeypad = {}, errorMessage = error.value)
            }
        }
        val amount = composeTestRule.onNodeWithContentDescription("Amount, 1.00")
        amount.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Enter a positive amount"))
        composeTestRule.runOnIdle { error.value = null }
        amount.assert(!SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
    }
}
