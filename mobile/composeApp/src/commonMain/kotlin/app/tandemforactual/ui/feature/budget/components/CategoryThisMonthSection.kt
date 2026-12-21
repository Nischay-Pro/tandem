@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryCarryover
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.currencyFractionDigitsForDisplay
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.LabelAndValue
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.openCategoryActivity
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_activity
import app.tandemforactual.ui.generated.resources.budget_available_detail
import app.tandemforactual.ui.generated.resources.budget_edit_amount
import app.tandemforactual.ui.generated.resources.budget_equation_available
import app.tandemforactual.ui.generated.resources.budget_equation_budgeted
import app.tandemforactual.ui.generated.resources.budget_move_money
import app.tandemforactual.ui.generated.resources.budget_remaining_detail
import app.tandemforactual.ui.generated.resources.budget_rollover_balance
import app.tandemforactual.ui.generated.resources.budget_rollover_balance_detail
import app.tandemforactual.ui.generated.resources.budget_rollover_income
import app.tandemforactual.ui.generated.resources.budget_rollover_income_detail
import app.tandemforactual.ui.generated.resources.budget_rollover_overspending
import app.tandemforactual.ui.generated.resources.budget_rollover_overspending_detail
import app.tandemforactual.ui.generated.resources.budget_this_month
import app.tandemforactual.ui.generated.resources.budget_word_assigned
import app.tandemforactual.ui.generated.resources.budget_word_expected
import app.tandemforactual.ui.generated.resources.budget_word_remaining
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.WalletCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** "This month" card with the category's planned amount, activity, rollover and icon. */
@Composable
internal fun CategoryThisMonthSection(
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
    moveMoneyCategories: List<Pair<String, LiveCategorySummary>>,
    isLiveBudget: Boolean,
    isTrackingBudget: Boolean,
    scope: CoroutineScope,
    isIncome: Boolean = false,
) {
    SectionCard(stringResource(Res.string.budget_this_month)) {
        val planTitle = categoryPlanTitle(isIncome, isTrackingBudget)
        if (planTitle != null) {
            AssignedAmountRow(state, mobileSession, category, isLiveBudget, stringResource(planTitle)) {
                sheets.assignedAmountDraft = state.formatAmount(category.assignedMinor)
                mobileSession.feedback.clearBudgetActionMessage()
                sheets.showAssignedAmountDialog = true
            }
            DividerLine()
        }
        ListRow(
            stringResource(Res.string.budget_activity),
            "${state.selectedMonth} · ${state.maskedCurrency(category.activityMinor)}",
            leading = RowLeading.Icon(Lucide.Receipt),
            onClick = { openCategoryActivity(state, navigation, category.id, category.name) },
        )
        if (isLiveBudget && offersRollover(isIncome, isTrackingBudget)) {
            DividerLine()
            RolloverRow(state, mobileSession, category, scope, isTrackingBudget, isIncome)
        }
        if (isLiveBudget && !isTrackingBudget && !isIncome) {
            DividerLine()
            ListRow(
                stringResource(Res.string.budget_move_money),
                leading = RowLeading.Icon(Lucide.ArrowLeftRight),
                onClick = { openMoveMoney(state, mobileSession, category, sheets, moveMoneyCategories) },
            )
        }
        DividerLine()
        CategoryIconPickerRow(state, category, editable = isLiveBudget && !state.readOnlyMode)
        if (!isIncome) {
            DividerLine()
            if (isTrackingBudget) {
                ListRow(
                    stringResource(Res.string.budget_word_remaining),
                    stringResource(Res.string.budget_remaining_detail),
                    state.maskedCurrency(category.balanceMinor),
                    leading = RowLeading.Icon(Lucide.Gauge),
                )
            } else {
                ListRow(
                    stringResource(Res.string.budget_equation_available),
                    stringResource(Res.string.budget_available_detail),
                    state.maskedCurrency(category.balanceMinor),
                    leading = RowLeading.Icon(Lucide.PiggyBank),
                )
            }
        }
    }
}

private fun openMoveMoney(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    sheets: CategoryDetailSheetState,
    moveMoneyCategories: List<Pair<String, LiveCategorySummary>>,
) {
    val preset = moveMoneyDefaults(category, moveMoneyCategories.map { it.second })
    sheets.moveMoneyFromId = preset.fromId
    sheets.moveMoneyToId = preset.toId
    sheets.moveMoneyAmountDraft = preset.amountMinor?.let { state.formatAmount(it) }.orEmpty()
    mobileSession.feedback.clearBudgetActionMessage()
    sheets.showMoveMoneyDialog = true
}

/** The name of a category's monthly plan; envelope income has none because income isn't assigned. */
internal fun categoryPlanTitle(
    isIncome: Boolean,
    isTrackingBudget: Boolean,
): StringResource? =
    when {
        isIncome && isTrackingBudget -> Res.string.budget_word_expected
        isIncome -> null
        isTrackingBudget -> Res.string.budget_equation_budgeted
        else -> Res.string.budget_word_assigned
    }

/** As in Actual, a tracking budget's income categories have no balance to roll over; envelope income can be held. */
internal fun offersRollover(
    isIncome: Boolean,
    isTrackingBudget: Boolean,
): Boolean = !(isIncome && isTrackingBudget)

/** As Actual's `acceptsTemplates`: income categories take templates only in a tracking budget. */
internal fun acceptsTemplates(
    isIncome: Boolean,
    isTrackingBudget: Boolean,
): Boolean = isTrackingBudget || !isIncome

@Composable
internal fun RolloverRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    scope: CoroutineScope,
    isTrackingBudget: Boolean = false,
    isIncome: Boolean = false,
) {
    val (title, detail) =
        when {
            isTrackingBudget -> Res.string.budget_rollover_balance to Res.string.budget_rollover_balance_detail
            isIncome -> Res.string.budget_rollover_income to Res.string.budget_rollover_income_detail
            else -> Res.string.budget_rollover_overspending to Res.string.budget_rollover_overspending_detail
        }
    ToggleRow(
        stringResource(title),
        stringResource(detail),
        checked = category.carryover,
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
        leadingIcon = Lucide.RefreshCw,
    ) { enabled ->
        scope.launch {
            mobileSession.budgetEdits.setBudgetCategoryCarryover(
                state.selectedBudgetId,
                category.id,
                state.selectedMonthId,
                enabled,
                state.encryptedPassword.takeIf { it.isNotBlank() },
                resetsHold = isIncome && !isTrackingBudget,
            )
        }
    }
}

@Composable
private fun AssignedAmountRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    isLiveBudget: Boolean,
    title: String,
    onClick: () -> Unit,
) {
    val editLabel = stringResource(Res.string.budget_edit_amount, title.lowercase())
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = TandemLayout.listRowMinHeight)
            .clickable(
                enabled = isLiveBudget && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                role = Role.Button,
                onClickLabel = editLabel,
                onClick = onClick,
            ).padding(
                horizontal = TandemLayout.listRowHorizontalInset,
                vertical = TandemLayout.listRowVerticalInset,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemLayout.listRowGap),
    ) {
        Box(
            Modifier
                .size(TandemLayout.listRowLeadingSize)
                .clip(RoundedCornerShape(TandemShapes.medium))
                .background(tandemPalette.raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Lucide.HandCoins,
                contentDescription = null,
                modifier = Modifier.size(TandemLayout.listRowIconSize),
                tint = tandemPalette.accent,
            )
        }
        LabelAndValue(
            Modifier.weight(1f),
            value = {
                PrivacyAmountText(
                    state.maskedCurrency(category.assignedMinor),
                    privacyModeEnabled = false,
                    fractionDigits = state.currencyFractionDigitsForDisplay,
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                )
            },
        ) {
            Text(title, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        }
        if (isLiveBudget) {
            Icon(
                Lucide.Pencil,
                contentDescription = editLabel,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = if (state.readOnlyMode) tandemPalette.muted else tandemPalette.accent,
            )
        }
    }
}
