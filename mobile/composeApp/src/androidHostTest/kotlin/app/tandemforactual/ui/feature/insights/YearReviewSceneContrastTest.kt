package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemScenery
import app.tandemforactual.ui.design.theme.TandemSeason
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.tandemScenery
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.Test
import kotlin.test.assertTrue

class YearReviewSceneContrastTest {
    private val palettes =
        ThemeMode.entries.flatMap { mode ->
            listOf(false, true).flatMap { systemIsDark ->
                AccentChoice.entries.flatMap { accent ->
                    listOf(false, true).map { highContrast ->
                        Triple(
                            "$mode/$systemIsDark/$accent/$highContrast",
                            accent,
                            tandemPaletteFor(mode, systemIsDark, accent, highContrast = highContrast),
                        )
                    }
                }
            }
        }

    @Test
    fun textReadsOnEverySceneAndOnThePaperDrawnThere() {
        palettes.forEach { (label, accent, palette) ->
            TandemSeason.entries.forEach { season ->
                val scenery = tandemScenery(season, palette)
                val textPalette = paletteFor(palette, accent, scenery.dark)
                YearReviewTone.entries.forEach { tone ->
                    assertReads("$label $season $tone", textPalette, yearReviewSceneColors(textPalette, tone, scenery), scenery)
                }
            }
        }
    }

    private fun assertReads(
        where: String,
        palette: TandemPalette,
        colors: YearReviewSceneColors,
        scenery: TandemScenery,
    ) {
        val paper = yearReviewPaper(yearReviewPagePalette(palette, colors, scenery))
        val onScene =
            scenery.textBackgrounds(palette).flatMap { ground ->
                listOf(colors.content, colors.secondary, colors.highlight).map { it to ground }
            }
        // A pill's label with a press or focus layer behind it; at rest it sits on the scene itself.
        val onPills =
            scenery.textBackgrounds(palette).map { ground ->
                colors.content to colors.content.copy(alpha = STATE_LAYER).compositeOver(ground)
            }
        (onScene + onPills + listOf(paper.ink to paper.paper, paper.faded to paper.paper)).forEach { (text, ground) ->
            assertTrue(wcagContrastRatio(text, ground) >= TEXT, "$where: $text on $ground")
        }
    }

    /** Scenery that is dark in every theme, such as winter night, puts its page on the dark palette. */
    private fun paletteFor(
        palette: TandemPalette,
        accent: AccentChoice,
        dark: Boolean,
    ): TandemPalette {
        val paletteIsDark = wcagContrastRatio(palette.text, Color.Black) > wcagContrastRatio(palette.text, Color.White)
        if (paletteIsDark == dark) return palette
        val mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT
        return tandemPaletteFor(mode, dark, accent, highContrast = palette.highContrast)
    }

    private companion object {
        const val TEXT = 4.5f
        const val STATE_LAYER = 0.12f
    }
}
