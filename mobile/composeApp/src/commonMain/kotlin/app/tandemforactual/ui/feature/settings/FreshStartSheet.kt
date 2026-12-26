@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.FreshStartOptions
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.freshStartBudget
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.fresh_start_clear_bank_links
import app.tandemforactual.ui.generated.resources.fresh_start_clear_bank_links_detail
import app.tandemforactual.ui.generated.resources.fresh_start_create_button
import app.tandemforactual.ui.generated.resources.fresh_start_default_name
import app.tandemforactual.ui.generated.resources.fresh_start_description
import app.tandemforactual.ui.generated.resources.fresh_start_error_generic
import app.tandemforactual.ui.generated.resources.fresh_start_error_no_copy
import app.tandemforactual.ui.generated.resources.fresh_start_error_password
import app.tandemforactual.ui.generated.resources.fresh_start_keep_categories
import app.tandemforactual.ui.generated.resources.fresh_start_keep_categories_detail
import app.tandemforactual.ui.generated.resources.fresh_start_keep_closed_accounts
import app.tandemforactual.ui.generated.resources.fresh_start_keep_current_month
import app.tandemforactual.ui.generated.resources.fresh_start_keep_current_month_detail
import app.tandemforactual.ui.generated.resources.fresh_start_keep_payees_rules
import app.tandemforactual.ui.generated.resources.fresh_start_keep_payees_rules_detail
import app.tandemforactual.ui.generated.resources.fresh_start_name_label
import app.tandemforactual.ui.generated.resources.fresh_start_title
import app.tandemforactual.ui.generated.resources.fresh_start_what_to_keep
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.setup_cancel
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * One-click Fresh Start sheet: creates a new server budget with today's balances and no old transactions,
 * leaving the original budget untouched.
 */
@Composable
internal fun FreshStartSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
    onCreated: (BudgetCatalogItem) -> Unit,
) {
    val defaultName = stringResource(Res.string.fresh_start_default_name, state.selectedBudget)
    val budgetId = state.selectedBudgetId
    var name by rememberSaveable(budgetId, visible) { mutableStateOf(defaultName) }
    var keepCategories by rememberSaveable(budgetId, visible) { mutableStateOf(true) }
    var keepPayeesRules by rememberSaveable(budgetId, visible) { mutableStateOf(true) }
    var keepClosedAccounts by rememberSaveable(budgetId, visible) { mutableStateOf(false) }
    var keepCurrentMonth by rememberSaveable(budgetId, visible) { mutableStateOf(false) }
    var clearBankLinks by rememberSaveable(budgetId, visible) { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember(budgetId, visible) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val readOnlyText = stringResource(Res.string.read_only_change_not_saved)
    val unlockText = stringResource(Res.string.fresh_start_error_password)

    val options =
        FreshStartOptions(
            keepCategories = keepCategories,
            keepPayeesRulesSchedules = keepPayeesRules,
            keepClosedAccounts = keepClosedAccounts,
            keepCurrentMonthBudget = keepCurrentMonth,
            clearBankLinks = clearBankLinks,
        )

    TandemTaskSheet(visible = visible, onDismissRequest = { if (!busy) onDismiss() }, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(stringResource(Res.string.fresh_start_title), enabled = !busy, onClose = onDismiss) },
            actions = {
                FreshStartActions(
                    busy = busy,
                    canCreate = name.isNotBlank() && !state.readOnlyMode,
                    onCancel = onDismiss,
                    onCreate = {
                        if (busy) return@FreshStartActions
                        if (state.readOnlyMode) {
                            error = readOnlyText
                            return@FreshStartActions
                        }
                        val snapshotBudgetId = state.selectedBudgetId
                        val snapshotPassword = state.encryptedPassword.takeIf { it.isNotBlank() }
                        val snapshotName = name.trim()
                        if (state.selectedBudgetEncrypted && snapshotPassword == null) {
                            error = unlockText
                            return@FreshStartActions
                        }
                        busy = true
                        error = null
                        scope.launch {
                            val outcome = runFreshStart(mobileSession, snapshotBudgetId, snapshotPassword, snapshotName, options)
                            busy = false
                            outcome.fold(
                                onSuccess = {
                                    onDismiss()
                                    onCreated(it)
                                },
                                onFailure = { error = it.message },
                            )
                        }
                    },
                )
            },
        ) {
            FreshStartBody(
                budgetName = state.selectedBudget,
                defaultName = defaultName,
                name = name,
                busy = busy,
                keepCategories = keepCategories,
                keepPayeesRules = keepPayeesRules,
                keepClosedAccounts = keepClosedAccounts,
                keepCurrentMonth = keepCurrentMonth,
                clearBankLinks = clearBankLinks,
                error = error,
                onNameChange = { name = it },
                onKeepCategoriesChange = { keepCategories = it },
                onKeepPayeesRulesChange = { keepPayeesRules = it },
                onKeepClosedAccountsChange = { keepClosedAccounts = it },
                onKeepCurrentMonthChange = { keepCurrentMonth = it },
                onClearBankLinksChange = { clearBankLinks = it },
            )
        }
    }
}

@Composable
private fun FreshStartBody(
    budgetName: String,
    defaultName: String,
    name: String,
    busy: Boolean,
    keepCategories: Boolean,
    keepPayeesRules: Boolean,
    keepClosedAccounts: Boolean,
    keepCurrentMonth: Boolean,
    clearBankLinks: Boolean,
    error: String?,
    onNameChange: (String) -> Unit,
    onKeepCategoriesChange: (Boolean) -> Unit,
    onKeepPayeesRulesChange: (Boolean) -> Unit,
    onKeepClosedAccountsChange: (Boolean) -> Unit,
    onKeepCurrentMonthChange: (Boolean) -> Unit,
    onClearBankLinksChange: (Boolean) -> Unit,
) {
    BodyText(stringResource(Res.string.fresh_start_description, budgetName))
    TextFieldCard(
        stringResource(Res.string.fresh_start_name_label),
        name,
        { if (!busy) onNameChange(it) },
        TextFieldOptions(placeholder = defaultName),
    )
    SectionCard(stringResource(Res.string.fresh_start_what_to_keep)) {
        ToggleRow(
            stringResource(Res.string.fresh_start_keep_categories),
            stringResource(Res.string.fresh_start_keep_categories_detail),
            keepCategories,
            enabled = !busy,
            onChange = onKeepCategoriesChange,
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.fresh_start_keep_payees_rules),
            stringResource(Res.string.fresh_start_keep_payees_rules_detail),
            keepPayeesRules,
            enabled = !busy,
            onChange = onKeepPayeesRulesChange,
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.fresh_start_keep_closed_accounts),
            checked = keepClosedAccounts,
            enabled = !busy,
            onChange = onKeepClosedAccountsChange,
        )
        DividerLine()
        ToggleRow(
            stringResource(Res.string.fresh_start_keep_current_month),
            stringResource(Res.string.fresh_start_keep_current_month_detail),
            keepCurrentMonth,
            enabled = !busy,
            onChange = onKeepCurrentMonthChange,
        )
    }
    SectionCard("") {
        ToggleRow(
            stringResource(Res.string.fresh_start_clear_bank_links),
            stringResource(Res.string.fresh_start_clear_bank_links_detail),
            clearBankLinks,
            enabled = !busy,
            onChange = onClearBankLinksChange,
        )
    }
    error?.let { InlineMessage(it, InlineMessageKind.ERROR) }
}

@Composable
private fun FreshStartActions(
    busy: Boolean,
    canCreate: Boolean,
    onCancel: () -> Unit,
    onCreate: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TandemActionButton(
            stringResource(Res.string.setup_cancel),
            TandemActionButtonTone.NEUTRAL,
            Modifier.weight(1f),
            enabled = !busy,
            onClick = onCancel,
        )
        TandemActionButton(
            stringResource(Res.string.fresh_start_create_button),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            icon = Lucide.Sparkles,
            enabled = canCreate && !busy,
            loading = busy,
            onClick = onCreate,
        )
    }
}

private suspend fun runFreshStart(
    mobileSession: TandemMobileSession,
    budgetId: String,
    password: String?,
    name: String,
    options: FreshStartOptions,
): Result<BudgetCatalogItem> =
    try {
        val result = mobileSession.apiClient.freshStartBudget(budgetId, password, name, options)
        Result.success(BudgetCatalogItem(result.budgetId, result.name, result.encrypted))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: TandemApiException) {
        Result.failure(Exception(freshStartErrorMessage(error.errorCode)))
    } catch (_: Exception) {
        Result.failure(Exception(getString(Res.string.fresh_start_error_generic)))
    }

private suspend fun freshStartErrorMessage(errorCode: String): String =
    when (errorCode) {
        "no_device_copy" -> getString(Res.string.fresh_start_error_no_copy)
        "budget_password_required", "budget_password_incorrect" -> getString(Res.string.fresh_start_error_password)
        else -> getString(Res.string.fresh_start_error_generic)
    }
