package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.design.templates.Heading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SectionHeadingSemanticsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun pageAndSectionTitlesAreHeadingsButTheirDetailsAreNot() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    Heading("Budget", "March")
                    SectionCard("Accounts", detail = "3 open") { Text("Checking") }
                    CollapsibleSectionCard("Closed", expanded = true, onToggleExpanded = {}) { Text("Old card") }
                }
            }
        }

        listOf("Budget", "Accounts", "Closed").forEach {
            composeTestRule.onNode(hasText(it) and isHeading).assertExists()
        }
        listOf("March", "3 open", "Checking", "Old card").forEach {
            composeTestRule.onNode(hasText(it) and isHeading).assertDoesNotExist()
        }
    }
}
