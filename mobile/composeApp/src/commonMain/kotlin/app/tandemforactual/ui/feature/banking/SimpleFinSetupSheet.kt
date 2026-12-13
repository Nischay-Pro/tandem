@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.ChoiceRow
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.design.theme.tandemRevealEnter
import app.tandemforactual.ui.design.theme.tandemRevealExit
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_cancel
import app.tandemforactual.ui.generated.resources.bank_setup_token
import app.tandemforactual.ui.generated.resources.bank_simplefin_access_check_failed
import app.tandemforactual.ui.generated.resources.bank_simplefin_budget_only
import app.tandemforactual.ui.generated.resources.bank_simplefin_checking_access
import app.tandemforactual.ui.generated.resources.bank_simplefin_intro
import app.tandemforactual.ui.generated.resources.bank_simplefin_paste
import app.tandemforactual.ui.generated.resources.bank_simplefin_remove
import app.tandemforactual.ui.generated.resources.bank_simplefin_remove_detail
import app.tandemforactual.ui.generated.resources.bank_simplefin_save
import app.tandemforactual.ui.generated.resources.bank_simplefin_scope_budget
import app.tandemforactual.ui.generated.resources.bank_simplefin_scope_budget_detail
import app.tandemforactual.ui.generated.resources.bank_simplefin_scope_server
import app.tandemforactual.ui.generated.resources.bank_simplefin_scope_server_detail
import app.tandemforactual.ui.generated.resources.bank_simplefin_title
import com.composables.icons.lucide.KeyRound
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** Hands a SimpleFIN setup token to the Actual server, for this budget alone or, for admins, every budget on the server. */
@Composable
internal fun SimpleFinSetupSheet(
    setup: SimpleFinSetup?,
    onDismiss: () -> Unit,
    onSave: (String, BankCredentialSource) -> Unit,
    onRemove: () -> Unit,
) {
    val palette = tandemPalette
    val visible = setup != null
    var token by remember(visible) { mutableStateOf("") }
    var scope by remember(visible) { mutableStateOf<BankCredentialSource?>(null) }
    var confirmingRemove by remember(visible) { mutableStateOf(false) }
    val serverNow = setup?.allowServer == true && setup.current == BankCredentialSource.SERVER
    val initialTarget = if (serverNow) BankCredentialSource.SERVER else BankCredentialSource.BUDGET
    val target = scope ?: initialTarget
    val saving = setup?.saving == true
    val hasChanges = token.isNotBlank() || target != initialTarget
    val requestDismiss = rememberDiscardChangesGuard(hasChanges = hasChanges) { onDismiss() }
    val guardedDismiss = { if (!saving) requestDismiss() }
    TandemChoiceDialog(visible = visible, onDismissRequest = guardedDismiss) {
        SheetCard(
            spacing = TandemSpacing.medium,
            header = {
                TandemModalHeader(
                    stringResource(Res.string.bank_simplefin_title),
                    onClose = guardedDismiss,
                    leadingIcon = Lucide.KeyRound,
                )
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.bank_simplefin_save),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = token.isNotBlank() && !saving && setup?.checkingServerAccess != true,
                    loading = saving,
                ) { onSave(token, target) }
            },
        ) {
            Text(
                stringResource(Res.string.bank_simplefin_intro),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
            TextFieldCard(
                stringResource(Res.string.bank_setup_token),
                token,
                { token = it },
                TextFieldOptions(placeholder = stringResource(Res.string.bank_simplefin_paste), isSecret = true),
            )
            CredentialScopeStatus(setup, target) { scope = it }
            SimpleFinError(setup?.error)
            if (setup?.current == BankCredentialSource.BUDGET) RemoveBudgetTokenRow(saving) { confirmingRemove = true }
        }
    }
    if (confirmingRemove) {
        RemoveSimpleFinTokenDialog(
            saving = saving,
            onDismiss = { confirmingRemove = false },
            onConfirm = {
                confirmingRemove = false
                onRemove()
            },
        )
    }
}

@Composable
private fun ColumnScope.SimpleFinError(error: UiText?) {
    AnimatedVisibility(
        error != null,
        enter = tandemRevealEnter(tandemReduceMotion),
        exit = tandemRevealExit(tandemReduceMotion),
    ) {
        InlineMessage(error?.resolve().orEmpty(), InlineMessageKind.ERROR)
    }
}

@Composable
private fun RemoveBudgetTokenRow(
    saving: Boolean,
    onClick: () -> Unit,
) {
    ListRow(
        stringResource(Res.string.bank_simplefin_remove),
        stringResource(Res.string.bank_simplefin_remove_detail),
        leading = RowLeading.Icon(Lucide.Trash2),
        options = ListRowOptions(titleColor = tandemPalette.negative, showChevron = false),
        onClick = if (saving) null else onClick,
    )
}

@Composable
private fun RemoveSimpleFinTokenDialog(
    saving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.bank_simplefin_remove),
        message = stringResource(Res.string.bank_simplefin_remove_detail),
        confirmLabel = stringResource(Res.string.bank_simplefin_remove),
        dismissLabel = stringResource(Res.string.bank_cancel),
        enabled = !saving,
        onDismissRequest = { if (!saving) onDismiss() },
        onConfirm = onConfirm,
    )
}

/** Whether the server check is still running or failed, else where the token will be saved. */
@Composable
private fun CredentialScopeStatus(
    setup: SimpleFinSetup?,
    target: BankCredentialSource,
    onChoose: (BankCredentialSource) -> Unit,
) {
    val note =
        when {
            setup?.checkingServerAccess == true -> Res.string.bank_simplefin_checking_access
            setup?.serverAccessCheckFailed == true -> Res.string.bank_simplefin_access_check_failed
            else -> null
        }
    if (note == null) {
        CredentialScopeChoice(setup?.allowServer == true, target, onChoose)
    } else {
        Text(stringResource(note), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    }
}

@Composable
private fun CredentialScopeChoice(
    allowServer: Boolean,
    target: BankCredentialSource,
    onChoose: (BankCredentialSource) -> Unit,
) {
    if (!allowServer) {
        Text(
            stringResource(Res.string.bank_simplefin_budget_only),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
        return
    }
    ChoiceRow(
        stringResource(Res.string.bank_simplefin_scope_budget),
        stringResource(Res.string.bank_simplefin_scope_budget_detail),
        target == BankCredentialSource.BUDGET,
    ) {
        onChoose(BankCredentialSource.BUDGET)
    }
    ChoiceRow(
        stringResource(Res.string.bank_simplefin_scope_server),
        stringResource(Res.string.bank_simplefin_scope_server_detail),
        target == BankCredentialSource.SERVER,
    ) { onChoose(BankCredentialSource.SERVER) }
}
