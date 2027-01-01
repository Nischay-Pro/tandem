package app.tandemforactual.ui.feature.onboarding

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SpoiledCopies
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.SealedCopy
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UnreadableCopyDialogTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private class Noted : ActualBudgetFiles by SealedCopy {
        var waiting = setOf("household")

        override val spoiled =
            object : SpoiledCopies {
                override fun discard(budgetId: String) = Unit

                override fun setAside(
                    budgetId: String,
                    label: String,
                ) = Unit

                override val notices: Set<String> get() = waiting

                override fun forgetNotice(budgetId: String) {
                    waiting -= budgetId
                }
            }
    }

    @Test
    fun saysOnceThatTheCopyWasSetAside() {
        val files = Noted()
        val session = databases.track(TandemMobileSession(TandemApiClient(budgetFiles = files), databases.open(), { 1_000L }))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                UnreadableCopyDialog(session, quietScreen = true)
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Copy set aside").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule
            .onNodeWithText(
                "Tandem couldn’t read its copy of this budget, so it set it aside. Changes only in that copy aren’t in Actual.",
            ).assertExists()
        composeTestRule.onNodeWithText("Close").performClick()

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText("Copy set aside").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(files.waiting.isEmpty())
    }
}
