@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.GoalTemplateOutcome
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyGoalTemplates
import app.tandemforactual.ui.core.session.budget.checkGoalTemplates
import app.tandemforactual.ui.core.session.budget.previewGoalTemplates
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.budgetTemplateReplacedCount
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_applying
import app.tandemforactual.ui.generated.resources.budget_goal_templates_replace_message
import app.tandemforactual.ui.generated.resources.budget_goal_templates_source
import app.tandemforactual.ui.generated.resources.budget_keep_amounts
import app.tandemforactual.ui.generated.resources.budget_overwrite_amounts
import app.tandemforactual.ui.generated.resources.budget_replace_amounts_title
import app.tandemforactual.ui.generated.resources.budget_templates_all_filled
import app.tandemforactual.ui.generated.resources.budget_templates_fill_empty
import app.tandemforactual.ui.generated.resources.budget_templates_fix_notes
import app.tandemforactual.ui.generated.resources.budget_templates_in_notes
import app.tandemforactual.ui.generated.resources.budget_templates_more_messages
import app.tandemforactual.ui.generated.resources.budget_templates_none_in_notes
import app.tandemforactual.ui.generated.resources.budget_templates_overwrite
import app.tandemforactual.ui.generated.resources.budget_templates_reading
import app.tandemforactual.ui.generated.resources.budget_templates_still_empty
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookPen
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The `#template` lines in category notes, applied the way Actual's "Apply budget templates" applies them. */
internal data class GoalTemplatesPreview(
    val fill: GoalTemplateOutcome,
    val overwrite: GoalTemplateOutcome,
    val problems: List<String>,
)

/** Problems first: a run that can't apply explains why, then lines Actual's check would flag, then targets it skips. */
internal fun goalTemplateMessages(preview: GoalTemplatesPreview): List<String> =
    (preview.overwrite.errors + preview.problems + preview.overwrite.warnings).distinct()

internal fun goalTemplateSummary(preview: GoalTemplatesPreview): UiText {
    val applied = preview.overwrite.applied
    return when {
        preview.overwrite.errors.isNotEmpty() -> uiText(Res.string.budget_templates_fix_notes)
        applied == 0 -> uiText(Res.string.budget_templates_none_in_notes)
        preview.fill.applied == 0 -> pluralUiText(Res.plurals.budget_templates_all_filled, applied, applied)
        else -> pluralUiText(Res.plurals.budget_templates_still_empty, applied, applied, preview.fill.applied)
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
    LaunchedEffect(state.selectedBudgetId, state.selectedMonthId, skipped) {
        val edits = mobileSession.budgetEdits
        val fill = edits.previewGoalTemplates(state.selectedBudgetId, state.selectedMonthId, false, null, skipped, password)
        val overwrite = edits.previewGoalTemplates(state.selectedBudgetId, state.selectedMonthId, true, null, skipped, password)
        if (fill != null && overwrite != null) {
            preview = GoalTemplatesPreview(fill, overwrite, edits.checkGoalTemplates(state.selectedBudgetId, password))
        }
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
            onDismissRequest = { confirming = false },
            onConfirm = { apply(true) },
        )
    }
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
            Text(
                stringResource(Res.string.budget_goal_templates_source),
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
            val ready =
                preview != null && preview.overwrite.errors.isEmpty() && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TandemActionButton(
                    stringResource(Res.string.budget_templates_fill_empty),
                    TandemActionButtonTone.PRIMARY,
                    modifier = Modifier.weight(1f),
                    icon = Lucide.Sparkles,
                    enabled = ready && preview.fill.applied > 0,
                ) { onFill() }
                TandemActionButton(
                    stringResource(Res.string.budget_templates_overwrite),
                    TandemActionButtonTone.NEUTRAL,
                    modifier = Modifier.weight(1f),
                    icon = Lucide.RefreshCw,
                    enabled = ready && preview.overwrite.applied > 0,
                ) { onOverwrite() }
            }
        }
    }
}

private const val MAX_MESSAGES = 4
