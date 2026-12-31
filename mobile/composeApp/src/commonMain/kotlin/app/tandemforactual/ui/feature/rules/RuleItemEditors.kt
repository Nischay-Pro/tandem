@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ACCOUNT_FIELD
import app.tandemforactual.ui.core.HAS_ANY_TAG_OPERATOR
import app.tandemforactual.ui.core.HAS_NONE_OF_TAGS_OPERATOR
import app.tandemforactual.ui.core.HAS_TAGS_OPERATOR
import app.tandemforactual.ui.core.IS_BETWEEN_OPERATOR
import app.tandemforactual.ui.core.MATCHES_OPERATOR
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.ruleOperatorLabel
import app.tandemforactual.ui.core.ui.AmountTextField
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_amount
import app.tandemforactual.ui.generated.resources.rules_action
import app.tandemforactual.ui.generated.resources.rules_action_number
import app.tandemforactual.ui.generated.resources.rules_amount_sign_hint
import app.tandemforactual.ui.generated.resources.rules_choose
import app.tandemforactual.ui.generated.resources.rules_comparison
import app.tandemforactual.ui.generated.resources.rules_condition_number
import app.tandemforactual.ui.generated.resources.rules_field
import app.tandemforactual.ui.generated.resources.rules_from
import app.tandemforactual.ui.generated.resources.rules_not_cleared
import app.tandemforactual.ui.generated.resources.rules_pattern
import app.tandemforactual.ui.generated.resources.rules_remove_action
import app.tandemforactual.ui.generated.resources.rules_remove_condition
import app.tandemforactual.ui.generated.resources.rules_tags
import app.tandemforactual.ui.generated.resources.rules_text
import app.tandemforactual.ui.generated.resources.rules_texts_one_per_line
import app.tandemforactual.ui.generated.resources.rules_to
import app.tandemforactual.ui.generated.resources.sync_field_account
import app.tandemforactual.ui.generated.resources.sync_field_category
import app.tandemforactual.ui.generated.resources.sync_field_date
import app.tandemforactual.ui.generated.resources.sync_field_notes
import app.tandemforactual.ui.generated.resources.sync_field_payee
import app.tandemforactual.ui.generated.resources.sync_value_cleared
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val REMOVE_BUTTON_SIZE = 36

@Composable
private fun RuleItemHeader(
    title: String,
    removable: Boolean,
    removeLabel: String,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = REMOVE_BUTTON_SIZE.dp)
            .padding(start = TandemLayout.listRowHorizontalInset, end = TandemSpacing.small, top = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), color = tandemPalette.muted, fontSize = TandemTypography.caption, fontWeight = FontWeight.SemiBold)
        if (removable) {
            TandemIconButton(
                Lucide.Trash2,
                removeLabel,
                sizeDp = REMOVE_BUTTON_SIZE,
                iconSizeDp = 18,
                tint = tandemPalette.muted,
                onClick = onRemove,
            )
        }
    }
}

@Composable
internal fun RuleConditionEditor(
    number: Int,
    condition: RuleConditionDraft,
    choices: RuleChoices,
    removable: Boolean,
    release: ActualRelease,
    settings: BudgetDisplaySettings?,
    onChange: (RuleConditionDraft) -> Unit,
    onRemove: () -> Unit,
) {
    val keypad = currentNumberKeypad()
    Column {
        RuleItemHeader(
            stringResource(Res.string.rules_condition_number, number),
            removable,
            stringResource(Res.string.rules_remove_condition, number),
        ) {
            keypad.close()
            onRemove()
        }
        RuleChoiceField(
            stringResource(Res.string.rules_field),
            stringResource(condition.field.label),
            RuleConditionField.entries
                .filter { it.offeredOn(release) || it == condition.field }
                .map { it.name to stringResource(it.label) },
            selectedIds = setOf(condition.field.name),
        ) { onChange(condition.withField(RuleConditionField.valueOf(it.first()))) }
        DividerLine()
        RuleChoiceField(
            stringResource(Res.string.rules_comparison),
            ruleOperatorLabel(condition.op).resolve(),
            condition.field.ops(release).map { it to ruleOperatorLabel(it).resolve() },
            selectedIds = setOf(condition.op),
        ) { onChange(condition.withOp(it.first())) }
        when {
            condition.op in BUDGET_OPS -> Unit
            condition.field.usesIds -> RuleConditionIds(condition, choices, onChange)
            else -> RuleConditionValueFields(number, condition, settings, onChange)
        }
    }
}

/** The payee, account, category or account group a condition compares against, or several for "is one of". */
@Composable
private fun RuleConditionIds(
    condition: RuleConditionDraft,
    choices: RuleChoices,
    onChange: (RuleConditionDraft) -> Unit,
) {
    val field = condition.field
    DividerLine()
    val choose = stringResource(Res.string.rules_choose)
    val label =
        condition.ids
            .mapNotNull { choices.name(field.wire, it) }
            .joinToString(", ")
            .ifBlank { choose }
    RuleChoiceField(
        stringResource(field.label),
        label,
        choices.options(field.wire),
        selectedIds = condition.ids.toSet(),
        multiple = condition.op in LIST_OPS,
    ) { onChange(condition.copy(ids = it)) }
}

/** The text or amount a non-id condition compares against. */
@Composable
private fun RuleConditionValueFields(
    number: Int,
    condition: RuleConditionDraft,
    settings: BudgetDisplaySettings?,
    onChange: (RuleConditionDraft) -> Unit,
) {
    val field = condition.field
    Column(
        Modifier.padding(
            start = TandemLayout.listRowHorizontalInset,
            end = TandemLayout.listRowHorizontalInset,
            bottom = TandemSpacing.medium,
        ),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (field.usesAmount) {
            RuleAmountFields(number, condition, settings, onChange)
        } else if (field.usesDate) {
            RuleDateFields(condition, onChange)
        } else {
            TextFieldCard(
                stringResource(ruleTextLabel(condition.op)),
                condition.text,
                { onChange(condition.copy(text = it)) },
                TextFieldOptions(singleLine = condition.op !in LIST_OPS),
            )
        }
    }
}

private fun ruleTextLabel(op: String): StringResource =
    when (op) {
        MATCHES_OPERATOR -> Res.string.rules_pattern
        in LIST_OPS -> Res.string.rules_texts_one_per_line
        HAS_TAGS_OPERATOR, HAS_ANY_TAG_OPERATOR, HAS_NONE_OF_TAGS_OPERATOR -> Res.string.rules_tags
        else -> Res.string.rules_text
    }

/** One date, or a from and to date for "is between". */
@Composable
private fun RuleDateFields(
    condition: RuleConditionDraft,
    onChange: (RuleConditionDraft) -> Unit,
) {
    val choose = stringResource(Res.string.rules_choose)
    if (condition.op == IS_BETWEEN_OPERATOR) {
        DateField(stringResource(Res.string.rules_from), condition.date.ifEmpty { null }, choose) {
            onChange(condition.copy(date = it.orEmpty()))
        }
        DateField(stringResource(Res.string.rules_to), condition.dateTo.ifEmpty { null }, choose) {
            onChange(condition.copy(dateTo = it.orEmpty()))
        }
    } else {
        DateField(stringResource(Res.string.sync_field_date), condition.date.ifEmpty { null }, choose) {
            onChange(condition.copy(date = it.orEmpty()))
        }
    }
}

/** One amount, or a from and to amount for "is between". */
@Composable
private fun RuleAmountFields(
    number: Int,
    condition: RuleConditionDraft,
    settings: BudgetDisplaySettings?,
    onChange: (RuleConditionDraft) -> Unit,
) {
    if (condition.op == IS_BETWEEN_OPERATOR) {
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                AmountTextField(
                    settings,
                    "rule.$number.from",
                    stringResource(Res.string.rules_from),
                    condition.amountText,
                    { onChange(condition.copy(amountText = it)) },
                    negative = true,
                )
            }
            Column(Modifier.weight(1f)) {
                AmountTextField(
                    settings,
                    "rule.$number.to",
                    stringResource(Res.string.rules_to),
                    condition.amountMaxText,
                    { onChange(condition.copy(amountMaxText = it)) },
                    negative = true,
                )
            }
        }
    } else {
        AmountTextField(
            settings,
            "rule.$number.amount",
            stringResource(Res.string.budget_amount),
            condition.amountText,
            { onChange(condition.copy(amountText = it)) },
            negative = true,
        )
    }
    if (condition.field == RuleConditionField.AMOUNT) {
        Text(
            stringResource(Res.string.rules_amount_sign_hint),
            color = tandemPalette.muted,
            fontSize = TandemTypography.caption,
        )
    }
}

@Composable
internal fun RuleActionEditor(
    number: Int,
    action: RuleActionDraft,
    choices: RuleChoices,
    removable: Boolean,
    onChange: (RuleActionDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Column {
        RuleItemHeader(
            stringResource(Res.string.rules_action_number, number),
            removable,
            stringResource(Res.string.rules_remove_action, number),
            onRemove,
        )
        RuleChoiceField(
            stringResource(Res.string.rules_action),
            stringResource(action.kind.label),
            RuleActionKind.entries.map { it.name to stringResource(it.label) },
            selectedIds = setOf(action.kind.name),
        ) {
            val next = RuleActionKind.valueOf(it.first())
            if (next != action.kind) onChange(RuleActionDraft(next))
        }
        RuleActionValue(action, choices, onChange)
    }
}

/** What the action sets: cleared or not, a category, payee or account, or the notes text. */
@Composable
private fun RuleActionValue(
    action: RuleActionDraft,
    choices: RuleChoices,
    onChange: (RuleActionDraft) -> Unit,
) {
    val kind = action.kind
    when {
        kind == RuleActionKind.SET_CLEARED -> {
            Column(
                Modifier.padding(
                    start = TandemLayout.listRowHorizontalInset,
                    end = TandemLayout.listRowHorizontalInset,
                    bottom = TandemSpacing.medium,
                ),
            ) {
                SegmentedSelector(
                    listOf(
                        stringResource(Res.string.sync_value_cleared) to action.cleared,
                        stringResource(Res.string.rules_not_cleared) to !action.cleared,
                    ),
                ) {
                    onChange(action.copy(cleared = it == 0))
                }
            }
        }

        kind.usesId -> {
            DividerLine()
            val field = kind.field!!
            RuleChoiceField(
                stringResource(ruleActionFieldLabel(field)),
                choices.name(field, action.id) ?: stringResource(Res.string.rules_choose),
                choices.options(field),
                selectedIds = setOfNotNull(action.id.takeIf { it.isNotBlank() }),
            ) { onChange(action.copy(id = it.first())) }
        }

        else -> {
            Column(
                Modifier.padding(
                    start = TandemLayout.listRowHorizontalInset,
                    end = TandemLayout.listRowHorizontalInset,
                    bottom = TandemSpacing.medium,
                ),
            ) {
                TextFieldCard(
                    stringResource(Res.string.sync_field_notes),
                    action.text,
                    { onChange(action.copy(text = it)) },
                    TextFieldOptions(singleLine = false),
                )
            }
        }
    }
}

private fun ruleActionFieldLabel(field: String): StringResource =
    when (field) {
        PAYEE_FIELD -> Res.string.sync_field_payee
        ACCOUNT_FIELD -> Res.string.sync_field_account
        else -> Res.string.sync_field_category
    }
