package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.SpousalBenefitFields
import app.tandemforactual.ui.feature.retirement.SpouseDraft
import app.tandemforactual.ui.feature.retirement.planMoney
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpousalStartsLaterLineTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        ownAmount: String,
        startAge: Int,
        spouse: SpouseBenefit,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ProvideNumberKeypad(DecimalSeparators('.', ',')) {
                    Column { SpousalBenefitFields(SpouseDraft(spouse), ownAmount, startAge, 1965, "USD") }
                }
            }
        }
    }

    @Test
    fun delayedCreditsLargerThanTheSpousalPartHideTheLine() {
        show("1240", 70, SpouseBenefit(240_000, 1975))

        composeTestRule.onNodeWithText("Your spouse can file from 62", substring = true).assertDoesNotExist()
    }

    @Test
    fun anOwnBenefitOverHalfTheSpousesHidesTheLine() {
        show("1500", 62, SpouseBenefit(240_000, 1968))

        composeTestRule.onNodeWithText("Your spouse can file from 62", substring = true).assertDoesNotExist()
    }

    @Test
    fun aPositiveSpousalPartShowsTheLine() {
        show("560", 62, SpouseBenefit(240_000, 1968))

        composeTestRule
            .onNodeWithText(
                "Your spouse can file from 62, in 2030, when you’re 65. From then the spousal part adds about " +
                    "${planMoney(33_333, "USD")} a month, for ${planMoney(89_333, "USD")} in all.",
            ).assertExists()
    }
}
