package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.design.feedback.ProgressBar
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ButtonSemanticsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val busy = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)

    @Test
    fun sheetTitlesAreHeadingsAndBusyButtonsSaySo() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    TandemModalHeader("Edit rule", onClose = {})
                    TandemActionButton("Save rule", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), loading = true) {}
                    TandemActionButton("Delete", TandemActionButtonTone.DESTRUCTIVE, loading = true) {}
                    TandemActionButton("Cancel", TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth()) {}
                    ProgressBar(0.25f, Color.Red)
                }
            }
        }
        composeTestRule.onNode(hasText("Edit rule") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
        composeTestRule.onNode(hasText("Save rule") and busy).assertExists()
        composeTestRule.onNode(hasText("Delete") and busy).assertExists()
        composeTestRule.onNode(hasText("Cancel") and busy).assertDoesNotExist()
        composeTestRule
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0.25f, 0f..1f)))
            .assertExists()
    }
}
