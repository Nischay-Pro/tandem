@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualPickerSearch
import app.tandemforactual.data.actual.matches
import app.tandemforactual.ui.core.DEFAULT_CATEGORY_ACTION
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.PICKER_SEARCH_THRESHOLD
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.navigation.openActivityFor
import app.tandemforactual.ui.core.navigation.openRulesUsing
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NamedItem
import app.tandemforactual.ui.core.state.nameClash
import app.tandemforactual.ui.core.ui.ActivitySearchInput
import app.tandemforactual.ui.core.usage.UsageLinks
import app.tandemforactual.ui.core.usage.UsageSubject
import app.tandemforactual.ui.core.usage.WhereUsedBody
import app.tandemforactual.ui.core.usage.WhereUsedRow
import app.tandemforactual.ui.core.usage.rememberRecordUsage
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_name
import app.tandemforactual.ui.generated.resources.common_back
import app.tandemforactual.ui.generated.resources.rules_choose_payee_to_keep
import app.tandemforactual.ui.generated.resources.rules_confirm_delete_in_alert
import app.tandemforactual.ui.generated.resources.rules_confirm_merge_in_alert
import app.tandemforactual.ui.generated.resources.rules_default_category
import app.tandemforactual.ui.generated.resources.rules_delete
import app.tandemforactual.ui.generated.resources.rules_delete_payee
import app.tandemforactual.ui.generated.resources.rules_find_payee
import app.tandemforactual.ui.generated.resources.rules_merge
import app.tandemforactual.ui.generated.resources.rules_merge_into_another
import app.tandemforactual.ui.generated.resources.rules_no_matching_payees
import app.tandemforactual.ui.generated.resources.rules_payee_filter
import app.tandemforactual.ui.generated.resources.rules_payee_name_taken_merge
import app.tandemforactual.ui.generated.resources.rules_rename
import app.tandemforactual.ui.generated.resources.rules_rename_payee
import app.tandemforactual.ui.generated.resources.rules_save
import app.tandemforactual.ui.generated.resources.rules_saving
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_merge_payee
import app.tandemforactual.ui.generated.resources.usage_where_used
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Merge
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Store
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Task sheet for renaming, merging, deleting or setting the default category of the selected payee. */
@Composable
internal fun ManagePayeeSheet(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>?,
    payees: List<Pair<String, String>>,
    selectedDefaultCategoryId: String?,
    selectedDefaultCategoryLabel: String,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    defaultCategoryContent: @Composable () -> Unit,
) {
    TandemTaskSheet(
        visible = payee.sheetVisible && selectedPayee != null,
        onDismissRequest = {
            if (!mobileSession.isPerformingBudgetAction) payee.sheetVisible = false
        },
        onDismissed = {
            payee.selectedPayeeId = null
            payee.mode = "menu"
        },
    ) {
        if (selectedPayee != null) {
            SheetCard(
                modifier = Modifier.heightIn(max = 620.dp),
                maxWidth = 480.dp,
                header = {
                    ManagePayeeSheetHeader(payee.mode, selectedPayee.second, !mobileSession.isPerformingBudgetAction) {
                        payee.sheetVisible = false
                    }
                },
            ) {
                when (payee.mode) {
                    DEFAULT_CATEGORY_ACTION -> {
                        defaultCategoryContent()
                    }

                    RENAME_ACTION -> {
                        RenamePayeeSection(payee, selectedPayee, payees, state, mobileSession, scope)
                    }

                    MERGE_ACTION -> {
                        MergePayeeSection(payee, selectedPayee, payees, mobileSession)
                    }

                    "confirm-merge" -> {
                        ConfirmInAlertText(Res.string.rules_confirm_merge_in_alert)
                    }

                    DELETE_ACTION -> {
                        ConfirmInAlertText(Res.string.rules_confirm_delete_in_alert)
                    }

                    "usage" -> {
                        PayeeUsageSection(payee, selectedPayee, state, navigation, mobileSession)
                    }

                    else -> {
                        ManagePayeeMenu(
                            payee,
                            selectedPayee,
                            payees,
                            selectedDefaultCategoryId,
                            selectedDefaultCategoryLabel,
                            state,
                            mobileSession,
                        )
                    }
                }
            }
        }
    }
}

/** Points to the alert that asks to confirm the chosen action. */
@Composable
private fun ConfirmInAlertText(text: StringResource) {
    Text(stringResource(text), color = tandemPalette.muted, fontSize = TandemTypography.body)
}

/** Mode icon, title and close button at the top of the manage-payee sheet. */
@Composable
private fun ManagePayeeSheetHeader(
    mode: String,
    payeeName: String,
    enabled: Boolean,
    onClose: () -> Unit,
) {
    TandemModalHeader(
        title =
            when (mode) {
                RENAME_ACTION -> stringResource(Res.string.rules_rename_payee)
                MERGE_ACTION, "confirm-merge" -> stringResource(Res.string.sync_mutation_summary_merge_payee)
                DEFAULT_CATEGORY_ACTION -> stringResource(Res.string.rules_default_category)
                DELETE_ACTION -> stringResource(Res.string.rules_delete_payee)
                "usage" -> stringResource(Res.string.usage_where_used)
                else -> payeeName
            },
        onClose = onClose,
        enabled = enabled,
        leadingIcon =
            when (mode) {
                RENAME_ACTION -> Lucide.Pencil
                "usage" -> Lucide.Link
                DEFAULT_CATEGORY_ACTION -> ConceptIcons.category
                MERGE_ACTION, "confirm-merge" -> Lucide.Merge
                DELETE_ACTION -> Lucide.Trash2
                else -> ConceptIcons.payee
            },
    )
}

/**
 * Name field and save button for renaming the payee. A name another payee already has offers a merge into that payee
 * instead, as two payees with one name can't be told apart.
 */
@Composable
private fun RenamePayeeSection(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    payees: List<Pair<String, String>>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val busy = mobileSession.isPerformingBudgetAction
    val name = payee.nameDraft.trim()
    val sameName = nameClash(name, payees.map { (id, payeeName) -> NamedItem(id, payeeName) }, selectedPayee.first)
    TextFieldCard(stringResource(Res.string.accounts_name), payee.nameDraft, { payee.nameDraft = it })
    if (sameName != null) {
        InlineMessage(stringResource(Res.string.rules_payee_name_taken_merge, sameName.name), InlineMessageKind.INFO)
    }
    budgetActionFeedbackMessage(mobileSession)
    PayeeSheetActions(
        saveLabel =
            stringResource(
                when {
                    busy -> Res.string.rules_saving
                    sameName != null -> Res.string.rules_merge
                    else -> Res.string.rules_save
                },
            ),
        saveEnabled = !state.readOnlyMode && !busy && name.isNotEmpty() && name != selectedPayee.second,
        busy = busy,
        onCancel = { payee.mode = "menu" },
    ) {
        if (sameName != null) {
            payee.mergeTargetId = sameName.id
            payee.mergeReturnMode = RENAME_ACTION
            payee.mode = "confirm-merge"
        } else {
            scope.launch {
                val saved =
                    mobileSession.budgetEdits.manageBudgetPayee(
                        state.selectedBudgetId,
                        selectedPayee.first,
                        RENAME_ACTION,
                        name,
                        null,
                        state.encryptedPassword.takeIf { it.isNotBlank() },
                    )
                if (saved) payee.sheetVisible = false
            }
        }
    }
}

/** Cancel, which goes back to the payee's actions, beside the sheet's save button. */
@Composable
internal fun PayeeSheetActions(
    saveLabel: String,
    saveEnabled: Boolean,
    busy: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    ActionButtonRow {
        TandemActionButton(
            stringResource(Res.string.accounts_cancel),
            TandemActionButtonTone.NEUTRAL,
            enabled = !busy,
            onClick = onCancel,
        )
        TandemActionButton(
            saveLabel,
            TandemActionButtonTone.PRIMARY,
            icon = Lucide.Check,
            enabled = saveEnabled,
            loading = busy,
            onClick = onSave,
        )
    }
}

/** List of other payees to merge the selected payee into. */
@Composable
private fun MergePayeeSection(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    payees: List<Pair<String, String>>,
    mobileSession: TandemMobileSession,
) {
    Text(stringResource(Res.string.rules_choose_payee_to_keep), color = tandemPalette.muted, fontSize = TandemTypography.body)
    budgetActionFeedbackMessage(mobileSession)
    var query by rememberSaveable { mutableStateOf("") }
    val targets = remember(payees, selectedPayee.first) { payees.filterNot { it.first == selectedPayee.first } }
    if (targets.size > PICKER_SEARCH_THRESHOLD) {
        ActivitySearchInput(query, onValueChange = { query = it }, placeholder = stringResource(Res.string.rules_find_payee))
    }
    val shown = remember(targets, query) { ActualPickerSearch.NAMES.matches(targets, query, { it.second }) }
    if (shown.isEmpty()) EmptyState(stringResource(Res.string.rules_no_matching_payees))
    shown.forEach { target ->
        SurfaceCard {
            ListRow(
                target.second,
                leading = RowLeading.Icon(ConceptIcons.payee),
                onClick = {
                    payee.mergeTargetId = target.first
                    payee.mergeReturnMode = MERGE_ACTION
                    payee.mode = "confirm-merge"
                },
            )
        }
    }
    TandemActionButton(
        stringResource(Res.string.accounts_cancel),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
    ) { payee.mode = "menu" }
}

/** Default category row and rename, merge and delete actions for the payee. */
@Composable
private fun ManagePayeeMenu(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    payees: List<Pair<String, String>>,
    selectedDefaultCategoryId: String?,
    selectedDefaultCategoryLabel: String,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    budgetActionFeedbackMessage(mobileSession)
    SurfaceCard {
        WhereUsedRow { payee.mode = "usage" }
    }
    SurfaceCard {
        ListRow(
            stringResource(Res.string.rules_default_category),
            selectedDefaultCategoryLabel,
            leading = RowLeading.Icon(ConceptIcons.category),
            onClick = {
                payee.defaultCategoryDraft = selectedDefaultCategoryId.orEmpty()
                mobileSession.feedback.clearBudgetActionMessage()
                payee.mode = DEFAULT_CATEGORY_ACTION
            },
        )
    }
    TandemActionButton(
        stringResource(Res.string.rules_rename),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Pencil,
        enabled = !state.readOnlyMode,
    ) {
        payee.nameDraft = selectedPayee.second
        mobileSession.feedback.clearBudgetActionMessage()
        payee.mode = RENAME_ACTION
    }
    TandemActionButton(
        stringResource(Res.string.rules_merge_into_another),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Merge,
        enabled = !state.readOnlyMode && payees.size > 1,
    ) {
        mobileSession.feedback.clearBudgetActionMessage()
        payee.mode = MERGE_ACTION
    }
    TandemActionButton(
        stringResource(Res.string.rules_delete),
        TandemActionButtonTone.DESTRUCTIVE,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = !state.readOnlyMode,
    ) {
        mobileSession.feedback.clearBudgetActionMessage()
        payee.mode = DELETE_ACTION
    }
}

/** Read-only counts for the payee, linking to its transactions and the rules that name it. */
@Composable
private fun PayeeUsageSection(
    payee: ManagePayeeState,
    selectedPayee: Pair<String, String>,
    state: AppState,
    navigation: AppNavigation,
    mobileSession: TandemMobileSession,
) {
    val (payeeId, name) = selectedPayee
    val filterLabel = uiText(Res.string.rules_payee_filter, name)
    WhereUsedBody(
        name,
        rememberRecordUsage(mobileSession, state.selectedBudgetId, UsageSubject.PAYEE, payeeId),
        UsageSubject.PAYEE,
        links =
            UsageLinks(
                transactions = {
                    payee.sheetVisible = false
                    openActivityFor(state, navigation, ActivitySearchField.PAYEE_IN, payeeId, filterLabel)
                },
                rules = {
                    payee.sheetVisible = false
                    openRulesUsing(state, navigation, listOf(payeeId), name)
                },
            ),
    )
    TandemActionButton(stringResource(Res.string.common_back), TandemActionButtonTone.NEUTRAL, modifier = Modifier.fillMaxWidth()) {
        payee.mode = "menu"
    }
}
