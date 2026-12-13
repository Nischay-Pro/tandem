@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.core.DAY_START
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.daysInMonth
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryAmount
import app.tandemforactual.ui.core.session.budgetMonthBody
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.CategoryPace
import app.tandemforactual.ui.feature.budget.CategoryPaceStatus
import app.tandemforactual.ui.feature.budget.canQuickAssign
import app.tandemforactual.ui.feature.budget.categoryFundsMinor
import app.tandemforactual.ui.feature.budget.categoryPace
import app.tandemforactual.ui.feature.budget.categoryPaceDetail
import app.tandemforactual.ui.feature.budget.categorySpendingInMonth
import app.tandemforactual.ui.feature.budget.categorySpentMinor
import app.tandemforactual.ui.feature.budget.lastMonthSpendingDetail
import app.tandemforactual.ui.feature.budget.previousMonthId
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_insights
import app.tandemforactual.ui.generated.resources.budget_last_month
import app.tandemforactual.ui.generated.resources.budget_quick_assign_last_month
import app.tandemforactual.ui.generated.resources.budget_quick_budget_last_month
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Spending pace and last-month comparison for a category, with a quick-assign shortcut. */
@Composable
internal fun CategoryInsightsSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    isTrackingBudget: Boolean,
    isIncome: Boolean = false,
) {
    val today = rememberTodayIsoDate()
    val monthId = state.selectedMonthId
    val pace = currentMonthPace(category, monthId, today, isIncome)
    var lastMonthSpent by remember(state.selectedBudgetId, monthId, category.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.selectedBudgetId, monthId, category.id) {
        lastMonthSpent =
            previousMonthId(monthId)?.let { previous ->
                categorySpendingInMonth(mobileSession.budgetMonthBody(state.selectedBudgetId, previous), category.id)
            }
    }
    val lastMonth = lastMonthSpent
    if (pace == null && lastMonth == null) return
    SectionCard(stringResource(Res.string.budget_insights)) {
        pace?.let {
            ListRow(
                stringResource(it.status.title),
                categoryPaceDetail(it, state::maskedCurrency).resolve(),
                leading = RowLeading.Icon(if (it.status == CategoryPaceStatus.ON_TRACK) Lucide.Gauge else Lucide.TriangleAlert),
            )
        }
        if (pace != null && lastMonth != null) DividerLine()
        lastMonth?.let {
            ListRow(
                stringResource(Res.string.budget_last_month),
                lastMonthSpendingDetail(
                    it,
                    categorySpentMinor(category.activityMinor),
                    monthId < today.take(MONTH_LENGTH),
                    state::maskedCurrency,
                ).resolve(),
                leading = RowLeading.Icon(Lucide.History),
            )
        }
        if (lastMonth != null &&
            canQuickAssign(isIncome, state.readOnlyMode, category.assignedMinor, lastMonth, monthId >= today.take(MONTH_LENGTH))
        ) {
            DividerLine()
            QuickAssignRow(state, mobileSession, category.id, lastMonth, isTrackingBudget)
        }
    }
}

private fun currentMonthPace(
    category: LiveCategorySummary,
    monthId: String,
    today: String,
    isIncome: Boolean,
): CategoryPace? {
    val isCurrentMonth = monthId == today.take(MONTH_LENGTH)
    return if (isIncome || !isCurrentMonth) {
        null
    } else {
        categoryPace(
            categoryFundsMinor(category.balanceMinor, category.activityMinor),
            category.activityMinor,
            today.drop(DAY_START).take(2).toIntOrNull() ?: 0,
            daysInMonth(monthId) ?: 0,
        )
    }
}

@Composable
private fun QuickAssignRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    categoryId: String,
    lastMonth: Long,
    isTrackingBudget: Boolean,
) {
    val scope = rememberCoroutineScope()
    ListRow(
        stringResource(if (isTrackingBudget) Res.string.budget_quick_budget_last_month else Res.string.budget_quick_assign_last_month),
        leading = RowLeading.Icon(Lucide.WalletCards),
        trailing = state.maskedCurrency(lastMonth),
        options = ListRowOptions(trailingColor = tandemPalette.accent, muted = mobileSession.isPerformingBudgetAction),
        onClick = {
            if (!mobileSession.isPerformingBudgetAction) {
                scope.launch {
                    mobileSession.budgetEdits.setBudgetCategoryAmount(
                        state.selectedBudgetId,
                        categoryId,
                        state.selectedMonthId,
                        lastMonth,
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    )
                }
            }
        },
    )
}
