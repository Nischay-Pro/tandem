@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.GoalTemplate
import app.tandemforactual.data.actual.GoalTemplateStatus
import app.tandemforactual.data.actual.goalTemplatesFromNote
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.goalTemplateStatus
import app.tandemforactual.ui.core.session.budget.noteOverridesFor
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.noteWithPendingEdit
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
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
import app.tandemforactual.ui.generated.resources.budget_templates_set_in_actual
import app.tandemforactual.ui.generated.resources.budget_templates_unreadable
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Wand
import com.composables.icons.lucide.X
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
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

/**
 * The templates a category's section lists, whether Tandem can add or remove them, and what to say about them. Only
 * templates kept in the category's note can change here, and only once that's known to be where Actual reads them.
 */
internal class ShownTemplates(
    val templates: List<GoalTemplate>,
    val editable: Boolean,
    val message: StringResource?,
)

/** What to list for a category whose note is [note], from its [status], which is null until [checked] and if it can't be read. */
internal fun shownTemplates(
    note: String,
    status: GoalTemplateStatus?,
    checked: Boolean,
): ShownTemplates {
    if (status?.setInActual == true) return ShownTemplates(status.templates, false, Res.string.budget_templates_set_in_actual)
    val templates = goalTemplatesFromNote(note)
    val message =
        when {
            status != null -> Res.string.budget_category_templates_none.takeIf { templates.isEmpty() }
            checked -> Res.string.budget_templates_unreadable
            else -> null
        }
    return ShownTemplates(templates, status != null, message)
}

/** The category's templates, its standing against them, and ways to add, remove and apply them. */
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
    var checked by remember(state.selectedBudgetId, category.id) { mutableStateOf(false) }
    var adding by rememberSaveable(state.selectedBudgetId, category.id) { mutableStateOf(false) }
    val synced = mobileSession.lastSyncSummary
    LaunchedEffect(state.selectedBudgetId, state.selectedMonthId, category.id, note, category.assignedMinor, synced) {
        status = mobileSession.budgetEdits.goalTemplateStatus(state.selectedBudgetId, state.selectedMonthId, category.id, password)
        checked = true
    }
    val shown = remember(note, status, checked) { shownTemplates(note, status, checked) }
    val canEdit = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    val canAdd = canEdit && shown.editable
    SectionCard(
        stringResource(Res.string.budget_templates),
        action = if (canAdd) stringResource(Res.string.budget_add) else null,
        onClick = if (canAdd) ({ adding = true }) else null,
    ) {
        // Not before the answer: what it adds above the buttons would move them from under a finger.
        if (checked) TemplatesBody(state, mobileSession, category, status, note, shown, scope)
    }
    GoalTemplateEditorSheet(adding && shown.editable, state, mobileSession, category, note, scope) { adding = false }
}

@Composable
private fun TemplatesBody(
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    status: GoalTemplateStatus?,
    note: String,
    shown: ShownTemplates,
    scope: CoroutineScope,
) {
    val canEdit = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction
    shown.message?.let { SectionCardBody { InlineMessage(stringResource(it), InlineMessageKind.INFO) } }
    if (shown.templates.isEmpty()) return
    val snoozed = mobileSession.planning.snoozedTargets(state.selectedMonthId)
    val isSnoozed = category.id in snoozed
    val target = BudgetMonthTarget(state.selectedBudgetId, state.selectedMonthId, state.encryptedPassword.takeIf { it.isNotBlank() })
    status
        ?.takeIf { !isSnoozed || it.problems.isNotEmpty() }
        ?.let { goalTemplateStatusText(it, category.assignedMinor, category.balanceMinor, state::maskedCurrency) }
        ?.let { (good, text) ->
            StatusRow(good, text.resolve())
            DividerLine()
        }
    TemplateRows(state, shown.templates, canEdit && shown.editable) { index, description ->
        scope.launch { mobileSession.removeGoalTemplateWithUndo(target, category.id, note, index, description) }
    }
    SectionCardBody {
        if (isSnoozed) TargetSnoozedNotice()
        TandemActionButton(
            stringResource(Res.string.budget_apply_to_month, state.selectedMonth),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.Wand,
            enabled = canEdit && !isSnoozed && status?.problems?.isEmpty() == true,
        ) {
            val money = if (state.privacyModeEnabled) null else state::formatCurrency
            scope.launch { mobileSession.applyCategoryTemplates(target, category, snoozed, money) }
        }
        if (canEdit) TargetSnoozeButton(state, mobileSession, category, isSnoozed, scope)
    }
}

@Composable
private fun StatusRow(
    good: Boolean,
    text: String,
) {
    val icon = if (good) Lucide.CircleCheck else Lucide.TriangleAlert
    ListRow(
        text,
        leading = RowLeading.Icon(icon, if (good) tandemPalette.positive else tandemPalette.warning),
        options = ListRowOptions(titleHasAmounts = true),
    )
}

@Composable
private fun TemplateRows(
    state: AppState,
    templates: List<GoalTemplate>,
    canEdit: Boolean,
    onRemove: (index: Int, description: String) -> Unit,
) {
    val money: (Double) -> String = { state.maskedCurrency((it * HUNDREDTHS_PER_UNIT).roundToLong()) }
    templates.forEachIndexed { index, template ->
        if (index > 0) DividerLine()
        val text = describeGoalTemplate(template, money).resolve()
        ListRow(
            text,
            leading = RowLeading.Icon(Lucide.Repeat),
            options = ListRowOptions(titleHasAmounts = true),
            trailingContent =
                if (canEdit) {
                    {
                        TandemIconButton(
                            Lucide.X,
                            stringResource(Res.string.budget_remove_template, text),
                            sizeDp = 40,
                            iconSizeDp = 16,
                            tint = tandemPalette.muted,
                        ) { onRemove(index, text) }
                    }
                } else {
                    null
                },
        )
    }
}
