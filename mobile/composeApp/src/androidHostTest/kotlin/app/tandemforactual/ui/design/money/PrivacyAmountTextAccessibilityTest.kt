package app.tandemforactual.ui.design.money

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.format.AppLocaleEnvironment
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivacyAmountTextAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun hiddenAmountActionsAndStateFollowTheSelectedLanguage() {
        val deviceLocale = Locale.getDefault()
        try {
            composeTestRule.setContent {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    AppLocaleEnvironment("de") {
                        PrivacyAmountText(text = "123", privacyModeEnabled = true)
                    }
                }
            }

            val hidden = composeTestRule.onNodeWithContentDescription("Betrag ausgeblendet")
            composeTestRule.onNodeWithText("123", useUnmergedTree = true).assertDoesNotExist()
            composeTestRule.onNodeWithContentDescription("123", useUnmergedTree = true).assertDoesNotExist()
            val hiddenSemantics = hidden.fetchSemanticsNode().config
            assertEquals(
                "Ausgeblendet. Tippen, um den Betrag kurz anzuzeigen.",
                hiddenSemantics.getOrNull(SemanticsProperties.StateDescription),
            )
            assertEquals("Betrag anzeigen", hiddenSemantics.getOrNull(SemanticsActions.OnClick)?.label)

            hidden.performClick()

            val visible = composeTestRule.onNodeWithContentDescription("123")
            val visibleSemantics = visible.fetchSemanticsNode().config
            assertEquals("Vorübergehend sichtbar.", visibleSemantics.getOrNull(SemanticsProperties.StateDescription))
            assertEquals("Betrag ausblenden", visibleSemantics.getOrNull(SemanticsActions.OnClick)?.label)

            visible.performClick()
            composeTestRule.onNodeWithContentDescription("Betrag ausgeblendet").assertExists()
            composeTestRule.onNodeWithText("123", useUnmergedTree = true).assertDoesNotExist()
            composeTestRule.onNodeWithContentDescription("123", useUnmergedTree = true).assertDoesNotExist()
            assertEquals(
                "Betrag anzeigen",
                composeTestRule
                    .onNodeWithContentDescription("Betrag ausgeblendet")
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsActions.OnClick)
                    ?.label,
            )
        } finally {
            Locale.setDefault(deviceLocale)
        }
    }
}
