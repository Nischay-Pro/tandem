package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.setCategoryIconChoice
import app.tandemforactual.ui.design.rows.LocalRowLogos
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.RowLogos
import app.tandemforactual.ui.design.rows.resolvedLeading
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Store
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryRowLeadingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun resolve(
        logos: RowLogos,
        leading: RowLeading,
    ): Pair<RowLeading?, RowLeading?> {
        var shown: RowLeading? = null
        var budget: RowLeading? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalRowLogos provides logos) {
                    shown = resolvedLeading(leading, LocalRowLogos.current)
                    budget = (leading as? RowLeading.Category)?.let { logos.categoryLeading(it.id, it.name) }
                }
            }
        }
        composeTestRule.waitForIdle()
        return shown to budget
    }

    @Test
    fun aCategoryRowShowsThePickedIconInTheCategorysColourAsBudgetDoes() {
        val state = AppState().apply { setCategoryIconChoice("c1", "Home") }
        val logos = RowLogos(payee = { null }, account = { null }, categoryLeading = { id, name -> state.categoryLeading(id, name) })

        val (shown, budget) = resolve(logos, RowLeading.Category("c1", "Zorbing"))

        assertEquals(budget, shown)
        val icon = shown as RowLeading.Icon
        assertEquals(Lucide.House, icon.imageVector)
        assertNotNull(icon.tint)
    }

    @Test
    fun aBrandMarkPickedForACategoryReachesTheRow() {
        val brand = RowLeading.Merchant(null, Lucide.Store)
        val logos = RowLogos(payee = { null }, account = { null }, categoryLeading = { _, _ -> brand })

        assertEquals(brand, resolve(logos, RowLeading.Category("c1", "Streaming")).first)
    }

    @Test
    fun otherLeadingsAreLeftAsTheyAre() {
        val logos = RowLogos(payee = { null }, account = { null }, categoryLeading = { _, _ -> RowLeading.None })
        val letter = RowLeading.Letter("A")

        assertEquals(letter, resolve(logos, letter).first)
    }
}
