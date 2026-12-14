@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.ui.core.state.AccountSort
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.BudgetCategoryStyle
import app.tandemforactual.ui.core.state.collapseBudgetSections
import app.tandemforactual.ui.core.state.expandBudgetSections
import app.tandemforactual.ui.core.state.isBudgetSectionCollapsed
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_add_account
import app.tandemforactual.ui.generated.resources.header_account_actions
import app.tandemforactual.ui.generated.resources.header_cards
import app.tandemforactual.ui.generated.resources.header_category_amounts
import app.tandemforactual.ui.generated.resources.header_collapse_all
import app.tandemforactual.ui.generated.resources.header_custom_order
import app.tandemforactual.ui.generated.resources.header_expand_all
import app.tandemforactual.ui.generated.resources.header_fully_spent_categories
import app.tandemforactual.ui.generated.resources.header_group_totals
import app.tandemforactual.ui.generated.resources.header_hide_amounts
import app.tandemforactual.ui.generated.resources.header_lock_budget
import app.tandemforactual.ui.generated.resources.header_manage_bank_connections
import app.tandemforactual.ui.generated.resources.header_rings
import app.tandemforactual.ui.generated.resources.header_rows
import app.tandemforactual.ui.generated.resources.header_selected
import app.tandemforactual.ui.generated.resources.header_show
import app.tandemforactual.ui.generated.resources.header_sort_accounts
import app.tandemforactual.ui.generated.resources.header_status_colours
import app.tandemforactual.ui.generated.resources.menu_switch_budget
import app.tandemforactual.ui.generated.resources.menu_sync_center
import app.tandemforactual.ui.generated.resources.security_privacy
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ChartNoAxesColumn
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronsDownUp
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.List
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sigma
import org.jetbrains.compose.resources.stringResource

/** Overflow menu on the budget header: lock, switch budget, amount style and privacy. */
@Composable
internal fun BudgetHeaderMenu(
    expanded: Boolean,
    state: AppState,
    onDismiss: () -> Unit,
    onSwitchBudget: () -> Unit,
    groupSectionKeys: List<String> = emptyList(),
) {
    TandemHeaderMenu(expanded = expanded, onDismiss = onDismiss) {
        if (state.selectedBudgetEncrypted && state.encryptedPassword.isNotBlank()) {
            HeaderMenuAction(Lucide.Lock, stringResource(Res.string.header_lock_budget), onClick = {
                onDismiss()
                state.encryptedPassword = ""
            })
        }
        HeaderMenuAction(Lucide.ArrowLeftRight, stringResource(Res.string.menu_switch_budget), onClick = onSwitchBudget)
        if (groupSectionKeys.isNotEmpty()) {
            val allCollapsed = groupSectionKeys.all { state.isBudgetSectionCollapsed(it) }
            HeaderMenuAction(
                if (allCollapsed) Lucide.ChevronsUpDown else Lucide.ChevronsDownUp,
                stringResource(if (allCollapsed) Res.string.header_expand_all else Res.string.header_collapse_all),
                onClick = {
                    if (allCollapsed) {
                        state.expandBudgetSections(groupSectionKeys)
                    } else {
                        state.collapseBudgetSections(groupSectionKeys)
                    }
                    onDismiss()
                },
            )
        }
        BudgetDisplayChoices(state, onDismiss)
        HeaderMenuDivider()
        HeaderMenuLabel(stringResource(Res.string.security_privacy))
        HeaderMenuChoice(
            Lucide.EyeOff,
            stringResource(Res.string.header_hide_amounts),
            selected = state.privacyModeEnabled,
            role = Role.Checkbox,
            onClick = { state.privacyModeEnabled = !state.privacyModeEnabled },
        )
    }
}

@Composable
private fun BudgetDisplayChoices(
    state: AppState,
    onDismiss: () -> Unit,
) {
    HeaderMenuDivider()
    HeaderMenuLabel(stringResource(Res.string.header_category_amounts))
    val chooseStyle = { style: BudgetCategoryStyle ->
        state.budgetCategoryStyle = style
        onDismiss()
    }
    val style = state.budgetCategoryStyle
    HeaderMenuChoice(
        Lucide.List,
        stringResource(Res.string.header_rows),
        selected = style == BudgetCategoryStyle.ROWS,
        onClick = { chooseStyle(BudgetCategoryStyle.ROWS) },
    )
    HeaderMenuChoice(
        Lucide.ChartNoAxesColumn,
        stringResource(Res.string.header_cards),
        selected = style == BudgetCategoryStyle.CARDS,
        onClick = { chooseStyle(BudgetCategoryStyle.CARDS) },
    )
    HeaderMenuChoice(
        Lucide.CircleDashed,
        stringResource(Res.string.header_rings),
        selected = style == BudgetCategoryStyle.RINGS,
        onClick = { chooseStyle(BudgetCategoryStyle.RINGS) },
    )
    HeaderMenuDivider()
    HeaderMenuLabel(stringResource(Res.string.header_show))
    HeaderMenuChoice(
        Lucide.CircleCheck,
        stringResource(Res.string.header_fully_spent_categories),
        selected = !state.budgetHideSpentCategories,
        role = Role.Checkbox,
        onClick = { state.budgetHideSpentCategories = !state.budgetHideSpentCategories },
    )
    HeaderMenuChoice(
        Lucide.Palette,
        stringResource(Res.string.header_status_colours),
        selected = state.budgetStatusColors,
        role = Role.Checkbox,
        onClick = { state.budgetStatusColors = !state.budgetStatusColors },
    )
    HeaderMenuChoice(
        Lucide.Sigma,
        stringResource(Res.string.header_group_totals),
        selected = state.budgetGroupTotals,
        role = Role.Checkbox,
        onClick = { state.budgetGroupTotals = !state.budgetGroupTotals },
    )
}

/** Overflow menu on the accounts header. */
@Composable
internal fun AccountHeaderMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onAddAccount: () -> Unit,
    onManageBanks: () -> Unit,
    onSwitchBudget: () -> Unit,
    onOpenSync: () -> Unit,
    activeSort: AccountSort?,
    onSort: (AccountSort?) -> Unit,
) {
    TandemHeaderMenu(expanded = expanded, onDismiss = onDismiss) {
        HeaderMenuLabel(stringResource(Res.string.header_account_actions))
        HeaderMenuAction(Lucide.Plus, stringResource(Res.string.accounts_add_account), onClick = onAddAccount)
        HeaderMenuAction(Lucide.Landmark, stringResource(Res.string.header_manage_bank_connections), onClick = onManageBanks)
        HeaderMenuDivider()
        HeaderMenuLabel(stringResource(Res.string.header_sort_accounts))
        HeaderMenuChoice(
            Lucide.GripVertical,
            stringResource(Res.string.header_custom_order),
            selected = activeSort == null,
            onClick = { onSort(null) },
        )
        AccountSort.entries.forEach { option ->
            val icon = if (option.ascending) Lucide.ArrowUp else Lucide.ArrowDown
            HeaderMenuChoice(icon, stringResource(option.label), selected = activeSort == option, onClick = { onSort(option) })
        }
        HeaderMenuDivider()
        HeaderMenuAction(Lucide.ArrowLeftRight, stringResource(Res.string.menu_switch_budget), onClick = onSwitchBudget)
        HeaderMenuAction(Lucide.CloudSync, stringResource(Res.string.menu_sync_center), onClick = onOpenSync)
    }
}

@Composable
private fun HeaderMenuLabel(label: String) {
    Text(
        label,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun HeaderMenuDivider() {
    Box(Modifier.padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall)) {
        DividerLine()
    }
}

@Composable
internal fun HeaderMenuChoice(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    role: Role = Role.RadioButton,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.control))
            .clickable(role = role, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium),
            tint = if (selected) palette.accent else palette.muted,
        )
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = if (selected) palette.accent else palette.text,
            fontSize = TandemTypography.compactBody,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
        if (selected) {
            Icon(
                Lucide.Check,
                contentDescription = stringResource(Res.string.header_selected),
                modifier = Modifier.size(TandemIconSize.medium),
                tint = palette.accent,
            )
        }
    }
}
