@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.MAX_BUDGET_TEMPLATE_ASSIGNMENTS
import app.tandemforactual.ui.core.MAX_BUDGET_TEMPLATE_NAME_LENGTH
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyBudgetTemplate
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategoryGroupSummary
import app.tandemforactual.ui.core.state.categoryCountLabel
import app.tandemforactual.ui.core.state.rememberBudgetChoice
import app.tandemforactual.ui.core.state.rememberBudgetText
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.BudgetTemplate
import app.tandemforactual.ui.feature.budget.budgetTemplateReplacedCount
import app.tandemforactual.ui.feature.budget.decodeBudgetTemplates
import app.tandemforactual.ui.feature.budget.encodeBudgetTemplates
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_apply
import app.tandemforactual.ui.generated.resources.budget_applying
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_delete
import app.tandemforactual.ui.generated.resources.budget_delete_named
import app.tandemforactual.ui.generated.resources.budget_delete_template
import app.tandemforactual.ui.generated.resources.budget_keep_amounts
import app.tandemforactual.ui.generated.resources.budget_plan_templates
import app.tandemforactual.ui.generated.resources.budget_replace_amounts
import app.tandemforactual.ui.generated.resources.budget_replace_amounts_title
import app.tandemforactual.ui.generated.resources.budget_save_month_plan
import app.tandemforactual.ui.generated.resources.budget_template_name
import app.tandemforactual.ui.generated.resources.budget_template_name_placeholder
import app.tandemforactual.ui.generated.resources.budget_templates_none
import app.tandemforactual.ui.generated.resources.budget_templates_replace_message
import app.tandemforactual.ui.generated.resources.budget_templates_too_many
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotepadText
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Sheet for saving this month's plan as a template and applying saved templates. */
@Composable
internal fun BudgetTemplatesSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    groups: List<LiveCategoryGroupSummary>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentBudgetTemplates = rememberCurrentBudgetTemplates(state)
    val currentTemplateAssignments = rememberTemplateAssignments(groups)
    val budgetId = state.selectedBudgetId
    var confirmingName by rememberBudgetChoice(budgetId, "template-confirm", state.selectedMonthId)
    var deletingName by rememberBudgetChoice(budgetId, "template-delete")
    ClosedWhenSubmitted(state, mobileSession, "budget-templates", onDismiss)
    val applyTemplate: (BudgetTemplate) -> Unit = { template ->
        scope.launch {
            val applied = state.submitting("budget-templates") { mobileSession.applyTemplate(state, template) }
            confirmingName = null
            if (applied) onDismiss()
        }
    }
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onDismiss() },
        onDismissed = {},
    ) {
        BudgetTemplatesSheetCard(
            state = state,
            mobileSession = mobileSession,
            currentBudgetTemplates = currentBudgetTemplates,
            currentTemplateAssignments = currentTemplateAssignments,
            onDismiss = onDismiss,
            onApply = { template ->
                if (budgetTemplateReplacedCount(template.assignments, currentTemplateAssignments) > 0) {
                    confirmingName = template.name
                } else {
                    applyTemplate(template)
                }
            },
            onDelete = { deletingName = it.name },
        )
    }
    currentBudgetTemplates.firstOrNull { it.name == confirmingName }?.takeIf { visible }?.let { template ->
        ReplaceAmountsDialog(
            template,
            budgetTemplateReplacedCount(template.assignments, currentTemplateAssignments),
            state,
            mobileSession,
            onDismiss = { confirmingName = null },
            onConfirm = { applyTemplate(template) },
        )
    }
    currentBudgetTemplates.firstOrNull { it.name == deletingName }?.takeIf { visible }?.let { template ->
        DeleteTemplateDialog(
            template = template,
            state = state,
            mobileSession = mobileSession,
            onDismiss = { deletingName = null },
        )
    }
}

@Composable
private fun rememberCurrentBudgetTemplates(state: AppState): List<BudgetTemplate> =
    remember(state.budgetTemplatesJson, state.selectedBudgetId) {
        decodeBudgetTemplates(state.budgetTemplatesJson).filter { it.budgetId == state.selectedBudgetId }
    }

@Composable
private fun rememberTemplateAssignments(groups: List<LiveCategoryGroupSummary>): List<Pair<String, Long>> =
    remember(groups) {
        groups.flatMap { group -> group.categories }.map { it.id to it.assignedMinor }
    }

@Composable
private fun BudgetTemplatesSheetCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    currentBudgetTemplates: List<BudgetTemplate>,
    currentTemplateAssignments: List<Pair<String, Long>>,
    onDismiss: () -> Unit,
    onApply: (BudgetTemplate) -> Unit,
    onDelete: (BudgetTemplate) -> Unit,
) {
    SheetCard(
        modifier = Modifier.heightIn(max = 680.dp),
        header = {
            TandemModalHeader(
                title = stringResource(Res.string.budget_plan_templates),
                onClose = onDismiss,
                enabled = !mobileSession.isPerformingBudgetAction,
            )
        },
    ) {
        GoalTemplatesSection(state, mobileSession, currentTemplateAssignments, onApplied = onDismiss)
        SaveTemplateSection(state, mobileSession, currentTemplateAssignments)
        if (currentTemplateAssignments.size > MAX_BUDGET_TEMPLATE_ASSIGNMENTS) {
            InlineMessage(stringResource(Res.string.budget_templates_too_many), InlineMessageKind.INFO)
        }
        budgetActionFeedbackMessage(mobileSession)
        if (currentBudgetTemplates.isEmpty()) {
            Text(stringResource(Res.string.budget_templates_none), color = tandemPalette.muted, fontSize = TandemTypography.body)
        } else {
            currentBudgetTemplates.forEach { template ->
                BudgetTemplateCard(
                    template = template,
                    state = state,
                    mobileSession = mobileSession,
                    onApply = { onApply(template) },
                    onDelete = { onDelete(template) },
                )
            }
        }
    }
}

@Composable
private fun DeleteTemplateDialog(
    template: BudgetTemplate,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_delete_named, template.name),
        message = categoryCountLabel(template.assignments.size).resolve(),
        confirmLabel = stringResource(Res.string.budget_delete),
        dismissLabel = stringResource(Res.string.budget_cancel),
        enabled = !mobileSession.isPerformingBudgetAction,
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onDismiss() },
        onConfirm = {
            state.budgetTemplatesJson =
                encodeBudgetTemplates(
                    decodeBudgetTemplates(state.budgetTemplatesJson) - template,
                )
            onDismiss()
        },
    )
}

@Composable
private fun ReplaceAmountsDialog(
    template: BudgetTemplate,
    replacedCount: Int,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_replace_amounts_title, state.selectedMonth),
        message = pluralStringResource(Res.plurals.budget_templates_replace_message, replacedCount, replacedCount, template.name),
        confirmLabel =
            stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_applying else Res.string.budget_replace_amounts),
        dismissLabel = stringResource(Res.string.budget_keep_amounts),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onDismiss() },
        onConfirm = onConfirm,
    )
}

@Composable
private fun BudgetTemplateCard(
    template: BudgetTemplate,
    state: AppState,
    mobileSession: TandemMobileSession,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    SurfaceCard {
        Column(Modifier.fillMaxWidth().padding(TandemSpacing.small)) {
            ListRow(
                template.name,
                subtitle = categoryCountLabel(template.assignments.size).resolve(),
                leading = RowLeading.Icon(Lucide.NotepadText),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TandemActionButton(
                    stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_applying else Res.string.budget_apply),
                    TandemActionButtonTone.PRIMARY,
                    modifier = Modifier.weight(1f),
                    icon = Lucide.Check,
                    enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                    loading = mobileSession.isPerformingBudgetAction,
                ) { onApply() }
                TandemIconButton(
                    Lucide.Trash2,
                    stringResource(Res.string.budget_delete_template, template.name),
                    sizeDp = 48,
                    iconSizeDp = 20,
                    tint = tandemPalette.negative,
                    containerColor = tandemPalette.raised,
                    enabled = !mobileSession.isPerformingBudgetAction,
                    onClick = onDelete,
                )
            }
        }
    }
}

@Composable
private fun SaveTemplateSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    currentTemplateAssignments: List<Pair<String, Long>>,
) {
    var budgetTemplateNameDraft by rememberBudgetText(state.selectedBudgetId, "template-name")
    val canSaveCurrentTemplate =
        currentTemplateAssignments.isNotEmpty() && currentTemplateAssignments.size <= MAX_BUDGET_TEMPLATE_ASSIGNMENTS
    TextFieldCard(
        stringResource(Res.string.budget_template_name),
        budgetTemplateNameDraft,
        { budgetTemplateNameDraft = it.take(MAX_BUDGET_TEMPLATE_NAME_LENGTH) },
        TextFieldOptions(placeholder = stringResource(Res.string.budget_template_name_placeholder)),
    )
    TandemActionButton(
        stringResource(Res.string.budget_save_month_plan, state.selectedMonth),
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.Check,
        enabled =
            budgetTemplateNameDraft.isNotBlank() &&
                canSaveCurrentTemplate &&
                !mobileSession.isPerformingBudgetAction,
    ) {
        val saved =
            decodeBudgetTemplates(state.budgetTemplatesJson)
                .filterNot { it.budgetId == state.selectedBudgetId && it.name.equals(budgetTemplateNameDraft.trim(), true) }
        state.budgetTemplatesJson =
            encodeBudgetTemplates(
                saved + BudgetTemplate(state.selectedBudgetId, budgetTemplateNameDraft.trim(), currentTemplateAssignments),
            )
        budgetTemplateNameDraft = ""
    }
}

private suspend fun TandemMobileSession.applyTemplate(
    state: AppState,
    template: BudgetTemplate,
) = budgetEdits.applyBudgetTemplate(
    state.selectedBudgetId,
    state.selectedMonthId,
    template.assignments,
    state.encryptedPassword.takeIf { it.isNotBlank() },
)
