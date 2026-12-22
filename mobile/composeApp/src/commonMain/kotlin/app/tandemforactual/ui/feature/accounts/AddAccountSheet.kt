@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.createBudgetAccount
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_add_account
import app.tandemforactual.ui.generated.resources.accounts_adding
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_current_balance
import app.tandemforactual.ui.generated.resources.accounts_group
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.accounts_name_placeholder
import app.tandemforactual.ui.generated.resources.accounts_no_group
import app.tandemforactual.ui.generated.resources.accounts_off_budget_detail
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.common_close
import com.composables.icons.lucide.FolderKey
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.WalletCards
import com.composables.icons.lucide.X
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Task sheet for creating a new account with a name, current balance, type, group and off-budget flag. */
@Composable
internal fun AddAccountSheet(
    sheet: AddAccountSheetState,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val scope = rememberCoroutineScope()
    val close = rememberDiscardChangesGuard(sheet.hasChanges) { sheet.visible = false }
    TandemTaskSheet(
        visible = sheet.visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) close() },
        onDismissed = {},
    ) {
        SheetCard(
            maxWidth = 480.dp,
            header = {
                AddAccountSheetHeader(enabled = !mobileSession.isPerformingBudgetAction, onClose = close)
            },
            actions = { AddAccountSheetActions(sheet, state, mobileSession, scope, close) },
        ) {
            TextFieldCard(
                stringResource(Res.string.accounts_name),
                sheet.name,
                { sheet.name = it },
                TextFieldOptions(placeholder = stringResource(Res.string.accounts_name_placeholder), autoFocus = true),
            )
            BalanceDraftField(
                stringResource(Res.string.accounts_current_balance),
                sheet.balance,
                mobileSession.isPerformingBudgetAction,
            ) { sheet.balance = it }
            AccountKindPicker(sheet.kind ?: AccountKind.OTHER, suggested = sheet.kindKey.isBlank() && sheet.name.isNotBlank()) {
                sheet.kindKey = it.key
            }
            AccountGroupPicker(mobileSession, sheet.groupId) { sheet.groupId = it }
            ToggleRow(
                stringResource(Res.string.bank_off_budget),
                stringResource(Res.string.accounts_off_budget_detail),
                checked = sheet.offBudget,
                enabled = !mobileSession.isPerformingBudgetAction,
                leadingIcon = Lucide.Tags,
                onChange = { sheet.offBudget = it },
            )
            budgetActionFeedbackMessage(mobileSession)
        }
    }
}

/** Icon, title and close button at the top of the add-account sheet. */
@Composable
private fun AddAccountSheetActions(
    sheet: AddAccountSheetState,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    onCancel: () -> Unit,
) {
    val balanceMinor = startingBalanceMinor(sheet.balance) { state.parseAmountMinorUnits(it) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemActionButton(
            stringResource(Res.string.accounts_cancel),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            enabled = !mobileSession.isPerformingBudgetAction,
            onClick = onCancel,
        )
        TandemActionButton(
            stringResource(
                if (mobileSession.isPerformingBudgetAction) Res.string.accounts_adding else Res.string.accounts_add_account,
            ),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Plus,
            enabled = !mobileSession.isPerformingBudgetAction && sheet.name.isNotBlank() && balanceMinor != null,
            loading = mobileSession.isPerformingBudgetAction,
        ) {
            scope.launch {
                val created =
                    mobileSession.budgetEdits.createBudgetAccount(
                        state.selectedBudgetId,
                        sheet.name,
                        sheet.offBudget,
                        sheet.groupId.ifBlank { null },
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                        sheet.kind,
                        balanceMinor ?: 0L,
                    )
                if (created) sheet.visible = false
            }
        }
    }
}

@Composable
private fun AddAccountSheetHeader(
    enabled: Boolean,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(tandemPalette.accentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Lucide.WalletCards,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.large),
                tint = tandemPalette.accent,
            )
        }
        Text(
            stringResource(Res.string.accounts_add_account),
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Bold,
        )
        TandemIconButton(
            Lucide.X,
            stringResource(Res.string.common_close),
            sizeDp = 40,
            iconSizeDp = 18,
            containerColor = tandemPalette.raised,
            enabled = enabled,
            onClick = onClose,
        )
    }
}

/** Row with a dropdown for choosing the new account's group. */
@Composable
private fun AccountGroupPicker(
    mobileSession: TandemMobileSession,
    groupId: String,
    onGroupIdChange: (String) -> Unit,
) {
    var accountGroupMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val accountGroupOptions =
        remember(mobileSession.accountGroupRecords) {
            mobileSession.accountGroupRecords
                .mapNotNull { record -> record.recordName()?.let { record.recordId to it } }
                .sortedBy { it.second.lowercase() }
        }
    Box {
        val groupName = accountGroupOptions.firstOrNull { it.first == groupId }?.second ?: stringResource(Res.string.accounts_no_group)
        ListRow(
            stringResource(Res.string.accounts_group),
            leading = RowLeading.Icon(Lucide.FolderKey),
            onClick = { accountGroupMenuExpanded = true },
            trailingContent = { PickerValue(groupName, opens = true) },
        )
        DropdownMenu(
            expanded = accountGroupMenuExpanded,
            onDismissRequest = { accountGroupMenuExpanded = false },
        ) {
            DropdownMenuItem(onClick = {
                onGroupIdChange("")
                accountGroupMenuExpanded = false
            }) {
                Text(stringResource(Res.string.accounts_no_group), color = tandemPalette.text, fontSize = TandemTypography.compactBody)
            }
            accountGroupOptions.forEach { (optionId, groupName) ->
                DropdownMenuItem(onClick = {
                    onGroupIdChange(optionId)
                    accountGroupMenuExpanded = false
                }) {
                    Text(groupName, color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}
