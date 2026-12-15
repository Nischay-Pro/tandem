package app.tandemforactual.ui.design.money

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.app.LARGEST_TEXT
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AvailableAmountPillTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun overdrawnPillAnnouncesTheStatusAndSignedAmount() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AvailableAmountPill("-$12.00", isOverspent = true)
            }
        }

        composeTestRule.onNodeWithContentDescription("Overspent, -$12.00 available").assertExists()
    }

    @Test
    fun nonOverdrawnPillDoesNotAnnounceAnOverspentStatus() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AvailableAmountPill("$12.00", isOverspent = false)
            }
        }

        composeTestRule.onNodeWithContentDescription("$12.00 available").assertExists()
    }

    @Test
    fun longAmountsGrowAtTwoTimesTextScaleInsteadOfBeingClipped() {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGEST_TEXT)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Box(Modifier.width(96.dp)) {
                        AvailableAmountPill("-€123,456,789.00", isOverspent = true)
                    }
                }
            }
        }

        composeTestRule
            .onNodeWithContentDescription("Overspent, -€123,456,789.00 available")
            .assertExists()
            .assertHeightIsAtLeast(
                (TandemTypography.label.value * LARGEST_TEXT * TandemTypography.textLineHeight.value).dp + TandemSpacing.extraSmall * 2,
            )
    }

    @Test
    fun positiveAndNegativePillColorsMeetTextContrastInEveryTheme() {
        val palettes =
            listOf(
                tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE),
                tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.ACTUAL_PURPLE),
                tandemPaletteFor(ThemeMode.PURE_BLACK, systemIsDark = true, accent = AccentChoice.ACTUAL_PURPLE),
            )

        palettes.forEach { palette ->
            assertTrue(wcagContrastRatio(palette.positive, palette.raised) >= 4.5f)
            assertTrue(wcagContrastRatio(palette.negative, palette.raised) >= 4.5f)
        }
    }
}
