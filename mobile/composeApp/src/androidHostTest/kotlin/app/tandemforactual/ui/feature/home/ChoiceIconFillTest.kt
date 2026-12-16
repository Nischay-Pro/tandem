package app.tandemforactual.ui.feature.home

import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import kotlin.test.Test
import kotlin.test.assertTrue

class ChoiceIconFillTest {
    @Test
    fun anUnchosenGoalsIconTileShowsOnAWhiteCardAndAChosenOneStandsOutMore() {
        val light = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
        val unchosen = wcagContrastRatio(choiceIconFill(light, selected = false), light.surface)
        val chosen = wcagContrastRatio(choiceIconFill(light, selected = true), light.surface)
        assertTrue(unchosen > wcagContrastRatio(light.raised, light.surface) + 0.1f, "unchosen tile contrast $unchosen")
        assertTrue(chosen > unchosen)
    }
}
