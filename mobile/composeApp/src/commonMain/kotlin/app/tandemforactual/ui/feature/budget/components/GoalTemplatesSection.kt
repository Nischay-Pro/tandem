@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyGoalTemplates
import app.tandemforactual.ui.core.session.budget.checkGoalTemplates
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.session.budget.previewGoalTemplates
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.ActionButtonRow
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.feature.budget.budgetTemplateReplacedCount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_applying
import app.tandemforactual.ui.generated.resources.budget_goal_templates_replace_message
import app.tandemforactual.ui.generated.resources.budget_goal_templates_source
import app.tandemforactual.ui.generated.resources.budget_keep_amounts
import app.tandemforactual.ui.generated.resources.budget_overwrite_amounts
import app.tandemforactual.ui.generated.resources.budget_replace_amounts_title
import app.tandemforactual.ui.generated.resources.budget_templates_fill_empty
import app.tandemforactual.ui.generated.resources.budget_templates_in_notes
import app.tandemforactual.ui.generated.resources.budget_templates_more_messages
import app.tandemforactual.ui.generated.resources.budget_templates_overwrite
import app.tandemforactual.ui.generated.resources.budget_templates_reading
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookPen
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private suspend fun loadGoalTemplatesPreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    skipped: Set<String>,
    password: String?,
    waitingNotes: Map<String, String>,
): GoalTemplatesPreview? {
    val edits = mobileSession.budgetEdits
    val previewing: suspend (Boolean) -> GoalTemplateOutcome? = { force ->
        edits.previewGoalTemplates(state.selectedBudgetId, state.selectedMonthId, force, null, skipped, password, waitingNotes)
    }
    val fill = previewing(false)
    val overwrite = previewing(true)
    return if (fill != null && overwrite != null) {
        GoalTemplatesPreview(fill, overwrite, edits.checkGoalTemplates(state.selectedBudgetId, password, waitingNotes))
    } else {
        null
    }
}

@Composable
internal fun GoalTemplatesSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    currentAssignments: List<Pair<String, Long>>,
    onApplied: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    var preview by remember(state.selectedBudgetId, state.selectedMonthId) { mutableStateOf<GoalTemplatesPreview?>(null) }
    var confirming by remember(state.selectedBudgetId, state.selectedMonthId) { mutableStateOf(false) }
    val skipped = mobileSession.planning.snoozedTargets(state.selectedMonthId)
    val waitingNotes = mobileSession.budgetQueue.noteOverridesFor(state.selectedBudgetId, BudgetReorderKind.SET_CATEGORY_NOTE)
    LaunchedEffect(state.selectedBudgetId, state.selectedMonthId, skipped, waitingNotes) {
        loadGoalTemplatesPreview(state, mobileSession, skipped, password, waitingNotes)?.let { preview = it }
    }
    val apply: (Boolean) -> Unit = { force ->
        val outcome = preview?.let { if (force) it.overwrite else it.fill }
        if (outcome != null) {
            scope.launch {
                val queued =
                    mobileSession.budgetEdits.applyGoalTemplates(
                        state.selectedBudgetId,
                        state.selectedMonthId,
                        force,
                        null,
                        skipped,
                        outcome,
                        password,
                    )
                confirming = false
                if (queued) onApplied()
            }
        }
    }
    GoalTemplatesCard(state, mobileSession, preview, onFill = { apply(false) }, onOverwrite = {
        val replaced =
            preview?.let {
                budgetTemplateReplacedCount(
                    it.overwrite.values.map { v ->
                        v.categoryId to v.budgeted
                    },
                    currentAssignments,
                )
            }
        if ((replaced ?: 0) > 0) confirming = true else apply(true)
    })
    val pending = preview
    if (confirming && pending != null) {
        ReplaceGoalAmountsDialog(
            state,
            mobileSession,
            pending,
            currentAssignments,
            onDismiss = { confirming = false },
            onConfirm = { apply(true) },
        )
    }
}

@Composable
private fun ReplaceGoalAmountsDialog(
    state: AppState,
    mobileSession: TandemMobileSession,
    pending: GoalTemplatesPreview,
    currentAssignments: List<Pair<String, Long>>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val replaced = budgetTemplateReplacedCount(pending.overwrite.values.map { it.categoryId to it.budgeted }, currentAssignments)
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.budget_replace_amounts_title, state.selectedMonth),
        message = pluralStringResource(Res.plurals.budget_goal_templates_replace_message, replaced, replaced),
        confirmLabel =
            stringResource(
                if (mobileSession.isPerformingBudgetAction) Res.string.budget_applying else Res.string.budget_overwrite_amounts,
            ),
        dismissLabel = stringResource(Res.string.budget_keep_amounts),
        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
        dismissEnabled = !mobileSession.isPerformingBudgetAction,
        onDismissRequest = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
private fun GoalTemplatesCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    preview: GoalTemplatesPreview?,
    onFill: () -> Unit,
    onOverwrite: () -> Unit,
) {
    SurfaceCard {
        Column(Modifier.fillMaxWidth().padding(TandemSpacing.small), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            ListRow(
                stringResource(Res.string.budget_templates_in_notes),
                subtitle = preview?.let(::goalTemplateSummary)?.resolve() ?: stringResource(Res.string.budget_templates_reading),
                leading = RowLeading.Icon(Lucide.NotebookPen),
            )
            preview?.let(::goalTemplateMessages)?.takeIf { it.isNotEmpty() }?.let { messages ->
                val more = messages.size - MAX_MESSAGES
                val moreLine = if (more > 0) "\n" + pluralStringResource(Res.plurals.budget_templates_more_messages, more, more) else ""
                InlineMessage(messages.take(MAX_MESSAGES).joinToString("\n") + moreLine, InlineMessageKind.WARNING)
            }
            InlineMessage(stringResource(Res.string.budget_goal_templates_source), InlineMessageKind.INFO)
            val ready =
                preview != null && preview.overwrite.errors.isEmpty() && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
            ActionButtonRow {
                TandemActionButton(
                    stringResource(Res.string.budget_templates_fill_empty),
                    TandemActionButtonTone.PRIMARY,
                    icon = Lucide.Sparkles,
                    enabled = ready && preview.fill.applied > 0,
                ) { onFill() }
                TandemActionButton(
                    stringResource(Res.string.budget_templates_overwrite),
                    TandemActionButtonTone.NEUTRAL,
                    icon = Lucide.RefreshCw,
                    enabled = ready && preview.overwrite.applied > 0,
                ) { onOverwrite() }
            }
        }
    }
}

private const val MAX_MESSAGES = 4
