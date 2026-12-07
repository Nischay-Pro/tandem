package app.tandemforactual.ui.design.theme

import androidx.compose.ui.graphics.lerp
import kotlin.test.Test
import kotlin.test.assertEquals

class PaletteLerpTest {
    private val purple = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
    private val other = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.entries.last())

    @Test
    fun blendsEveryColorByTheSameFraction() {
        val halfway = purple.lerpTo(other, 0.5f)

        assertEquals(lerp(purple.accent, other.accent, 0.5f), halfway.accent)
        assertEquals(lerp(purple.accentSurface, other.accentSurface, 0.5f), halfway.accentSurface)
        assertEquals(other.categories, halfway.categories)
    }
}
