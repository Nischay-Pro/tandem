package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.TextUnit
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.format.flagEmoji
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.Flagged
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FlagLeadingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) { Column { content() } }
        }
    }

    private fun spokenTexts(): List<String> =
        composeTestRule
            .onNode(hasClickAction())
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .map { it.text }

    @Test
    fun aFlaggedRowReadsTheNameOnce() {
        show { ListRow("Germany", leading = RowLeading.Flag("DE", Lucide.Globe), onClick = {}) }

        assertEquals(listOf("Germany"), spokenTexts())
        composeTestRule.onAllNodesWithText(flagEmoji("DE"), substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun theEuropeanUnionRowReadsTheNameOnce() {
        show { ListRow("European Union", leading = RowLeading.Flag("EU", Lucide.Globe), onClick = {}) }

        assertEquals(listOf("European Union"), spokenTexts())
    }

    @Test
    fun aRowWithoutAFlagFallsBackToItsIcon() {
        show { ListRow("Everywhere", leading = RowLeading.Flag(null, Lucide.Globe), onClick = {}) }

        assertEquals(listOf("Everywhere"), spokenTexts())
    }

    @Test
    fun aFlaggedHeadingHidesTheFlagFromScreenReaders() {
        show { Flagged(Region.EU, TextUnit.Unspecified) { Text("European Union") } }

        composeTestRule.onNodeWithText("European Union").assertExists()
        composeTestRule.onAllNodesWithText(flagEmoji("EU"), substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aHeadingWithoutAFlagShowsJustTheText() {
        show { Flagged(Region.GLOBAL, TextUnit.Unspecified) { Text("Everywhere") } }

        composeTestRule.onNodeWithText("Everywhere").assertExists()
    }
}
