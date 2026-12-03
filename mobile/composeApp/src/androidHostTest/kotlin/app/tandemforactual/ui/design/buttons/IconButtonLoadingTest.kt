package app.tandemforactual.ui.design.buttons

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconButtonLoadingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loadingKeepsTheButtonsSizeAndPausesIt() {
        var loading by mutableStateOf(false)
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemIconButton(Lucide.RefreshCw, "Refresh budgets", loading = loading, onClick = { clicks += 1 })
            }
        }
        val button = composeTestRule.onNodeWithContentDescription("Refresh budgets")
        val idleBounds = button.fetchSemanticsNode().boundsInRoot
        button.assertIsEnabled().performClick()
        assertEquals(1, clicks)

        loading = true
        composeTestRule.waitForIdle()

        val busy = composeTestRule.onNodeWithContentDescription("Refresh budgets")
        assertEquals(idleBounds, busy.fetchSemanticsNode().boundsInRoot)
        busy
            .assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
            .performClick()
        assertEquals(1, clicks)
    }
}
