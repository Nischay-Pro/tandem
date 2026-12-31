package app.tandemforactual.ui.feature.rules

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.data.store.PayeeUsage
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val DOTS = "•••••"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class PayeeGroupNameFieldTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var merged: PayeeDuplicateGroup? = null

    private fun showWithNamesHidden() {
        val group =
            PayeeDuplicateGroup(
                "Currys",
                "a",
                listOf(PayeeUsage("a", "Currys", 8), PayeeUsage("b", "CURRYS 12/28", 1)),
                emptyList(),
                safe = true,
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides true) {
                    PayeeGroupCard(group, group.members, enabled = true, onMerge = { merged = it }, onNotDuplicates = {})
                }
            }
        }
    }

    @Test
    fun aHiddenNameShowsAsDotsAndMergingKeepsTheSuggestedName() {
        showWithNamesHidden()

        composeTestRule.onNodeWithContentDescription("Name").assertTextContains(DOTS)
        composeTestRule.onNodeWithText("Currys", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Merge into $DOTS").performClick()

        composeTestRule.runOnIdle { assertEquals("Currys", merged?.name) }
    }

    @Test
    fun editingTheFieldShowsTheNameAndSavesWhatIsTyped() {
        showWithNamesHidden()

        composeTestRule.onNodeWithContentDescription("Name").performClick()
        composeTestRule.onNodeWithContentDescription("Name").assertTextContains("Currys")
        composeTestRule.onNodeWithContentDescription("Name").performTextReplacement("Currys PC World")
        composeTestRule.onNodeWithText("Merge into $DOTS").performClick()

        composeTestRule.runOnIdle { assertEquals("Currys PC World", merged?.name) }
    }
}
