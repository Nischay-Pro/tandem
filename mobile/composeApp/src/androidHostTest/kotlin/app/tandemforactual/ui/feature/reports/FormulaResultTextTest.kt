package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.formula.FormulaOutcome
import app.tandemforactual.data.store.FormulaCardMeta
import app.tandemforactual.data.store.FormulaCardResult
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormulaResultTextTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aFilterTandemCannotApplyIsNamedInsteadOfAFigure() {
        val meta = FormulaCardMeta("", "=QUERY(\"q\")", "", true, null, null)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                FormulaResultText(meta, FormulaCardResult(FormulaOutcome.UnsupportedFilter, null), null, hideAmounts = false)
            }
        }
        composeTestRule.onNodeWithText("This card uses a filter Tandem can’t apply yet. See it in Actual.").assertExists()
    }
}
