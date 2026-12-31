package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.windowFitProblems
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TransactionSelectionFloatingBarTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theBarSaysHowManyAreSelectedAndCanStopSelecting() {
        var closed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSelectionFloatingBar(
                    selectedCount = 2,
                    allSelected = false,
                    canDelete = true,
                    onToggleAll = {},
                    onDelete = {},
                    onClose = { closed = true },
                )
            }
        }

        composeTestRule.onNodeWithText("2 selected").assertExists()
        composeTestRule.onNodeWithContentDescription("Cancel selection").performClick()

        assertTrue(closed)
    }

    @Test
    fun theBarShowsSideBySideActionsAndDeselectAll() {
        var edited = false
        var deleted = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionSelectionFloatingBar(
                    selectedCount = 3,
                    allSelected = true,
                    canDelete = true,
                    onToggleAll = {},
                    onEdit = { edited = true },
                    onDelete = { deleted = true },
                    onClose = {},
                )
            }
        }

        composeTestRule.onNodeWithText("3 selected").assertExists()
        composeTestRule.onNodeWithText("Deselect all").assertExists()
        composeTestRule.onNodeWithText("Edit").performClick()
        composeTestRule.onNodeWithText("Delete").performClick()

        assertTrue(edited)
        assertTrue(deleted)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun atTheLargestTextSizeNothingInTheBarIsCutOrBrokenInAWord() {
        composeTestRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    TransactionSelectionFloatingBar(
                        selectedCount = 24,
                        allSelected = false,
                        canDelete = true,
                        onToggleAll = {},
                        onEdit = {},
                        onDelete = {},
                        onClose = {},
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("24 selected").assertExists()
        assertEquals(emptyList(), composeTestRule.windowFitProblems("selection bar", strictText = true))
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun aShortWideWindowPutsTheBarOnOneLineSoTheListStillShows() {
        var edited = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(420.dp)) {
                    TransactionSelectionFloatingBar(
                        selectedCount = 39,
                        allSelected = true,
                        canDelete = true,
                        onToggleAll = {},
                        onEdit = { edited = true },
                        onDelete = {},
                        onClose = {},
                        modifier = Modifier.testTag("bar"),
                    )
                }
            }
        }

        val bar = composeTestRule.onNodeWithTag("bar").getUnclippedBoundsInRoot()
        assertTrue(bar.bottom - bar.top <= 80.dp, "The bar is ${bar.bottom - bar.top} tall")
        composeTestRule.onNodeWithContentDescription("Delete selected transactions").assertWidthIsAtLeast(48.dp)
        composeTestRule.onNodeWithContentDescription("Edit selected transactions").performClick()
        assertTrue(edited)
    }

    @Test
    fun aDeleteThatWaitsIsFainterThanOneThatCanBeTapped() {
        var working by mutableStateOf(false)
        var behind = Color.Unspecified
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                behind = tandemPalette.surface
                TransactionSelectionFloatingBar(
                    selectedCount = 24,
                    allSelected = false,
                    canDelete = true,
                    isWorking = working,
                    onToggleAll = {},
                    onDelete = {},
                    onClose = {},
                )
            }
        }

        fun standsOut(): Float {
            val pixels =
                composeTestRule
                    .onNodeWithContentDescription("Delete selected transactions")
                    .captureToImage()
                    .toPixelMap()
            val fill = pixels[pixels.width / 8, pixels.height / 2]
            return abs(fill.red - behind.red) + abs(fill.green - behind.green) + abs(fill.blue - behind.blue)
        }
        val enabled = standsOut()

        composeTestRule.runOnIdle { working = true }
        composeTestRule.waitForIdle()

        assertTrue(standsOut() < enabled, "Disabled stands out ${standsOut()}, enabled $enabled")
    }

    @Test
    fun selectAllKeepsItsWidthWhileItWorks() {
        var working by mutableStateOf(false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                TransactionSelectionFloatingBar(
                    selectedCount = 24,
                    allSelected = false,
                    canDelete = true,
                    isWorking = working,
                    onToggleAll = {},
                    onDelete = {},
                    onClose = {},
                )
            }
        }
        val atRest = composeTestRule.onNodeWithText("Select all").getUnclippedBoundsInRoot()

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.runOnUiThread {
            working = true
            Snapshot.sendApplyNotifications()
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true).assertExists()

        assertEquals(atRest, composeTestRule.onNodeWithText("Select all").getUnclippedBoundsInRoot())
    }
}
