package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.OTHER_CATEGORY_CHART_ID
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class CategoryRowColorTest {
    private val palette = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)

    private fun point(
        id: String,
        spending: Long,
    ) = CategorySpendingPoint(id, id, spending)

    @Test
    fun everyRowTheDonutDrawsHasItsSliceColourAndTheRestAreMuted() {
        val categories =
            listOf(
                point("a", 5_000),
                point("b", 3_000),
                point("c", 1_500),
                point("d", 1_000),
                point("tiny", 10),
                point("e", 800),
                point("f", 600),
            )
        val slices = categoryChartPoints(categories).map(CategorySpendingPoint::categoryId)

        categoryCardRows(categories).forEach { row ->
            val color = categoryRowColor(row.categoryId, slices, palette)
            val index = slices.indexOf(row.categoryId)
            if (index >= 0 && row.categoryId != OTHER_CATEGORY_CHART_ID) {
                assertEquals(categorySliceColor(index, false, palette), color, row.categoryId)
            } else {
                assertEquals(palette.muted, color, row.categoryId)
            }
        }
        assertNotEquals(categorySliceColor(0, false, palette), categoryRowColor("tiny", slices, palette))
    }

    @Test
    fun aRefundIsNotDrawnInTheDonutSoItsRowIsMuted() {
        val categories = listOf(point("a", 5_000), point("b", 3_000), point("refund", -400))
        val slices = categoryChartPoints(categories).map(CategorySpendingPoint::categoryId)

        assertEquals(palette.muted, categoryRowColor("refund", slices, palette))
        assertEquals(categorySliceColor(1, false, palette), categoryRowColor("b", slices, palette))
    }
}
