@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProblemField
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.rememberFieldProblem
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_delete
import app.tandemforactual.ui.generated.resources.debt_terms_save
import app.tandemforactual.ui.generated.resources.planning_extra_savings_goal
import app.tandemforactual.ui.generated.resources.planning_keep_private
import app.tandemforactual.ui.generated.resources.planning_keep_private_detail
import app.tandemforactual.ui.generated.resources.savings_goal_date
import app.tandemforactual.ui.generated.resources.savings_goal_delete_confirm
import app.tandemforactual.ui.generated.resources.savings_goal_delete_dismiss
import app.tandemforactual.ui.generated.resources.savings_goal_delete_private
import app.tandemforactual.ui.generated.resources.savings_goal_delete_shared
import app.tandemforactual.ui.generated.resources.savings_goal_delete_title
import app.tandemforactual.ui.generated.resources.savings_goal_error_date
import app.tandemforactual.ui.generated.resources.savings_goal_error_name
import app.tandemforactual.ui.generated.resources.savings_goal_error_target
import app.tandemforactual.ui.generated.resources.savings_goal_name
import app.tandemforactual.ui.generated.resources.savings_goal_name_placeholder
import app.tandemforactual.ui.generated.resources.savings_goal_new
import app.tandemforactual.ui.generated.resources.savings_goal_no_date
import app.tandemforactual.ui.generated.resources.savings_goal_target
import app.tandemforactual.ui.generated.resources.savings_goal_track_category
import app.tandemforactual.ui.generated.resources.sync_value_none
import com.composables.icons.lucide.CircleSlash
import com.composables.icons.lucide.Lucide
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalUuidApi::class)
@Composable
internal fun SavingsGoalSheet(
    goal: SavingsGoal?,
    visible: Boolean,
    month: LiveBudgetMonthSummary?,
    settings: BudgetDisplaySettings?,
    restore: SheetRestore = SheetRestore.None,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (SavingsGoal) -> Unit,
    onDismiss: () -> Unit,
) {
    ProvideNumberKeypad(settings.numberSeparators()) {
        SavingsGoalContent(goal, visible, month, settings, restore, onSave, onDelete, onDismiss)
    }
}

@OptIn(ExperimentalUuidApi::class)
@Composable
private fun SavingsGoalContent(
    goal: SavingsGoal?,
    visible: Boolean,
    month: LiveBudgetMonthSummary?,
    settings: BudgetDisplaySettings?,
    restore: SheetRestore,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (SavingsGoal) -> Unit,
    onDismiss: () -> Unit,
) {
    val keypad = currentNumberKeypad()
    var name by rememberSaveable(goal?.id, restore.count) { mutableStateOf(goal?.name.orEmpty()) }
    val freshTarget = goal?.targetMinor?.let { formatAmount(it, settings) }.orEmpty()
    var target by rememberSaveable(goal?.id, restore.count) { mutableStateOf(freshTarget) }
    var date by rememberSaveable(goal?.id, restore.count) { mutableStateOf(goal?.targetDate.orEmpty()) }
    var categoryId by rememberSaveable(goal?.id, restore.count) { mutableStateOf(goal?.categoryId) }
    var keepPrivate by rememberSaveable(goal?.id, restore.count) { mutableStateOf(goal?.shared != true) }
    var choosingCategory by rememberSaveable { mutableStateOf(false) }
    val problem = rememberFieldProblem(visible)
    val categories = month?.groups.orEmpty().flatMap { it.categories }
    val fields = listOf(name, target, date, categoryId, keepPrivate)
    val close = rememberFormDiscardGuard(restore.count, fields, saved = true, onDiscard = onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = {
                val title = if (goal == null) Res.string.savings_goal_new else Res.string.planning_extra_savings_goal
                TandemModalHeader(stringResource(title), onClose = close)
            },
            actions = {
                NumberKeypadSlot()
                SavingsGoalActions(goal, restore.recordsRead || goal == null, onDelete) {
                    if (!keypad.commit()) return@SavingsGoalActions
                    val amount = parseAmountMinorUnits(target, settings)
                    val refused = savingsGoalProblem(name, amount, date)
                    problem.settle(refused, refused?.let(::goalProblemField))
                    if (refused == null && amount != null) {
                        val form = SavingsGoalForm(name, date, categoryId, keepPrivate)
                        onSave(form.toGoal(goal?.id ?: Uuid.random().toString(), amount, settings?.currencyCode.orEmpty()))
                    }
                }
            },
        ) {
            ChangedElsewhereNotice(restore)
            SavingsGoalFields(problem, name, target, date, settings, { name = it }, { target = it }) { date = it }
            SavingsGoalOptions(categories.firstOrNull { it.id == categoryId }?.name, keepPrivate, { keepPrivate = it }) {
                choosingCategory = true
            }
        }
    }
    CategoryChoiceDialog(choosingCategory, categories, onDismiss = { choosingCategory = false }) {
        categoryId = it
        choosingCategory = false
    }
}

@Composable
private fun SavingsGoalFields(
    problem: FieldProblem,
    name: String,
    target: String,
    date: String,
    settings: BudgetDisplaySettings?,
    onName: (String) -> Unit,
    onTarget: (String) -> Unit,
    onDate: (String) -> Unit,
) {
    ProblemField(problem, GOAL_NAME) { edited ->
        TextFieldCard(
            stringResource(Res.string.savings_goal_name),
            name,
            {
                edited()
                onName(it.take(MAX_GOAL_NAME_LENGTH))
            },
            TextFieldOptions(placeholder = stringResource(Res.string.savings_goal_name_placeholder)),
        )
    }
    ProblemField(problem, GOAL_TARGET) { edited ->
        SavingsGoalTargetField(target, settings) {
            edited()
            onTarget(it)
        }
    }
    ProblemField(problem, GOAL_DATE) { edited ->
        DateField(
            stringResource(Res.string.savings_goal_date),
            date.ifBlank { null },
            stringResource(Res.string.savings_goal_no_date),
        ) {
            edited()
            onDate(it.orEmpty())
        }
    }
}

@Composable
private fun SavingsGoalOptions(
    categoryName: String?,
    keepPrivate: Boolean,
    onKeepPrivateChange: (Boolean) -> Unit,
    onChooseCategory: () -> Unit,
) {
    ListRow(
        stringResource(Res.string.savings_goal_track_category),
        categoryName ?: stringResource(Res.string.sync_value_none),
        onClick = onChooseCategory,
        leading = RowLeading.Icon(ConceptIcons.category),
    )
    ToggleRow(
        stringResource(Res.string.planning_keep_private),
        stringResource(Res.string.planning_keep_private_detail),
        keepPrivate,
        onChange = onKeepPrivateChange,
    )
}

@Composable
private fun SavingsGoalActions(
    goal: SavingsGoal?,
    loaded: Boolean,
    onDelete: (SavingsGoal) -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (goal != null) SavingsGoalDeleteButton(goal, Modifier.weight(1f)) { onDelete(goal) }
        TandemActionButton(
            stringResource(Res.string.debt_terms_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = loaded,
            onClick = onSave,
        )
    }
}

@Composable
private fun SavingsGoalTargetField(
    target: String,
    settings: BudgetDisplaySettings?,
    onChange: (String) -> Unit,
) {
    AmountTextField(settings, "goal.target", stringResource(Res.string.savings_goal_target), target, onChange)
}

private class SavingsGoalForm(
    val name: String,
    val date: String,
    val categoryId: String?,
    val keepPrivate: Boolean,
)

private fun SavingsGoalForm.toGoal(
    id: String,
    amount: Long,
    currency: String,
) = SavingsGoal(
    id = id,
    name = name.trim(),
    targetMinor = amount,
    currency = currency,
    targetDate = date.ifBlank { null },
    categoryId = categoryId,
    shared = !keepPrivate,
)

private const val MAX_GOAL_NAME_LENGTH = 60

/** The first thing to fix before a goal can be saved, or null. */
private const val GOAL_NAME = "goal.name"
private const val GOAL_TARGET = "goal.target"
private const val GOAL_DATE = "goal.date"

internal fun goalProblemField(problem: StringResource): String =
    when (problem) {
        Res.string.savings_goal_error_name -> GOAL_NAME
        Res.string.savings_goal_error_target -> GOAL_TARGET
        else -> GOAL_DATE
    }

private fun savingsGoalProblem(
    name: String,
    amount: Long?,
    date: String,
): StringResource? =
    when {
        name.isBlank() -> Res.string.savings_goal_error_name
        amount == null || amount <= 0 -> Res.string.savings_goal_error_target
        date.isNotBlank() && !Regex("""^\d{4}-\d{2}-\d{2}$""").matches(date) -> Res.string.savings_goal_error_date
        else -> null
    }

/** Deletes a goal once the person confirms, saying whether partners lose it too. */
@Composable
private fun SavingsGoalDeleteButton(
    goal: SavingsGoal,
    modifier: Modifier,
    onDelete: () -> Unit,
) {
    val message = if (goal.shared) Res.string.savings_goal_delete_shared else Res.string.savings_goal_delete_private
    ConfirmedDestructiveButton(
        stringResource(Res.string.budget_delete),
        DestructiveConfirmation(
            stringResource(Res.string.savings_goal_delete_title),
            stringResource(message),
            stringResource(Res.string.savings_goal_delete_confirm),
            stringResource(Res.string.savings_goal_delete_dismiss),
        ),
        modifier,
        onConfirm = onDelete,
    )
}

/** Picks a budget category, or none. */
@Composable
internal fun CategoryChoiceDialog(
    visible: Boolean,
    categories: List<LiveCategorySummary>,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    TandemChoiceDialog(visible, onDismissRequest = onDismiss) {
        SurfaceCard(Modifier.padding(horizontal = TandemSpacing.large).widthIn(max = 400.dp).fillMaxWidth()) {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                ListRow(
                    stringResource(Res.string.sync_value_none),
                    leading = RowLeading.Icon(Lucide.CircleSlash),
                    onClick = { onPick(null) },
                )
                categories.forEach { category ->
                    DividerLine()
                    ListRow(
                        category.name,
                        leading = RowLeading.Category(category.id, category.name),
                        options = ListRowOptions(readable = true),
                        onClick = { onPick(category.id) },
                    )
                }
            }
        }
    }
}
