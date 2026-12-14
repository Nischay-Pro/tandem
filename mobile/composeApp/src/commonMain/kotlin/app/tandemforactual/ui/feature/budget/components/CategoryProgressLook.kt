package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.categoryProgress
import app.tandemforactual.ui.feature.budget.categorySpentPercent
import app.tandemforactual.ui.feature.budget.incomeProgress
import app.tandemforactual.ui.feature.budget.wholePercentOf
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_ring_overspent
import app.tandemforactual.ui.generated.resources.budget_ring_received
import app.tandemforactual.ui.generated.resources.budget_ring_spent
import org.jetbrains.compose.resources.StringResource

/** How full a category's progress is drawn, its colours, and the unclamped percent screen readers hear. */
internal class CategoryProgressLook(
    val fraction: Float,
    val color: Color,
    val track: Color,
    val description: StringResource,
    val percent: Long,
)

@Composable
internal fun categoryProgressLook(
    state: AppState,
    category: LiveCategorySummary,
    words: BudgetCategoryWords,
): CategoryProgressLook? {
    val palette = tandemPalette
    return when {
        !words.isIncome -> {
            val overspent = category.balanceMinor < 0L
            CategoryProgressLook(
                categoryProgress(category.balanceMinor, category.activityMinor),
                categoryBarColor(state, overspent),
                palette.accent.copy(alpha = 0.16f),
                if (overspent) Res.string.budget_ring_overspent else Res.string.budget_ring_spent,
                categorySpentPercent(category.balanceMinor, category.activityMinor),
            )
        }

        words.plan != null -> {
            CategoryProgressLook(
                incomeProgress(category.activityMinor, category.assignedMinor),
                palette.positive,
                palette.positive.copy(alpha = 0.16f),
                Res.string.budget_ring_received,
                wholePercentOf(category.activityMinor, category.assignedMinor),
            )
        }

        else -> {
            null
        }
    }
}

@Composable
internal fun categoryBarColor(
    state: AppState,
    overspent: Boolean,
): Color {
    val palette = tandemPalette
    return when {
        !overspent -> palette.accent
        state.budgetStatusColors -> palette.negative
        else -> palette.text
    }
}
