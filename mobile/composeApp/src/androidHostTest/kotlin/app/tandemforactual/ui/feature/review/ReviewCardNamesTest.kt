package app.tandemforactual.ui.feature.review

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReviewCardNamesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val item =
        TransactionItem(
            payee = "Taco Stand",
            category = "Dining",
            dateLabel = "Today",
            amountMinorUnits = -1_850,
            icon = "T",
            account = "Chase Checking",
            notes = "Birthday tacos for Dana",
            recordId = "t1",
        )

    private fun show(maskNames: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    ReviewCard(item, "-$18.50", "Categorize", footer = {}, onSkip = {}, onAccept = {})
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun theCardNamesThePayeeWhileNamesAreShown() {
        show(maskNames = false)

        composeTestRule.onAllNodesWithText("Taco Stand", useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Chase Checking", useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Birthday tacos for Dana", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theCardHidesThePayeeFromTextAndSemanticsWhileNamesAreHidden() {
        show(maskNames = true)

        composeTestRule.onAllNodesWithText("Taco Stand", useUnmergedTree = true, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Chase Checking", useUnmergedTree = true, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Dana", useUnmergedTree = true, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(MASKED_NAME, useUnmergedTree = true).assertCountEquals(3)
    }
}
