package app.tandemforactual.ui.feature.about

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.rows.breakableAddress
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SpokenNamesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aModalTitleWithBreakPointsIsSpokenWithoutThem() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemModalHeader(title = "Remove ${breakableAddress("work.example.test")}?", onClose = {})
            }
        }

        composeTestRule.onNodeWithText("Remove ${breakableAddress("work.example.test")}?").assertExists()
        composeTestRule.onNodeWithContentDescription("Remove work.example.test?").assertExists()
    }

    @Test
    fun aPlainModalTitleKeepsItsOwnText() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemModalHeader(title = "Remove it?", onClose = {})
            }
        }

        composeTestRule.onNodeWithText("Remove it?").assertExists()
        assertTrue(composeTestRule.onAllNodes(hasContentDescription("Remove it?")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theLicenseListSpeaksLibraryNamesWithoutBreakPoints() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                MerchantIconLicensesScreen(null, null)
            }
        }

        composeTestRule.onNode(hasContentDescription("kotlinx.coroutines, ", substring = true)).performScrollTo().assertExists()
    }
}
