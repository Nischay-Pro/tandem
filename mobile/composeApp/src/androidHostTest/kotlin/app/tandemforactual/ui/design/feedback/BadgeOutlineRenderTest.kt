@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.TrendDirection
import app.tandemforactual.ui.core.ui.TransactionSyncChip
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import app.tandemforactual.ui.feature.insights.TrendBadge
import app.tandemforactual.ui.feature.sync.SyncCountChip
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BadgeOutlineRenderTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun badgeAndChipEdgesAreDrawnOnPureBlack() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.PURE_BLACK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val palette = tandemPalette
                Column(Modifier.background(palette.background).padding(16.dp)) {
                    Tagged("beta") { Badge("Beta") }
                    Tagged("warning") { Badge("Update available", palette.warning) }
                    Tagged("sync-count") { SyncCountChip("3 changes", palette.positive) }
                    Tagged("sync-chip") { TransactionSyncChip("rejected") }
                    TrendBadge(TrendDirection.UP, 1250, Modifier.testTag("trend"))
                }
            }
        }
        composeTestRule.waitForIdle()

        listOf("beta", "warning", "sync-count", "sync-chip", "trend").forEach { tag ->
            val ratio = edgeContrast(tag, Color.Black)
            assertTrue(ratio >= 3f, "$tag edge on pure black: $ratio")
        }
    }

    @Composable
    private fun Tagged(
        tag: String,
        content: @Composable () -> Unit,
    ) {
        Box(Modifier.padding(vertical = 4.dp)) {
            Box(Modifier.testTag(tag)) { content() }
        }
    }

    private fun edgeContrast(
        tag: String,
        background: Color,
    ): Float {
        val pixels = composeTestRule.onNodeWithTag(tag).captureToImage().toPixelMap()
        val middle = pixels.height / 2
        return (0 until minOf(EDGE_PIXELS, pixels.width)).maxOf { x -> wcagContrastRatio(pixels[x, middle], background) }
    }

    private companion object {
        const val EDGE_PIXELS = 4
    }
}
