package app.tandemforactual.ui.app.shell

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import app.tandemforactual.ui.core.keyboard.SHORTCUTS
import app.tandemforactual.ui.core.keyboard.ShortcutAction
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuickJumpTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val items =
        listOf(
            QuickJumpItem("Sync now", QuickJumpKind.COMMAND, QuickJumpTarget.Screen(AppRoute.SYNC_CENTER)),
            QuickJumpItem("Budget", QuickJumpKind.SCREEN, QuickJumpTarget.Screen(AppRoute.BUDGET)),
            QuickJumpItem("Everyday checking", QuickJumpKind.ACCOUNT, QuickJumpTarget.Account("checking")),
            QuickJumpItem("Groceries", QuickJumpKind.CATEGORY, QuickJumpTarget.Category("food", "group")),
            QuickJumpItem("Gas and electric", QuickJumpKind.CATEGORY, QuickJumpTarget.Category("power", "group")),
        )

    @Test
    fun lettersMustAppearInOrderAndWholeWordsRankFirst() {
        assertNull(quickJumpScore("xyz", "Groceries"))
        assertNull(quickJumpScore("sg", "Groceries"))
        assertEquals(0, quickJumpScore("  ", "Groceries"))
        assertTrue(quickJumpScore("gro", "Groceries")!! > quickJumpScore("ger", "Groceries")!!)
        assertTrue(quickJumpScore("check", "Everyday checking")!! > quickJumpScore("check", "Rechecked")!!)
    }

    @Test
    fun resultsKeepBestMatchesFirstAndEverythingWhenBlank() {
        assertEquals(items, quickJumpResults(items, ""))
        assertEquals(listOf("Groceries", "Gas and electric"), quickJumpResults(items, "g").take(2).map { it.title })
        assertEquals(listOf("Everyday checking"), quickJumpResults(items, "evchk").map { it.title })
        assertEquals(emptyList(), quickJumpResults(items, "zzz"))
        assertEquals(2, quickJumpResults(items, "", limit = 2).size)
    }

    @Test
    fun theHighlightWrapsAtEitherEnd() {
        assertEquals(1, quickJumpMove(0, 1, 3))
        assertEquals(0, quickJumpMove(2, 1, 3))
        assertEquals(2, quickJumpMove(0, -1, 3))
        assertEquals(0, quickJumpMove(4, 1, 0))
    }

    @Test
    fun readOnlyLeavesOutCommandsThatWrite() {
        val editable = quickJumpCommands(SHORTCUTS, readOnly = false, tracking = false, route = AppRoute.BUDGET).map { it.action }
        val readOnly = quickJumpCommands(SHORTCUTS, readOnly = true, tracking = false, route = AppRoute.BUDGET).map { it.action }

        assertTrue(ShortcutAction.NEW_TRANSACTION in editable)
        assertTrue(ShortcutAction.AUTO_ASSIGN in editable)
        listOf(ShortcutAction.NEW_TRANSACTION, ShortcutAction.SCAN_RECEIPT, ShortcutAction.IMPORT_STATEMENT, ShortcutAction.AUTO_ASSIGN)
            .forEach { assertTrue(it !in readOnly, "$it") }
        assertTrue(ShortcutAction.SYNC in readOnly)
        listOf(ShortcutAction.QUICK_JUMP, ShortcutAction.TAB, ShortcutAction.OPEN).forEach { assertTrue(it !in editable, "$it") }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun arrowKeysMoveTheHighlightAndEnterRunsIt() {
        val ran = mutableListOf<String>()
        var closed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                QuickJumpPanel(visible = true, items = items, onClose = { closed = true }) { ran += it.title }
            }
        }
        val field = composeTestRule.onNodeWithContentDescription("Search screens, accounts, categories and commands")
        field.requestFocus()
        composeTestRule.onNode(selected("Sync now")).assertIsDisplayed()

        field.performKeyInput { pressKey(Key.DirectionDown) }
        composeTestRule.onNode(selected("Budget")).assertIsDisplayed()
        field.performKeyInput { pressKey(Key.DirectionUp) }
        field.performKeyInput { pressKey(Key.DirectionUp) }
        composeTestRule.onNode(selected("Gas and electric")).assertIsDisplayed()

        field.performTextInput("groc")
        composeTestRule.onNode(selected("Groceries")).assertIsDisplayed()
        field.performKeyInput { pressKey(Key.Enter) }
        assertEquals(listOf("Groceries"), ran)

        field.performKeyInput { pressKey(Key.Escape) }
        assertTrue(closed)
    }

    @Test
    fun theKeyboardGoKeyRunsTheHighlightedItem() {
        val ran = mutableListOf<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                QuickJumpPanel(visible = true, items = items, onClose = {}) { ran += it.title }
            }
        }
        val field = composeTestRule.onNodeWithContentDescription("Search screens, accounts, categories and commands")
        field.performTextInput("gas")
        composeTestRule.onNode(selected("Gas and electric")).assertIsDisplayed()

        field.performImeAction()

        assertEquals(listOf("Gas and electric"), ran)
    }

    @Test
    fun accentsDoNotCount() {
        assertEquals(quickJumpScore("cafe", "cafe"), quickJumpScore("cafe", "Café"))
        assertEquals(quickJumpScore("cafe", "cafe"), quickJumpScore("CAFÉ", "Café"))
    }

    @Test
    fun noMatchSaysSo() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                QuickJumpPanel(visible = true, items = items, onClose = {}) {}
            }
        }
        composeTestRule.onNodeWithContentDescription("Search screens, accounts, categories and commands").performTextInput("qqq")
        composeTestRule.onNodeWithText("Nothing matches your search").assertIsDisplayed()
    }

    private fun selected(title: String) =
        SemanticsMatcher("$title is highlighted") { node ->
            node.config.getOrElse(SemanticsProperties.Selected) { false } &&
                node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { it.text == title }
        }
}
