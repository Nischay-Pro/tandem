package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.tandemforactual.ui.design.theme.tandemPalette

/**
 * Which category colour an item takes: its category's place among [rankedCategoryIds], so a category keeps one colour
 * across pages; [fallback] counts on past them for an item without one.
 */
internal fun yearReviewColorIndex(
    categoryId: String?,
    rankedCategoryIds: List<String>,
    fallback: Int,
): Int = rankedCategoryIds.indexOf(categoryId).takeIf { it >= 0 } ?: (rankedCategoryIds.size + fallback)

@Composable
internal fun yearReviewItemColor(index: Int): Color {
    val colors = tandemPalette.categories
    return colors[index.mod(colors.size)]
}
