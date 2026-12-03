@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.noteWithTemplateLine
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.setBudgetCategoryNote
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.budget.GoalTemplateDraft
import app.tandemforactual.ui.feature.budget.GoalTemplateKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_adds_to_note
import app.tandemforactual.ui.generated.resources.budget_fill_fields_preview
import app.tandemforactual.ui.generated.resources.budget_no_named_schedules
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
    var draft by remember(visible, category.id) { mutableStateOf(GoalTemplateDraft()) }
    val line = draft.line()
    val busy = mobileSession.isPerformingBudgetAction
    val close = rememberDiscardChangesGuard(draft != GoalTemplateDraft(), onClose)
    TandemTaskSheet(visible = visible, onDismissRequest = { if (!busy) close() }, onDismissed = {}) {
        SheetCard(
            modifier = Modifier.heightIn(max = 720.dp),
            maxWidth = 560.dp,
            header = { BudgetSheetTitle(Lucide.Wand, "Add template", mobileSession, close) },
            actions = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                    TandemActionButton("Cancel", TandemActionButtonTone.NEUTRAL, Modifier.weight(1f), enabled = !busy) { close() }
                    TandemActionButton(
                        "Add",
                        TandemActionButtonTone.PRIMARY,
                        Modifier.weight(1f),
                        icon = Lucide.Check,
                        enabled = line != null && !state.readOnlyMode && !busy,
                    ) {
                        val added = line ?: return@TandemActionButton
                        scope.launch {
                            val saved =
                                mobileSession.budgetEdits.setBudgetCategoryNote(
                                    state.selectedBudgetId,
                                    category.id,
                                    noteWithTemplateLine(note, added),
                                    state.encryptedPassword.takeIf { it.isNotBlank() },
                                )
                            if (saved) onClose()
                        }
                    }
                }
            },
        ) {
            Text(category.name, color = tandemPalette.muted, fontSize = TandemTypography.caption)
            PillGrid(GoalTemplateKind.entries.map { it to it.label }, draft.kind, { draft = draft.copy(kind = it) }, columns = 2)
            GoalTemplateFields(draft, mobileSession) { draft = it }
            TemplateLinePreview(line)
            budgetActionFeedbackMessage(mobileSession)
        }
    }
}

@Composable
private fun GoalTemplateFields(
    draft: GoalTemplateDraft,
    mobileSession: TandemMobileSession,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    val decimal = mobileSession.budgetDisplaySettings.amountOptions()
    when (draft.kind) {
        GoalTemplateKind.FIXED -> {
            TextFieldCard("Each month", draft.amount, { onChange(draft.copy(amount = it)) }, decimal)
            TextFieldCard("Up to (optional)", draft.cap, { onChange(draft.copy(cap = it)) }, decimal)
        }

        GoalTemplateKind.BY_DATE -> {
            TextFieldCard("Target", draft.amount, { onChange(draft.copy(amount = it)) }, decimal)
            TextFieldCard(
                "By month",
                draft.month,
                { onChange(draft.copy(month = it.take(7))) },
                TextFieldOptions(placeholder = "2027-06", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)),
            )
            ToggleRow("Repeat every year", checked = draft.repeatYearly) { onChange(draft.copy(repeatYearly = it)) }
        }

        GoalTemplateKind.PERCENT -> {
            PercentFields(draft, mobileSession, onChange)
        }

        GoalTemplateKind.AVERAGE -> {
            PillGrid(listOf(3, 6, 12).map { it to "$it months" }, draft.months, { onChange(draft.copy(months = it)) }, columns = 3)
            TextFieldCard(
                "Adjust by % (optional)",
                draft.adjustPercent,
                { onChange(draft.copy(adjustPercent = it)) },
                decimalTemplateFieldOptions("10 or -5"),
            )
        }

        GoalTemplateKind.SCHEDULE -> {
            val names =
                mobileSession.scheduleRecords
                    .mapNotNull { it.recordName() }
                    .distinct()
                    .sorted()
            if (names.isEmpty()) {
                Text(stringResource(Res.string.budget_no_named_schedules), color = tandemPalette.muted, fontSize = TandemTypography.body)
            }
            if (names.isNotEmpty()) PillGrid(names.map { it to it }, draft.schedule, { onChange(draft.copy(schedule = it)) }, columns = 2)
            ToggleRow("Budget the full amount when it’s due", checked = draft.full) { onChange(draft.copy(full = it)) }
        }

        GoalTemplateKind.CAP -> {
            CapFields(draft, decimal, onChange)
        }

        GoalTemplateKind.REMAINDER -> {
            TextFieldCard("Weight", draft.weight, { onChange(draft.copy(weight = it)) }, numberTemplateFieldOptions("1"))
        }

        GoalTemplateKind.GOAL -> {
            TextFieldCard("Balance to reach", draft.amount, { onChange(draft.copy(amount = it)) }, decimal)
        }
    }
    if (draft.kind != GoalTemplateKind.REMAINDER && draft.kind != GoalTemplateKind.GOAL) {
        TextFieldCard(
            "Priority (optional)",
            draft.priority,
            { onChange(draft.copy(priority = it)) },
            numberTemplateFieldOptions("Lower numbers are funded first"),
        )
    }
}

@Composable
private fun PercentFields(
    draft: GoalTemplateDraft,
    mobileSession: TandemMobileSession,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    val incomes =
        mobileSession.categoryRecords
            .filter { (it.recordBody()?.get("is_income") as? JsonPrimitive)?.booleanOrNull == true }
            .mapNotNull { it.recordName() }
    TextFieldCard("Percent", draft.percent, { onChange(draft.copy(percent = it)) }, decimalTemplateFieldOptions("10"))
    val sources = listOf("all income" to "All income") + incomes.map { it to it } + listOf("available funds" to "Available funds")
    PillGrid(sources, draft.source, { onChange(draft.copy(source = it)) }, columns = 2)
    ToggleRow("Use last month’s income", checked = draft.previous) { onChange(draft.copy(previous = it)) }
}

@Composable
private fun CapFields(
    draft: GoalTemplateDraft,
    money: TextFieldOptions,
    onChange: (GoalTemplateDraft) -> Unit,
) {
    TextFieldCard("Up to", draft.cap, { onChange(draft.copy(cap = it)) }, money)
    PillGrid(listOf("monthly" to "Month", "weekly" to "Week", "daily" to "Day"), draft.period, {
        onChange(draft.copy(period = it))
    }, columns = 3)
    if (draft.period == "weekly") {
        DateField("Weeks start on", draft.weekStart.ifBlank { null }, "Choose date") {
            onChange(draft.copy(weekStart = it.orEmpty()))
        }
    }
    ToggleRow("Keep any extra above the cap", checked = draft.hold) { onChange(draft.copy(hold = it)) }
}

private fun decimalTemplateFieldOptions(placeholder: String = "0") =
    TextFieldOptions(placeholder = placeholder, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

private fun numberTemplateFieldOptions(placeholder: String) =
    TextFieldOptions(placeholder = placeholder, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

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
