@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.GoalTemplateStatus
import app.tandemforactual.data.actual.goalTemplatesFromNote
import app.tandemforactual.data.actual.noteWithoutTemplateLine
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyGoalTemplates
import app.tandemforactual.ui.core.session.budget.goalTemplateStatus
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.session.budget.previewGoalTemplates
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.noteWithPendingEdit
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.describeGoalTemplate
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add
import app.tandemforactual.ui.generated.resources.budget_apply_to_month
import app.tandemforactual.ui.generated.resources.budget_category_templates_none
import app.tandemforactual.ui.generated.resources.budget_remove_template
import app.tandemforactual.ui.generated.resources.budget_template_goal
import app.tandemforactual.ui.generated.resources.budget_template_on_track
import app.tandemforactual.ui.generated.resources.budget_template_this_month
import app.tandemforactual.ui.generated.resources.budget_template_underfunded
import app.tandemforactual.ui.generated.resources.budget_templates
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wand
import com.composables.icons.lucide.X
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Whether the category has what its templates ask for this month, in words. */
internal fun goalTemplateStatusText(
    status: GoalTemplateStatus,
    budgeted: Long,
    balance: Long,
    money: (Long) -> String,
): Pair<Boolean, UiText>? {
    if (status.problems.isNotEmpty()) return false to status.problems.joinToString("\n").asUiText()
    val shortfall = status.shortfall(budgeted, balance) ?: return null
    val goal = money(status.goal ?: 0)
    val target = if (status.longGoal) uiText(Res.string.budget_template_goal, goal) else uiText(Res.string.budget_template_this_month, goal)
    return if (shortfall == 0L) {
        true to uiText(Res.string.budget_template_on_track, target)
    } else {
        false to uiText(Res.string.budget_template_underfunded, money(shortfall), target)
    }
}

/** The category's `#template` and `#goal` lines, its standing against them, and ways to add, remove and apply them. */
@Composable
internal fun CategoryTemplatesSection(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    scope: CoroutineScope,
) {
    val note =
        noteWithPendingEdit(
            mobileSession.budgetQueue.noteOverridesFor(state.selectedBudgetId, BudgetReorderKind.SET_CATEGORY_NOTE),
            mobileSession.categoryRecords.firstOrNull { it.recordId == category.id },
            category.id,
        )
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    var status by remember(state.selectedBudgetId, category.id) { mutableStateOf<GoalTemplateStatus?>(null) }
    var adding by rememberSaveable(state.selectedBudgetId, category.id) { mutableStateOf(false) }
    LaunchedEffect(state.selectedBudgetId, state.selectedMonthId, category.id, note, category.assignedMinor) {
        status = mobileSession.budgetEdits.goalTemplateStatus(state.selectedBudgetId, state.selectedMonthId, category.id, password)
    }
    val canEdit = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    SectionCard(
        stringResource(Res.string.budget_templates),
        action = if (canEdit) stringResource(Res.string.budget_add) else null,
        onClick = if (canEdit) ({ adding = true }) else null,
    ) {
        SectionCardBody { TemplatesBody(state, mobileSession, category, status, note, canEdit, scope) }
    }
    GoalTemplateEditorSheet(adding, state, mobileSession, category, note, scope) { adding = false }
}

@Composable
private fun TemplatesBody(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    status: GoalTemplateStatus?,
    note: String,
    canEdit: Boolean,
    scope: CoroutineScope,
) {
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val money: (Double) -> String = { state.maskedCurrency((it * HUNDREDTHS_PER_UNIT).roundToLong()) }
    val templates = remember(note) { goalTemplatesFromNote(note) }
    if (templates.isEmpty()) {
        InlineMessage(stringResource(Res.string.budget_category_templates_none), InlineMessageKind.INFO)
    } else {
        val snoozed = mobileSession.planning.snoozedTargets(state.selectedMonthId)
        val isSnoozed = category.id in snoozed
        if (isSnoozed) TargetSnoozedNotice()
        status
            ?.takeIf { !isSnoozed || it.problems.isNotEmpty() }
            ?.let { goalTemplateStatusText(it, category.assignedMinor, category.balanceMinor, state::maskedCurrency) }
            ?.let { (good, text) -> StatusRow(good, text.resolve()) }
        templates.forEachIndexed { index, template ->
            TemplateRow(describeGoalTemplate(template, money).resolve(), canEdit) {
                scope.launch {
                    mobileSession.budgetEdits.setBudgetCategoryNote(
                        state.selectedBudgetId,
                        category.id,
                        noteWithoutTemplateLine(note, index),
                        password,
                    )
                }
            }
        }
        TandemActionButton(
            stringResource(Res.string.budget_apply_to_month, state.selectedMonth),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.Wand,
            enabled = canEdit && !isSnoozed && status?.problems?.isEmpty() == true,
        ) {
            scope.launch {
                val ids = listOf(category.id)
                val edits = mobileSession.budgetEdits
                val month = state.selectedMonthId
                val preview = edits.previewGoalTemplates(state.selectedBudgetId, month, true, ids, snoozed, password)
                if (preview != null &&
                    preview.errors.isEmpty()
                ) {
                    edits.applyGoalTemplates(state.selectedBudgetId, month, true, ids, snoozed, preview, password)
                }
            }
        }
        if (canEdit) TargetSnoozeButton(state, mobileSession, category, isSnoozed, scope)
    }
}

@Composable
private fun StatusRow(
    good: Boolean,
    text: String,
) {
    val tint = if (good) tandemPalette.positive else tandemPalette.warning
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Icon(
            if (good) Lucide.CircleCheck else Lucide.TriangleAlert,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(TandemIconSize.medium),
        )
        Text(text, color = tandemPalette.text, fontSize = TandemTypography.body)
    }
}

@Composable
private fun TemplateRow(
    text: String,
    canEdit: Boolean,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), color = tandemPalette.text, fontSize = TandemTypography.body)
        if (canEdit) {
            TandemIconButton(
                Lucide.X,
                stringResource(Res.string.budget_remove_template, text),
                sizeDp = 40,
                iconSizeDp = 16,
                tint = tandemPalette.muted,
            ) { onRemove() }
        }
    }
}
