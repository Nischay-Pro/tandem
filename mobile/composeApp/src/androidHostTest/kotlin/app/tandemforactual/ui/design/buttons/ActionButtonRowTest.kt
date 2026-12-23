package app.tandemforactual.ui.design.buttons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ActionButtonRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        first: String,
        second: String,
        fontScale: Float = 1f,
    ) = composeTestRule.setContent {
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Box(Modifier.width(371.dp)) {
                    ActionButtonRow {
                        TandemActionButton(first, TandemActionButtonTone.NEUTRAL) {}
                        TandemActionButton(second, TandemActionButtonTone.PRIMARY) {}
                    }
                }
            }
        }
    }

    private fun bounds(label: String) = composeTestRule.onNodeWithText(label).getUnclippedBoundsInRoot()

    private fun assertStacked(
        first: String,
        second: String,
    ) {
        assertTrue(bounds(second).top >= bounds(first).bottom)
        listOf(first, second).forEach { assertTrue(abs((bounds(it).right - bounds(it).left - 371.dp).value) < 1f) }
    }

    @Test
    fun shortLabelsSitSideBySideAtTheSameWidth() {
        show("Cancel", "Save")

        assertTrue(abs((bounds("Cancel").top - bounds("Save").top).value) < 1f)
        val cancel = bounds("Cancel").right - bounds("Cancel").left
        assertTrue(abs((cancel - (bounds("Save").right - bounds("Save").left)).value) < 1f)
    }

    @Test
    fun aLabelTooLongForItsHalfStacksThePair() {
        show("Find recurring payments and bills", "Add schedule")
        assertStacked("Find recurring payments and bills", "Add schedule")
    }

    @Test
    fun largeTextStacksThePair() {
        show("Overwrite amounts", "Fill empty", fontScale = 2f)
        assertStacked("Overwrite amounts", "Fill empty")
    }

    @Test
    fun buttonsOfTwoKindsSideBySideAreEquallyTall() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(371.dp)) {
                    ActionButtonRow {
                        TandemActionButton("Not now", TandemActionButtonTone.NEUTRAL, Modifier.fillMaxWidth()) {}
                        TandemActionButton("Apply", TandemActionButtonTone.PRIMARY) {}
                    }
                }
            }
        }

        val heights = listOf("Not now", "Apply").map { (bounds(it).bottom - bounds(it).top).value }
        assertTrue(abs(heights[0] - heights[1]) < 1f, "$heights")
    }

    @Test
    fun aLongerLabelWhileSavingLeavesTheButtonsWhereTheyAre() {
        var saving by mutableStateOf(false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(260.dp)) {
                    ActionButtonRow {
                        TandemActionButton("Cancel", TandemActionButtonTone.NEUTRAL) {}
                        TandemActionButton(if (saving) LONG else "Save", TandemActionButtonTone.PRIMARY, loading = saving) {}
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        saving = true
        composeTestRule.waitForIdle()
        assertTrue(abs((bounds("Cancel").top - bounds(LONG).top).value) < 1f)
    }

    private companion object {
        const val LONG = "Saving this and everything after it"
    }
}
