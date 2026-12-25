package app.tandemforactual.ui.design.rows

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ListRowNamesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        maskNames: Boolean,
        title: String,
        leading: RowLeading,
        options: ListRowOptions = ListRowOptions(),
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) { ListRow(title, leading = leading, options = options) }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun assertHidden(
        name: String,
        leading: RowLeading,
    ) {
        show(maskNames = true, name, leading)

        composeTestRule.onAllNodesWithText(name, useUnmergedTree = true, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(MASKED_NAME, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun aPayeeRowHidesItsTitleWhileNamesAreHidden() = assertHidden("Taco Stand", RowLeading.Payee("Taco Stand"))

    @Test
    fun aCategoryRowHidesItsTitleWhileNamesAreHidden() = assertHidden("Groceries", RowLeading.Category("c1", "Groceries"))

    @Test
    fun anAccountRowHidesItsTitleWhileNamesAreHidden() = assertHidden("Chase Checking", RowLeading.Account("Chase Checking"))

    @Test
    fun aRowKeepsItsTitleWhileNamesAreShown() {
        show(maskNames = false, "Taco Stand", RowLeading.Payee("Taco Stand"))

        composeTestRule.onAllNodesWithText("Taco Stand", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun aPickerRowKeepsItsNameWhileNamesAreHidden() {
        show(maskNames = true, "Groceries", RowLeading.Category("c1", "Groceries"), ListRowOptions(readable = true))

        composeTestRule.onAllNodesWithText("Groceries", useUnmergedTree = true).assertCountEquals(1)
    }
}
