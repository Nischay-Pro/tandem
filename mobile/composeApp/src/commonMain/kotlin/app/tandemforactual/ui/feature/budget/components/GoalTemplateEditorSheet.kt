@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.noteWithTemplateLine
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HALF_YEAR_MONTHS
import app.tandemforactual.ui.core.IS_INCOME_COLUMN
import app.tandemforactual.ui.core.MAX_BULK_ADJUST_PERCENT
import app.tandemforactual.ui.core.MAX_TEMPLATE_NUMBER_DIGITS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.QUARTER_MONTHS
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.session.BudgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.GoalTemplateDraft
import app.tandemforactual.ui.feature.budget.GoalTemplateDraftSaver
import app.tandemforactual.ui.feature.budget.GoalTemplateKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_add
import app.tandemforactual.ui.generated.resources.budget_add_template
import app.tandemforactual.ui.generated.resources.budget_adds_to_note
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_fill_fields_preview
import app.tandemforactual.ui.generated.resources.budget_no_named_schedules
import app.tandemforactual.ui.generated.resources.budget_template_adjust_optional
import app.tandemforactual.ui.generated.resources.budget_template_adjust_placeholder
import app.tandemforactual.ui.generated.resources.budget_template_all_income
import app.tandemforactual.ui.generated.resources.budget_template_available_funds
import app.tandemforactual.ui.generated.resources.budget_template_balance_to_reach
import app.tandemforactual.ui.generated.resources.budget_template_by_month
import app.tandemforactual.ui.generated.resources.budget_template_choose_date
import app.tandemforactual.ui.generated.resources.budget_template_each_month
import app.tandemforactual.ui.generated.resources.budget_template_full_when_due
import app.tandemforactual.ui.generated.resources.budget_template_keep_extra
import app.tandemforactual.ui.generated.resources.budget_template_last_month_income
import app.tandemforactual.ui.generated.resources.budget_template_months
import app.tandemforactual.ui.generated.resources.budget_template_no_limit
import app.tandemforactual.ui.generated.resources.budget_template_percent
import app.tandemforactual.ui.generated.resources.budget_template_period_day
import app.tandemforactual.ui.generated.resources.budget_template_period_month
import app.tandemforactual.ui.generated.resources.budget_template_period_week
import app.tandemforactual.ui.generated.resources.budget_template_priority_optional
import app.tandemforactual.ui.generated.resources.budget_template_priority_placeholder
import app.tandemforactual.ui.generated.resources.budget_template_repeat_yearly
import app.tandemforactual.ui.generated.resources.budget_template_target
import app.tandemforactual.ui.generated.resources.budget_template_up_to
import app.tandemforactual.ui.generated.resources.budget_template_up_to_optional
import app.tandemforactual.ui.generated.resources.budget_template_weeks_start
import app.tandemforactual.ui.generated.resources.budget_template_weight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Builds one template from plain fields and adds its line to the category's note, in Actual's own syntax. */
@Composable
internal fun GoalTemplateEditorSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    note: String,
    scope: CoroutineScope,
    onClose: () -> Unit,
) {
    ProvideNumberKeypad(mobileSession.budgetDisplaySettings.numberSeparators()) {
        GoalTemplateEditorContent(visible, state, mobileSession, category, note, scope, onClose)
    }
}

@Composable
private fun GoalTemplateEditorContent(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    category: LiveCategorySummary,
    note: String,
    scope: CoroutineScope,
    onClose: () -> Unit,
) {
    val keypad = currentNumberKeypad()
    var draft by rememberSaveable(category.id, saver = GoalTemplateDraftSaver.forBudget(state.selectedBudgetId)) {
        mutableStateOf(GoalTemplateDraft())
    }
    val line = draft.line()
    val busy = mobileSession.isPerformingBudgetAction
    val closeAndReset = {
        draft = GoalTemplateDraft()
        onClose()
    }
    ClosedWhenSubmitted(state, mobileSession, "goal-template", closeAndReset)
    val close = rememberDiscardChangesGuard(draft != GoalTemplateDraft(), closeAndReset)
    TandemTaskSheet(visible = visible, onDismissRequest = { if (!busy) close() }, onDismissed = {}) {
        SheetCard(
            modifier = Modifier.heightIn(max = 720.dp),
            maxWidth = 560.dp,
            header = { BudgetSheetTitle(stringResource(Res.string.budget_add_template), mobileSession, close) },
            actions = {
                NumberKeypadSlot()
                SheetActions(
                    label = stringResource(Res.string.budget_add),
                    onClick = {
                        if (!keypad.commit()) return@SheetActions
                        val added = draft.line() ?: return@SheetActions
                        scope.launch {
                            val saved =
                                state.submitting("goal-template") {
                                    mobileSession.budgetEdits.setBudgetCategoryNote(
                                        state.selectedBudgetId,
                                        category.id,
                                        noteWithTemplateLine(note, added),
                                        state.encryptedPassword.takeIf { it.isNotBlank() },
                                    )
                                }
                            if (saved) closeAndReset()
                        }
                    },
                    enabled = (line != null || keypad.sumWaiting) && !state.readOnlyMode && !busy,
                    icon = Lucide.Check,
                    secondary = SheetSecondary(stringResource(Res.string.budget_cancel), { close() }, !busy),
                )
            },
        ) {
            Text(maskedName(category.name), color = tandemPalette.muted, fontSize = TandemTypography.caption)
            PillGrid(
                GoalTemplateKind.entries.map { it to stringResource(it.label) },
                draft.kind,
                { draft = draft.copy(kind = it) },
                columns = 2,
            )
            GoalTemplateFields(draft, mobileSession) { draft = it }
            TemplateLinePreview(line)
            BudgetActionFeedbackMessage(mobileSession)
        }
    }
}

@Composable
private fun GoalTemplateFields(
    draft: GoalTemplateDraft,
    mobileSession: TandemMobileSession,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    val settings = mobileSession.budgetDisplaySettings
    when (draft.kind) {
        GoalTemplateKind.FIXED -> {
            TemplateMoneyField(
                "template.monthly",
                Res.string.budget_template_each_month,
                draft.amount,
                settings,
            ) { onChange(draft.copy(amount = it)) }
            TemplateMoneyField(
                "template.cap",
                Res.string.budget_template_up_to_optional,
                draft.cap,
                settings,
                Res.string.budget_template_no_limit,
            ) {
                onChange(draft.copy(cap = it))
            }
        }

        GoalTemplateKind.BY_DATE -> {
            ByDateFields(draft, settings, onChange)
        }

        GoalTemplateKind.PERCENT -> {
            PercentFields(draft, mobileSession, onChange)
        }

        GoalTemplateKind.AVERAGE -> {
            AverageFields(draft, onChange)
        }

        GoalTemplateKind.SCHEDULE -> {
            ScheduleFields(draft, mobileSession, onChange)
        }

        GoalTemplateKind.CAP -> {
            CapFields(draft, settings, onChange)
        }

        GoalTemplateKind.REMAINDER -> {
            TemplateWholeField(
                "template.weight",
                Res.string.budget_template_weight,
                draft.weight,
                "1",
            ) { onChange(draft.copy(weight = it)) }
        }

        GoalTemplateKind.GOAL -> {
            TemplateMoneyField("template.goal", Res.string.budget_template_balance_to_reach, draft.amount, settings) {
                onChange(draft.copy(amount = it))
            }
        }
    }
    if (draft.kind != GoalTemplateKind.REMAINDER && draft.kind != GoalTemplateKind.GOAL) {
        TemplateWholeField("template.priority", Res.string.budget_template_priority_optional, draft.priority, "") {
            onChange(draft.copy(priority = it))
        }
        val priorityHint = stringResource(Res.string.budget_template_priority_placeholder)
        Text(priorityHint, color = tandemPalette.muted, fontSize = TandemTypography.caption)
    }
}

@Composable
private fun TemplateMoneyField(
    id: String,
    label: StringResource,
    value: String,
    settings: BudgetDisplaySettings?,
    placeholder: StringResource? = null,
    onChange: (String) -> Unit,
) {
    FormNumberField(
        id,
        stringResource(label),
        budgetMoneySpec(settings),
        value.ifEmpty { null },
        { onChange(it.orEmpty()) },
        placeholder = placeholder?.let { stringResource(it) }.orEmpty(),
    )
}

@Composable
private fun TemplateWholeField(
    id: String,
    label: StringResource,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
) {
    FormNumberField(
        id,
        stringResource(label),
        wholeSpec(MAX_TEMPLATE_NUMBER_DIGITS),
        value.ifEmpty { null },
        { onChange(it.orEmpty()) },
        placeholder = placeholder,
    )
}

@Composable
private fun AverageFields(
    draft: GoalTemplateDraft,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    PillGrid(
        listOf(QUARTER_MONTHS, HALF_YEAR_MONTHS, MONTHS_PER_YEAR).map {
            it to pluralStringResource(Res.plurals.budget_template_months, it, it)
        },
        draft.months,
        { onChange(draft.copy(months = it)) },
        columns = 3,
    )
    FormNumberField(
        "template.adjust",
        stringResource(Res.string.budget_template_adjust_optional),
        percentSpec(MAX_BULK_ADJUST_PERCENT, negative = true),
        draft.adjustPercent.ifEmpty { null },
        { onChange(draft.copy(adjustPercent = it.orEmpty())) },
        placeholder = stringResource(Res.string.budget_template_adjust_placeholder),
    )
}

@Composable
private fun ScheduleFields(
    draft: GoalTemplateDraft,
    mobileSession: TandemMobileSession,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    val names =
        mobileSession.scheduleRecords
            .mapNotNull { it.recordName() }
            .distinct()
            .sorted()
    if (names.isEmpty()) {
        Text(stringResource(Res.string.budget_no_named_schedules), color = tandemPalette.muted, fontSize = TandemTypography.body)
    }
    if (names.isNotEmpty()) PillGrid(names.map { it to it }, draft.schedule, { onChange(draft.copy(schedule = it)) }, columns = 2)
    ToggleRow(stringResource(Res.string.budget_template_full_when_due), checked = draft.full) { onChange(draft.copy(full = it)) }
}

@Composable
private fun ByDateFields(
    draft: GoalTemplateDraft,
    settings: BudgetDisplaySettings?,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    TemplateMoneyField("template.target", Res.string.budget_template_target, draft.amount, settings) { onChange(draft.copy(amount = it)) }
    TextFieldCard(
        stringResource(Res.string.budget_template_by_month),
        draft.month,
        { onChange(draft.copy(month = it.take(MONTH_LENGTH))) },
        TextFieldOptions(placeholder = "2027-06", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)),
    )
    ToggleRow(
        stringResource(Res.string.budget_template_repeat_yearly),
        checked = draft.repeatYearly,
    ) { onChange(draft.copy(repeatYearly = it)) }
}

@Composable
private fun PercentFields(
    draft: GoalTemplateDraft,
    mobileSession: TandemMobileSession,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    val incomes =
        mobileSession.categoryRecords
            .filter { (it.recordBody()?.get(IS_INCOME_COLUMN) as? JsonPrimitive)?.booleanOrNull == true }
            .mapNotNull { it.recordName() }
    FormNumberField(
        "template.percent",
        stringResource(Res.string.budget_template_percent),
        percentSpec(),
        draft.percent.ifEmpty { null },
        { onChange(draft.copy(percent = it.orEmpty())) },
        placeholder = "10",
    )
    val sources =
        listOf("all income" to stringResource(Res.string.budget_template_all_income)) + incomes.map { it to it } +
            listOf("available funds" to stringResource(Res.string.budget_template_available_funds))
    PillGrid(sources, draft.source, { onChange(draft.copy(source = it)) }, columns = 2)
    ToggleRow(
        stringResource(Res.string.budget_template_last_month_income),
        checked = draft.previous,
    ) { onChange(draft.copy(previous = it)) }
}

@Composable
private fun CapFields(
    draft: GoalTemplateDraft,
    settings: BudgetDisplaySettings?,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    TemplateMoneyField("template.upTo", Res.string.budget_template_up_to, draft.cap, settings) { onChange(draft.copy(cap = it)) }
    val periods =
        listOf(
            "monthly" to stringResource(Res.string.budget_template_period_month),
            "weekly" to stringResource(Res.string.budget_template_period_week),
            "daily" to stringResource(Res.string.budget_template_period_day),
        )
    PillGrid(periods, draft.period, { onChange(draft.copy(period = it)) }, columns = 3)
    if (draft.period == "weekly") {
        DateField(
            stringResource(Res.string.budget_template_weeks_start),
            draft.weekStart.ifBlank { null },
            stringResource(Res.string.budget_template_choose_date),
        ) {
            onChange(draft.copy(weekStart = it.orEmpty()))
        }
    }
    ToggleRow(stringResource(Res.string.budget_template_keep_extra), checked = draft.hold) { onChange(draft.copy(hold = it)) }
}

/** The line the template adds to the category's note, in Actual's syntax, set apart like code. */
@Composable
private fun TemplateLinePreview(line: String?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TandemShapes.medium))
            .background(tandemPalette.raised)
            .border(1.dp, tandemPalette.border, RoundedCornerShape(TandemShapes.medium))
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
    ) {
        Text(stringResource(Res.string.budget_adds_to_note), color = tandemPalette.muted, fontSize = TandemTypography.caption)
        Text(
            line ?: stringResource(Res.string.budget_fill_fields_preview),
            color = if (line == null) tandemPalette.muted else tandemPalette.text,
            fontSize = TandemTypography.compactBody,
            fontFamily = if (line == null) null else FontFamily.Monospace,
        )
    }
}
