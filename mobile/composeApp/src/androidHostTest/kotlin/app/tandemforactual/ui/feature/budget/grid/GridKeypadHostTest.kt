package app.tandemforactual.ui.feature.budget.grid

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.templates.keypadMargin
import app.tandemforactual.ui.design.templates.keypadPadding
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.KeypadFold
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class GridKeypadHostTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val groceries = GridKey("groceries", "2026-12")
    private val grid = BudgetGridState()
    private val fold = KeypadFold()

    private val io =
        object : BudgetGridIo {
            override val editable = true

            override fun format(amountMinor: Long) = (amountMinor / 100.0).toString()

            override fun parse(text: String) = text.toBigDecimalOrNull()?.movePointRight(2)?.toLong()

            override fun write(writes: List<GridWrite>) = Unit

            override fun showMonth(monthId: String) = Unit

            override fun copy(text: String) = Unit

            override fun paste(): String? = null
        }

    private val data = BudgetGridData(listOf("groceries"), listOf("2026-12"), null, null, null) { GridAmounts(45_000L, 0, 45_000L) }

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalKeypadFold provides fold) {
                    GridKeypadHost(grid) {
                        Box(Modifier.fillMaxSize()) { Text("Budget table") }
                    }
                }
            }
        }
    }

    private fun open() {
        composeTestRule.runOnIdle {
            grid.editorContext = GridCellContext(AppState(), grid, data, io)
            grid.focusOn(groceries)
            grid.startEditing(data, io, null)
        }
    }

    @Test
    @Config(qualifiers = "w900dp-h700dp")
    fun aWideTableOpensTheKeypadBesideItAtTheEndSide() {
        show()
        open()

        val table = composeTestRule.onNodeWithText("Budget table").getBoundsInRoot()
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().getBoundsInRoot()
        assertTrue(keypad.left >= table.right - 1.dp, "the keypad $keypad is beside the table $table")
        assertEquals(336.dp - (keypadMargin(336.dp) + keypadPadding(336.dp)) * 2, keypad.width)
    }

    @Test
    @Config(qualifiers = "w500dp-h700dp")
    fun aNarrowTableDocksTheKeypadUnderIt() {
        show()
        open()

        val table = composeTestRule.onNodeWithText("Budget table").getBoundsInRoot()
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().getBoundsInRoot()
        assertTrue(keypad.top >= table.bottom - 1.dp, "the keypad $keypad is under the table $table")
    }

    @Test
    @Config(qualifiers = "w900dp-h700dp")
    fun typingOnAKeyboardFoldsTheKeypadAndTheButtonBringsItBack() {
        show()
        open()
        composeTestRule.runOnIdle { fold.fold() }

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithText("Show keypad").assertIsDisplayed().performClick()

        composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w600dp-h700dp")
    fun aTableThatWouldKeepLessThan300DpDocksTheKeypadUnderIt() {
        show()
        open()

        val table = composeTestRule.onNodeWithText("Budget table").getBoundsInRoot()
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().getBoundsInRoot()
        assertTrue(keypad.top >= table.bottom - 1.dp, "the keypad $keypad is under the table $table")
    }

    @Test
    @Config(qualifiers = "w800dp-h700dp", fontScale = 2f)
    fun largeTextNeedsMoreRoomForTheTableBeforeTheKeypadGoesBesideIt() {
        show()
        open()

        val table = composeTestRule.onNodeWithText("Budget table").getBoundsInRoot()
        val keypad = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).assertIsDisplayed().getBoundsInRoot()
        assertTrue(keypad.top >= table.bottom - 1.dp, "the keypad $keypad is under the table $table")
    }
}
