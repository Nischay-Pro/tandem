package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.Role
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
import com.composables.icons.lucide.X
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconButtonAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun iconActionExposesItsNameRoleAndEnabledState() {
        var clicks = 0
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    TandemIconButton(Lucide.X, "Close", onClick = { clicks++ })
                    TandemIconButton(Lucide.X, "Unavailable", enabled = false, onClick = { clicks++ })
                }
            }
        }
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        composeTestRule
            .onNodeWithContentDescription("Close")
            .assert(button)
            .assertIsEnabled()
            .performClick()
        composeTestRule.onNodeWithContentDescription("Unavailable").assert(button).assertIsNotEnabled()
        composeTestRule.runOnIdle { assertEquals(1, clicks) }
    }
}
