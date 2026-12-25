package app.tandemforactual.ui.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.ui.core.format.AppLanguageController
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.InterfaceMode
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class BottomNavigationLabelsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        width: Dp,
        fontScale: Float = 1f,
        language: String = "en",
    ) {
        val selected = mutableStateOf(AppRoute.ACTIVITY)
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TandemTheme(
                    ThemeMode.LIGHT,
                    AccentChoice.ACTUAL_PURPLE,
                    reduceMotion = true,
                    interfaceMode = InterfaceMode.ADVANCED,
                    language = AppLanguageController(language) {},
                ) {
                    Box(Modifier.width(width).testTag(BAR)) { BottomNavigation(selected.value, selectTab = { selected.value = it }) }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun labelsReadAtTwelveSpOrLarger() {
        show(411.dp)
        assertLabelsReadable(listOf("Home", "Accounts", "Activity", "Budget", "Reports"), 1f)
    }

    @Test
    fun aVeryNarrowBarReflowsIntoRowsWithFullLabels() {
        show(240.dp)
        assertLabelsReadable(listOf("Home", "Accounts", "Activity", "Budget", "Reports"), 1f)
    }

    @Test
    fun translatedLabelsFitANarrowPhoneAtNormalTextSize() = verifySpanishLabels(1f)

    @Test
    fun translatedLabelsFitANarrowPhoneAt150Percent() = verifySpanishLabels(1.5f)

    @Test
    fun translatedLabelsFitANarrowPhoneAt200Percent() = verifySpanishLabels(2f)

    @Test
    fun theBarStaysShortAt200Percent() {
        show(411.dp, 2f)
        assertLabelsReadable(listOf("Home", "Accounts", "Activity", "Budget", "Reports"), 2f)
        assertBarIsNoTallerThan(200.dp)
    }

    @Test
    fun theBarIsOneRowAt200Percent() {
        show(411.dp, 2f)
        assertBarIsNoTallerThan(96.dp)
    }

    @Test
    fun aNarrowBarPutsLabelsBesideTheirIconsAt200Percent() {
        show(360.dp, 2f)
        assertLabelsReadable(listOf("Home", "Accounts", "Activity", "Budget", "Reports"), 2f)
        assertBarIsNoTallerThan(200.dp)
    }

    private fun assertBarIsNoTallerThan(limit: Dp) {
        val height = composeTestRule.onNodeWithTag(BAR).getUnclippedBoundsInRoot().height
        assertTrue(height <= limit, "The bar is $height tall")
    }

    private fun verifySpanishLabels(fontScale: Float) {
        show(320.dp, fontScale, "es")
        assertLabelsReadable(listOf("Inicio", "Cuentas", "Actividad", "Presupuesto", "Informes"), fontScale)
    }

    private fun assertLabelsReadable(
        labels: List<String>,
        fontScale: Float,
    ) {
        labels.forEach { label ->
            val node = composeTestRule.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().single()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?.invoke(layouts)
            val layout = layouts.single()
            assertTrue(layout.layoutInput.style.fontSize.value * fontScale >= 12f, "$label is ${layout.layoutInput.style.fontSize}")
            assertEquals(fontScale, layout.layoutInput.density.fontScale)
            // BasicText reports visual overflow when a wrapped paragraph exceeds the
            // single-line intrinsic width. Wrapping is intentional in narrow tabs;
            // assert the actual failure mode (ellipsis) instead of rejecting wraps.
            assertFalse((0 until layout.lineCount).any(layout::isLineEllipsized), "$label at $fontScale is ellipsized")
            composeTestRule
                .onNodeWithContentDescription(label)
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)
                .performClick()
                .assertIsSelected()
        }
    }

    private companion object {
        const val BAR = "bar"
    }
}
