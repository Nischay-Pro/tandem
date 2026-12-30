package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.colorFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TandemRiderColorsTest {
    @Test
    fun bothRidersWearTheSameTrousersWhateverTheAccent() {
        listOf(true, false).forEach { dark ->
            val trousers =
                AccentChoice.entries.flatMap { accent ->
                    val colors = tandemColors(accent.colorFor(dark), dark)
                    listOf(colors.frontShirt, colors.rearShirt).map { colors.rider(it).let { rider -> rider.leg to rider.farLeg } }
                }

            assertEquals(1, trousers.distinct().size, "dark=$dark: ${trousers.distinct()}")
        }
    }

    @Test
    fun theFarLegIsOnlyATouchApartFromTheNearOne() {
        listOf(true, false).forEach { dark ->
            AccentChoice.entries.forEach { accent ->
                val colors = tandemColors(accent.colorFor(dark), dark)
                listOf(colors.frontShirt, colors.rearShirt).forEach { shirt ->
                    val rider = colors.rider(shirt)
                    val apart = contrast(rider.leg, rider.farLeg)

                    assertTrue(apart > 1.15f && apart < 2f, "dark=$dark ${accent.name}: $apart")
                }
            }
        }
    }

    @Test
    fun theFarSleeveIsTheShirtInShade() {
        listOf(true, false).forEach { dark ->
            AccentChoice.entries.forEach { accent ->
                val colors = tandemColors(accent.colorFor(dark), dark)
                listOf(colors.frontShirt, colors.rearShirt).forEach { shirt ->
                    val sleeve = colors.rider(shirt).farSleeve

                    assertTrue(sleeve.luminance() < shirt.luminance(), "dark=$dark ${accent.name}")
                }
            }
        }
    }

    private fun contrast(
        first: Color,
        second: Color,
    ): Float {
        val (low, high) = listOf(first.luminance(), second.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }
}
