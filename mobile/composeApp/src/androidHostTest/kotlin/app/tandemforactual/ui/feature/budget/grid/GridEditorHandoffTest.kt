package app.tandemforactual.ui.feature.budget.grid

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.KeypadFold
import app.tandemforactual.ui.design.theme.LocalKeypadFold
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class GridEditorHandoffTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val groceries = GridKey("groceries", "2026-12")
    private val grid = BudgetGridState()
    private val fold = KeypadFold()
    private val written = mutableListOf<GridWrite>()
    private var masked = false
    private var windowFocused by mutableStateOf(true)
    private var shown by mutableStateOf(true)

    private val io =
        object : BudgetGridIo {
            override val editable = true
            override val masked get() = this@GridEditorHandoffTest.masked

            override fun format(amountMinor: Long) = (amountMinor / 100).toString()

            override fun parse(text: String) = text.toBigDecimalOrNull()?.movePointRight(2)?.toLong()

            override fun write(writes: List<GridWrite>) {
                written += writes
            }

            override fun showMonth(monthId: String) = Unit

            override fun copy(text: String) = Unit

            override fun paste(): String? = null
        }

    private val data = BudgetGridData(listOf("groceries"), listOf("2026-12"), null, null, null) { GridAmounts(45_000L, 0, 45_000L) }
    private val context = GridCellContext(AppState(), grid, data, io)

    private val editCell =
        SemanticsMatcher("opens the amount") {
            it.config
                .getOrNull(SemanticsActions.OnClick)
                ?.label
                ?.startsWith("Edit Groceries") == true
        }

    private fun showEditor() {
        composeTestRule.setContent {
            val info =
                object : WindowInfo {
                    override val isWindowFocused get() = windowFocused
                }
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalKeypadFold provides fold, LocalWindowInfo provides info) {
                    if (shown) BudgetGridEditor(context, Modifier)
                }
            }
        }
        composeTestRule.runOnIdle {
            grid.focusOn(groceries)
            grid.startEditing(data, io, null)
            grid.typeDraft("480")
        }
    }

    @Test
    fun leavingTheScreenSavesTheAmountBeingTyped() {
        showEditor()

        composeTestRule.runOnIdle { shown = false }

        composeTestRule.runOnIdle {
            assertEquals(listOf(GridWrite("groceries", "2026-12", 48_000L)), written)
            assertFalse(grid.editing)
        }
    }

    @Test
    fun theAppGoingToTheBackgroundSavesTheAmountBeingTyped() {
        showEditor()

        composeTestRule.runOnIdle { windowFocused = false }

        composeTestRule.runOnIdle {
            assertEquals(listOf(GridWrite("groceries", "2026-12", 48_000L)), written)
            assertFalse(grid.editing)
        }
    }

    @Test
    fun anAmountThatDoesNotAddUpIsDroppedNotWrittenWhenTheScreenIsLeft() {
        showEditor()
        composeTestRule.runOnIdle { grid.typeDraft("12+") }

        composeTestRule.runOnIdle { shown = false }

        composeTestRule.runOnIdle {
            assertTrue(written.isEmpty())
            assertFalse(grid.editing)
        }
    }

    @Test
    fun aMaskedAmountIsNotShownWhenTheCellOpens() {
        masked = true
        val other = BudgetGridState()
        other.focusOn(groceries)

        other.startEditing(data, io, null)

        assertEquals("", other.draft.text)
        masked = false
        other.startEditing(data, io, null)
        assertEquals("450", other.draft.text)
    }

    @Test
    fun aKeyTypedOnAKeyboardFoldsTheKeypadAndEditsTheAmount() {
        showEditor()
        composeTestRule.runOnIdle { grid.startEditing(data, io, null) }

        composeTestRule.onNodeWithTag(GRID_EDITOR_TAG).performKeyInput { pressKey(Key.Five) }

        composeTestRule.runOnIdle {
            assertTrue(fold.folded)
            assertEquals("5", grid.draft.text)
        }
    }

    private fun showCell() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalKeypadFold provides fold) {
                    Row { BudgetGridCell(context, groceries, "Groceries", emptyList()) }
                }
            }
        }
    }

    @Test
    fun aTouchOnACellShowsTheKeypad() {
        fold.fold()
        showCell()

        composeTestRule.onNode(editCell).performTouchInput { click() }

        composeTestRule.runOnIdle {
            assertFalse(fold.folded)
            assertTrue(grid.editing)
        }
    }

    @Test
    fun aMouseClickOnACellKeepsTheKeypadFolded() {
        showCell()

        composeTestRule.onNode(editCell).performMouseInput { click() }

        composeTestRule.runOnIdle {
            assertTrue(fold.folded)
            assertTrue(grid.editing)
        }
    }

    @Test
    fun aKeyOnACellOpensItWithTheKeypadFolded() {
        showCell()
        composeTestRule.runOnIdle { grid.focusOn(groceries) }

        composeTestRule.onNode(editCell).performKeyInput { pressKey(Key.Enter) }

        composeTestRule.runOnIdle {
            assertTrue(grid.editing)
            assertTrue(fold.folded)
        }
    }
}
