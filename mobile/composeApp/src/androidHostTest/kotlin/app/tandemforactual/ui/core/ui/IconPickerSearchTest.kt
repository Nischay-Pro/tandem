package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconPickerSearchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun typingASearchLoadsTheIconLibrary() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                IconPickerSheet(
                    visible = true,
                    itemName = "Checking",
                    choices = accountIconLibrary,
                    selectedKey = null,
                    automaticIcon = Lucide.WalletCards,
                    tint = null,
                    onPick = {},
                    onDismiss = {},
                )
            }
        }
        composeTestRule.onNode(hasSetTextAction()).performTextInput("zzzz")
        composeTestRule.waitUntil(10_000) {
            composeTestRule.onAllNodesWithText("Searching icon library…").fetchSemanticsNodes().isEmpty()
        }
    }
}
