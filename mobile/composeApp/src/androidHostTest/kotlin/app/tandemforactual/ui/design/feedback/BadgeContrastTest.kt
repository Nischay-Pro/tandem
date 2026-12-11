package app.tandemforactual.ui.design.feedback

import androidx.compose.ui.graphics.compositeOver
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.Test
import kotlin.test.assertTrue

class BadgeContrastTest {
    @Test
    fun badgeTextMeetsSmallTextContrastOnItsTintInEveryThemeAndAccent() {
        val failures =
            listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.PURE_BLACK).flatMap { mode ->
                AccentChoice.entries.flatMap { accent ->
                    val palette = tandemPaletteFor(mode, systemIsDark = mode != ThemeMode.LIGHT, accent = accent)
                    val colors =
                        listOf(
                            "accent" to palette.accent,
                            "muted" to palette.muted,
                            "positive" to palette.positive,
                            "syncing" to palette.syncing,
                            "warning" to palette.warning,
                            "negative" to palette.negative,
                        )
                    val grounds = listOf("background" to palette.background, "surface" to palette.surface, "raised" to palette.raised)
                    colors.flatMap { (colorName, color) ->
                        grounds.mapNotNull { (groundName, ground) ->
                            val ratio = wcagContrastRatio(color, badgeTint(color).compositeOver(ground))
                            "$mode/$accent $colorName on $groundName: $ratio".takeIf { ratio < 4.5f }
                        }
                    }
                }
            }

        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
