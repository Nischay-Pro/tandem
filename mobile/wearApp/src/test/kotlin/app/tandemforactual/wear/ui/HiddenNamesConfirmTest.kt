package app.tandemforactual.wear.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.wear.compose.material3.AppScaffold
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w240dp-h240dp-round-xhdpi")
class HiddenNamesConfirmTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun summary(namesHidden: Boolean) =
        WatchSummary(
            version = WatchSummary.VERSION,
            state = WatchState.AMOUNTS_HIDDEN,
            budgetName = "Household",
            sentAtEpochMs = 0,
            accountName = if (namesHidden) "•••••" else "Checking",
            namesHidden = namesHidden,
        )

    private fun show(summary: WatchSummary) {
        val draft = QuickAddDraft().also { it.categoryName = "Groceries" }
        composeTestRule.setContent { TandemWearTheme { AppScaffold { ConfirmScreen(draft, summary) {} } } }
    }

    @Test
    fun withHiddenNamesTheConfirmScreenSaysThereIsNoCategoryAndShowsNoNames() {
        show(summary(namesHidden = true))

        composeTestRule.onNodeWithText("No category: names are hidden").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithText("Category").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun withVisibleNamesTheCategoryRowStays() {
        show(summary(namesHidden = false))

        composeTestRule.onNodeWithText("Groceries").assertIsDisplayed()
    }
}
