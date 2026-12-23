package app.tandemforactual.ui.feature.currency

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.planning.ExchangeRate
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
class ExchangeRateNumberFieldsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aRateKeepsAllItsDecimals() {
        var saved: ExchangeRate? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ExchangeRateDialog("EUR", "USD", null, emptyList(), onDismiss = {}, onSave = { rate, _ -> saved = rate })
            }
        }

        composeTestRule.pressNumber("1 EUR in USD", "1.234567")
        composeTestRule.onNodeWithText("Save rate").performClick()

        composeTestRule.runOnIdle { assertEquals("1.234567", saved?.rate) }
    }
}
