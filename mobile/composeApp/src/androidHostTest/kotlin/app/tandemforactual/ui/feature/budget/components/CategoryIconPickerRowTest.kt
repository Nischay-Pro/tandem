package app.tandemforactual.ui.feature.budget.components

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.ui.core.LIST_ROW_CHEVRON_TAG
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryIconPickerRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(editable: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CategoryIconPickerRow(AppState(), LiveCategorySummary("rent", "Rent", 0L, 0L, 0L), editable)
            }
        }
    }

    @Test
    fun anEditableIconRowShowsAChevronAndOpensThePicker() {
        show(editable = true)
        composeTestRule.onAllNodesWithTag(LIST_ROW_CHEVRON_TAG, useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onNodeWithText("Icon").performClick()
        composeTestRule.onNodeWithText("Icon for Rent").assertExists()
    }

    @Test
    fun aReadOnlyIconRowHasNoChevron() {
        show(editable = false)
        composeTestRule.onAllNodesWithTag(LIST_ROW_CHEVRON_TAG, useUnmergedTree = true).assertCountEquals(0)
    }
}
