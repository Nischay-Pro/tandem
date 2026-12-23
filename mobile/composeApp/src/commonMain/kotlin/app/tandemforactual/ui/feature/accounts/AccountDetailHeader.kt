@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.ui.AccountIconTile
import app.tandemforactual.ui.design.buttons.HeaderEditButton
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.templates.AmountHero
import app.tandemforactual.ui.design.templates.EqualColumns
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_activity_empty_add
import app.tandemforactual.ui.generated.resources.accounts_available_balance
import app.tandemforactual.ui.generated.resources.accounts_balance
import app.tandemforactual.ui.generated.resources.accounts_balance_owed
import app.tandemforactual.ui.generated.resources.accounts_choose_a_budget
import app.tandemforactual.ui.generated.resources.accounts_choose_budget
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.accounts_import_statement
import app.tandemforactual.ui.generated.resources.accounts_open_budget_to_view
import app.tandemforactual.ui.generated.resources.accounts_quick_import
import app.tandemforactual.ui.generated.resources.accounts_reconcile
import app.tandemforactual.ui.generated.resources.accounts_reconcile_account
import app.tandemforactual.ui.generated.resources.accounts_update_balance
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.bank_on_budget
import app.tandemforactual.ui.generated.resources.sync_schedule_title_edit
import app.tandemforactual.ui.generated.resources.tools_add_short
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.Scale
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Prompt to choose a budget when none is open. */
@Composable
internal fun AccountDetailChooseBudget(navigation: AppNavigation) {
    PageColumn {
        EmptyStateCard(
            stringResource(Res.string.accounts_choose_a_budget),
            stringResource(Res.string.accounts_open_budget_to_view),
            actionLabel = stringResource(Res.string.accounts_choose_budget),
            onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
        )
    }
}

/** Budget status, edit button and balance hero at the top of the account detail screen. */
@Composable
internal fun AccountDetailHeader(
    accountName: String,
    description: String,
    balance: String,
    converted: String?,
    account: LiveAccountSummary?,
    editEnabled: Boolean,
    onEdit: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        AccountIconTile(accountName, account?.kind, network = account?.cardNetwork)
        Box(Modifier.weight(1f)) {
            if (description.isNotBlank()) Badge(description, tandemPalette.muted)
        }
        if (account != null) {
            HeaderEditButton(
                stringResource(Res.string.sync_schedule_title_edit, accountName),
                enabled = editEnabled,
                onClick = onEdit,
            )
        }
    }
    AmountHero(
        stringResource(accountBalanceLabel(account?.kind, account?.balanceMinor, account?.offBudget == true)),
        balance,
        converted,
    )
}

/** The badge beside the account's icon: Closed for a closed account, as Actual names it, else its budget status. */
internal fun accountStatusLabel(
    closed: Boolean,
    offBudget: Boolean,
): StringResource =
    when {
        closed -> Res.string.accounts_closed_label
        offBudget -> Res.string.bank_off_budget
        else -> Res.string.bank_on_budget
    }

/** The balance hero's label: debts show what is owed, and only on-budget money you hold is called available. */
internal fun accountBalanceLabel(
    kind: AccountKind?,
    balanceMinor: Long?,
    offBudget: Boolean,
): StringResource {
    val debt = kind?.owesMoney == true
    val negative = balanceMinor != null && balanceMinor < 0
    return when {
        debt && (balanceMinor == null || balanceMinor <= 0) -> Res.string.accounts_balance_owed
        debt || offBudget || negative -> Res.string.accounts_balance
        else -> Res.string.accounts_available_balance
    }
}

/** A debt's balance as the hero shows it under Balance owed: what is owed, without a minus sign. */
internal fun owedAsPositive(
    kind: AccountKind?,
    balanceMinor: Long,
): Long = if (accountBalanceLabel(kind, balanceMinor, false) == Res.string.accounts_balance_owed) -balanceMinor else balanceMinor

/** Add, reconcile, import and balance shortcuts for an open account; a closed one takes no new transactions, as in Actual. */
@Composable
internal fun AccountQuickActions(
    accountOpen: Boolean,
    addEnabled: Boolean,
    reconcileEnabled: Boolean,
    importEnabled: Boolean,
    onAdd: () -> Unit,
    onReconcile: () -> Unit,
    onImport: () -> Unit,
    onUpdateBalance: () -> Unit,
) {
    if (!accountOpen) return
    EqualColumns(TandemSpacing.small, Modifier.fillMaxWidth()) {
        AccountQuickAction(
            Lucide.Plus,
            stringResource(Res.string.tools_add_short),
            stringResource(Res.string.account_activity_empty_add),
            enabled = addEnabled,
            emphasized = true,
            onClick = onAdd,
        )
        AccountQuickAction(
            Lucide.Check,
            stringResource(Res.string.accounts_reconcile),
            stringResource(Res.string.accounts_reconcile_account),
            enabled = reconcileEnabled,
            onClick = onReconcile,
        )
        AccountQuickAction(
            Lucide.Receipt,
            stringResource(Res.string.accounts_quick_import),
            stringResource(Res.string.accounts_import_statement),
            enabled = importEnabled,
            onClick = onImport,
        )
        AccountQuickAction(
            Lucide.Scale,
            stringResource(Res.string.accounts_balance),
            stringResource(Res.string.accounts_update_balance),
            enabled = addEnabled,
            onClick = onUpdateBalance,
        )
    }
}

@Composable
private fun AccountQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accessibilityLabel: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val content = if (emphasized) palette.accentContent else palette.text
    Column(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ACTION_ALPHA }
            .clip(RoundedCornerShape(TandemShapes.large))
            .background(if (emphasized) palette.accent else palette.raised)
            .then(
                if (emphasized) {
                    Modifier
                } else {
                    Modifier.border(1.dp, palette.border, RoundedCornerShape(TandemShapes.large))
                },
            ).clickable(enabled = enabled, role = Role.Button, onClickLabel = accessibilityLabel, onClick = onClick)
            .semantics { contentDescription = accessibilityLabel }
            .padding(horizontal = TandemSpacing.extraSmall, vertical = TandemSpacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = content)
        Text(
            label,
            color = content,
            fontSize = TandemTypography.label,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val DISABLED_ACTION_ALPHA = 0.45f
