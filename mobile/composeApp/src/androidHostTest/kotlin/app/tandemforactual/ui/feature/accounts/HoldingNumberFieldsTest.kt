package app.tandemforactual.ui.feature.accounts

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class HoldingNumberFieldsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sharesCostAndPriceKeepEveryDecimal() {
        var saved: Holding? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                HoldingSheet(true, null, "brokerage", "USD", AppState(), "2026-12-23", onDismiss = {}, onSave = {
                    saved = it
                    true
                })
            }
        }

        composeTestRule.onNodeWithContentDescription("Ticker or name").performTextInput("VTI")
        composeTestRule.pressNumber("Shares or units", "0.123456789")
        composeTestRule.pressNumber("Total cost", "1500.5")
        composeTestRule.pressNumber("Price per unit", "12.25")
        composeTestRule.onNodeWithText("Save").performClick()

        composeTestRule.runOnIdle {
            assertEquals("0.123456789", saved?.units)
            assertEquals(150_050L, saved?.costBasisMinor)
            assertEquals(1_225L, saved?.priceMinor)
        }
    }
}
