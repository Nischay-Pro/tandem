package app.tandemforactual.ui.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.templates.dashboardColumnCount
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.WindowSizeInfo
import app.tandemforactual.ui.feature.budget.budgetMonthCount
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen stays whole in split-screen thirds and halves, floating windows and the narrowest pop-up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NarrowWindowSweepTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = WindowPresets.TABLET_THIRD)
    fun tabletThird() = sweep()

    @Test
    @Config(qualifiers = WindowPresets.TALL_TABLET_THIRD)
    fun tallTabletThird() = sweep()

    @Test
    @Config(qualifiers = WindowPresets.FOLD_HALF)
    fun foldableHalf() = sweep()

    @Test
    @Config(qualifiers = WindowPresets.FLOATING)
    fun floatingWindow() = sweep()

    @Test
    @Config(qualifiers = WindowPresets.VERY_NARROW)
    fun veryNarrowWindow() = sweep()

    @Test
    @Config(qualifiers = WindowPresets.VERY_NARROW)
    fun veryNarrowWindowKeepsEveryWordWhole() = composeTestRule.sweepRoutes(strictText = true)

    private fun sweep() = composeTestRule.sweepRoutes(checkWindow = ::assertSinglePane)

    private fun assertSinglePane(window: WindowSizeInfo) {
        val content = window.contentWidthDp
        assertFalse(window.usesRail, "a narrow window keeps the bottom bar")
        assertFalse(window.floatsEditors, "a narrow window opens editors full screen")
        assertFalse(usesListDetailPanes(content), "a narrow window shows one pane")
        assertFalse(usesSupportingPane(content), "a narrow window opens details as pages")
        assertEquals(1, budgetMonthCount(window.widthClass, content.dp - TandemSpacing.screen * 2))
        assertEquals(1, dashboardColumnCount(window.widthClass, content.dp, TandemSpacing.large))
    }
}
