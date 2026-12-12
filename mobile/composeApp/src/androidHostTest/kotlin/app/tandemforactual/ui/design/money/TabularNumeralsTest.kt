package app.tandemforactual.ui.design.money

import androidx.compose.material.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS_STYLE
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TabularNumeralsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun featureSettingsOf(text: String): String? {
        val node = composeTestRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(layouts)
        return layouts
            .single()
            .layoutInput.style.fontFeatureSettings
    }

    @Test
    fun oneLineAmountUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PrivacyAmountText(text = "$1,111.11", privacyModeEnabled = false)
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$1,111.11"))
    }

    @Test
    fun wrappingAmountUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PrivacyAmountText(text = "$2,222.22", privacyModeEnabled = false, maxLines = 2)
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$2,222.22"))
    }

    @Test
    fun plainTextInsideTheThemeInheritsTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Text("$3,333.33")
                Text("$4,444.44", style = TandemTextStyles.caption)
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$3,333.33"))
        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$4,444.44"))
    }

    @Test
    fun tabularStyleAsksForTheTnumFeature() {
        assertEquals("tnum", TABULAR_NUMERALS_STYLE.fontFeatureSettings)
    }
}
