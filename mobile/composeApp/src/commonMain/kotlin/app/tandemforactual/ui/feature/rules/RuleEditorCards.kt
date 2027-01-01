@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.rules
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_add_action
import app.tandemforactual.ui.generated.resources.rules_add_condition
import app.tandemforactual.ui.generated.resources.rules_all_match
import app.tandemforactual.ui.generated.resources.rules_all_match_detail
import app.tandemforactual.ui.generated.resources.rules_any_match
import app.tandemforactual.ui.generated.resources.rules_any_match_detail
import app.tandemforactual.ui.generated.resources.rules_if
import app.tandemforactual.ui.generated.resources.rules_run_order
import app.tandemforactual.ui.generated.resources.rules_then
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Chooses whether the rule runs before, with or after the default rules. */
@Composable
internal fun RuleStageCard(
    draft: RuleDraft,
    onDraftChange: (RuleDraft) -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_run_order)) {
        Column(
            Modifier.padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            SegmentedSelector(RuleStage.entries.map { stringResource(it.label) to (it == draft.stage) }) {
                onDraftChange(draft.copy(stage = RuleStage.entries[it]))
            }
            Text(stringResource(draft.stage.detail), color = tandemPalette.muted, fontSize = TandemTypography.caption)
        }
    }
}

/** The rule's conditions and whether all or any of them must match. */
@Composable
internal fun RuleConditionsCard(
    draft: RuleDraft,
    choices: RuleChoices,
    release: ActualRelease,
    settings: BudgetDisplaySettings?,
    onDraftChange: (RuleDraft) -> Unit,
    onEdited: () -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_if)) {
        Column(
            Modifier.padding(horizontal = TandemLayout.listRowHorizontalInset, vertical = TandemSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            SegmentedSelector(
                listOf(
                    stringResource(Res.string.rules_all_match) to draft.matchAll,
                    stringResource(Res.string.rules_any_match) to !draft.matchAll,
                ),
            ) {
                onDraftChange(draft.copy(matchAll = it == 0))
            }
            Text(
                stringResource(if (draft.matchAll) Res.string.rules_all_match_detail else Res.string.rules_any_match_detail),
                color = tandemPalette.muted,
                fontSize = TandemTypography.caption,
            )
        }
        Column {
            draft.conditions.forEachIndexed { index, condition ->
                DividerLine()
                RuleConditionEditor(
                    number = index + 1,
                    condition = condition,
                    choices = choices,
                    removable = draft.conditions.size > 1,
                    release = release,
                    settings = settings,
                    onChange = { next ->
                        onDraftChange(draft.copy(conditions = draft.conditions.toMutableList().also { it[index] = next }))
                        onEdited()
                    },
                    onRemove = { onDraftChange(draft.copy(conditions = draft.conditions.filterIndexed { i, _ -> i != index })) },
                )
            }
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.rules_add_condition),
            leading = RowLeading.Icon(Lucide.Plus),
            options = ListRowOptions(dense = true),
            onClick = { onDraftChange(draft.copy(conditions = draft.conditions + RuleConditionDraft())) },
        )
    }
}

/** The actions the rule applies to matching transactions. */
@Composable
internal fun RuleActionsCard(
    draft: RuleDraft,
    choices: RuleChoices,
    onDraftChange: (RuleDraft) -> Unit,
    onEdited: () -> Unit,
) {
    SectionCard(stringResource(Res.string.rules_then)) {
        Column {
            draft.actions.forEachIndexed { index, action ->
                if (index > 0) DividerLine()
                RuleActionEditor(
                    number = index + 1,
                    action = action,
                    choices = choices,
                    removable = draft.actions.size > 1,
                    onChange = { next ->
                        onDraftChange(draft.copy(actions = draft.actions.toMutableList().also { it[index] = next }))
                        onEdited()
                    },
                    onRemove = { onDraftChange(draft.copy(actions = draft.actions.filterIndexed { i, _ -> i != index })) },
                )
            }
        }
        DividerLine()
        ListRow(
            stringResource(Res.string.rules_add_action),
            leading = RowLeading.Icon(Lucide.Plus),
            options = ListRowOptions(dense = true),
            onClick = {
                val unused = RuleActionKind.entries.firstOrNull { kind -> draft.actions.none { it.kind == kind } }
                onDraftChange(draft.copy(actions = draft.actions + RuleActionDraft(unused ?: RuleActionKind.APPEND_NOTES)))
            },
        )
    }
}
