package app.tandemforactual.ui.design.feedback

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.Test
import kotlin.test.assertTrue

class BadgeContrastTest {
    private val modes = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.PURE_BLACK)

    private fun palettes(): List<Pair<String, TandemPalette>> =
        modes.flatMap { mode ->
            AccentChoice.entries.map { accent ->
                "$mode/$accent" to tandemPaletteFor(mode, systemIsDark = mode != ThemeMode.LIGHT, accent = accent)
            }
        }

    private fun TandemPalette.badgeColors(): List<Pair<String, Color>> =
        listOf(
            "accent" to accent,
            "muted" to muted,
            "positive" to positive,
            "syncing" to syncing,
            "warning" to warning,
            "negative" to negative,
        )

    private fun TandemPalette.grounds(): List<Pair<String, Color>> =
        listOf(
            "background" to background,
            "surface" to surface,
            "raised" to raised,
            "selected row" to accentSurface,
        )

    private fun failures(check: (Color, Color) -> Float?): List<String> =
        palettes().flatMap { (name, palette) ->
            palette.badgeColors().flatMap { (colorName, color) ->
                palette.grounds().mapNotNull { (groundName, ground) ->
                    check(color, ground)?.let { ratio -> "$name $colorName on $groundName: $ratio" }
                }
            }
        }

    @Test
    fun badgeTextMeetsSmallTextContrastOnItsTintOnEveryGround() {
        val failures =
            failures { color, ground ->
                wcagContrastRatio(color, badgeTint(color).compositeOver(ground)).takeIf { it < 4.5f }
            }

        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun badgeOutlineMeetsNonTextContrastOnEveryGround() {
        val failures =
            failures { color, ground ->
                wcagContrastRatio(color, ground).takeIf { it < 3f }
            }

        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun betaPillOnTheSelectedMenuRowMeetsContrastInLightAndDark() {
        listOf(ThemeMode.LIGHT, ThemeMode.DARK).forEach { mode ->
            AccentChoice.entries.forEach { accent ->
                val palette = tandemPaletteFor(mode, systemIsDark = mode == ThemeMode.DARK, accent = accent)
                val fill = badgeTint(palette.accent).compositeOver(palette.accentSurface)
                val text = wcagContrastRatio(palette.accent, fill)
                val edge = wcagContrastRatio(palette.accent, palette.accentSurface)
                assertTrue(text >= 4.5f, "$mode/$accent Beta text on the selected row: $text")
                assertTrue(edge >= 3f, "$mode/$accent Beta outline on the selected row: $edge")
            }
        }
    }

    @Test
    fun badgeEdgeStaysVisibleOnPureBlack() {
        AccentChoice.entries.forEach { accent ->
            val palette = tandemPaletteFor(ThemeMode.PURE_BLACK, systemIsDark = true, accent = accent)
            assertTrue(palette.background == Color.Black, "$accent pure black background")
            palette.badgeColors().forEach { (colorName, color) ->
                val ratio = wcagContrastRatio(color, palette.background)
                assertTrue(ratio >= 3f, "$accent $colorName outline on pure black: $ratio")
            }
        }
    }
}
