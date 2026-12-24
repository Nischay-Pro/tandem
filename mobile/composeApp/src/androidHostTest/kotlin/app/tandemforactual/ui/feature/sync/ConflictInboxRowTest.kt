package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Receipt
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.InternalResourceApi
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConflictInboxRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @OptIn(InternalResourceApi::class)
    private val logo = DrawableResource("drawable:test_logo", emptySet())
    private val item = ConflictInboxItemUi("op", "Taco Stand", "Groceries", logo, null)

    private fun show(maskNames: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) { ConflictInboxRow(item, logo) {} }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun theRowKeepsThePayeeWhileNamesAreShown() {
        show(maskNames = false)

        composeTestRule.onAllNodesWithText("Taco Stand", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theRowHidesThePayeeFromTextAndSemanticsWhileNamesAreHidden() {
        show(maskNames = true)

        composeTestRule.onAllNodesWithText("Taco Stand", useUnmergedTree = true, substring = true).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(MASKED_NAME, useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun theLogoGivesWayToTheCategorySymbolWhileNamesAreHidden() {
        assertEquals(RowLeading.Merchant(logo, Lucide.Receipt), conflictInboxLeading(item, logo, maskNames = false))
        assertEquals(RowLeading.Icon(Lucide.Receipt), conflictInboxLeading(item, logo, maskNames = true))
    }
}
