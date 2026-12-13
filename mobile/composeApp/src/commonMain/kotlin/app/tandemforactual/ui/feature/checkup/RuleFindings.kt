@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.checkup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.actual.RuleFindingKind
import app.tandemforactual.data.actual.RuleSeverity
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.RuleText
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.ruleFieldNoun
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.checkup_ignore
import app.tandemforactual.ui.generated.resources.checkup_rule_always_overridden
import app.tandemforactual.ui.generated.resources.checkup_rule_broad_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_changes_nothing
import app.tandemforactual.ui.generated.resources.checkup_rule_contradictory_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_could_be_one
import app.tandemforactual.ui.generated.resources.checkup_rule_deletes_copy
import app.tandemforactual.ui.generated.resources.checkup_rule_deletes_others
import app.tandemforactual.ui.generated.resources.checkup_rule_does_nothing
import app.tandemforactual.ui.generated.resources.checkup_rule_duplicate
import app.tandemforactual.ui.generated.resources.checkup_rule_duplicate_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_first
import app.tandemforactual.ui.generated.resources.checkup_rule_identical
import app.tandemforactual.ui.generated.resources.checkup_rule_keep_one
import app.tandemforactual.ui.generated.resources.checkup_rule_matches_most
import app.tandemforactual.ui.generated.resources.checkup_rule_merge
import app.tandemforactual.ui.generated.resources.checkup_rule_merge_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_missing
import app.tandemforactual.ui.generated.resources.checkup_rule_missing_action
import app.tandemforactual.ui.generated.resources.checkup_rule_missing_condition
import app.tandemforactual.ui.generated.resources.checkup_rule_near_duplicate_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_needs_fixing
import app.tandemforactual.ui.generated.resources.checkup_rule_never_runs
import app.tandemforactual.ui.generated.resources.checkup_rule_no_actions_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_no_conditions_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_no_op_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_number
import app.tandemforactual.ui.generated.resources.checkup_rule_points_to_deleted
import app.tandemforactual.ui.generated.resources.checkup_rule_shadowed_detail
import app.tandemforactual.ui.generated.resources.checkup_rule_step_changes_nothing
import app.tandemforactual.ui.generated.resources.checkup_rule_stop_listing
import app.tandemforactual.ui.generated.resources.checkup_rule_suggestion
import app.tandemforactual.ui.generated.resources.checkup_rule_summary
import app.tandemforactual.ui.generated.resources.checkup_rule_worth_a_look
import app.tandemforactual.ui.generated.resources.checkup_rules_may_not_do_what_you_meant
import app.tandemforactual.ui.generated.resources.checkup_rules_to_check
import app.tandemforactual.ui.generated.resources.checkup_rules_wont_work
import app.tandemforactual.ui.generated.resources.session_list_and
import app.tandemforactual.ui.generated.resources.session_list_comma
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.GitMerge
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.TriangleAlert
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private fun RuleSeverity.icon(): ImageVector =
    when (this) {
        RuleSeverity.PROBLEM -> Lucide.CircleAlert
        RuleSeverity.WARNING -> Lucide.TriangleAlert
        RuleSeverity.SUGGESTION -> Lucide.Info
    }

private fun RuleSeverity.label(): StringResource =
    when (this) {
        RuleSeverity.PROBLEM -> Res.string.checkup_rule_needs_fixing
        RuleSeverity.WARNING -> Res.string.checkup_rule_worth_a_look
        RuleSeverity.SUGGESTION -> Res.string.checkup_rule_suggestion
    }

@Composable
private fun RuleSeverity.color(): Color =
    when (this) {
        RuleSeverity.PROBLEM -> tandemPalette.negative
        RuleSeverity.WARNING -> tandemPalette.warning
        RuleSeverity.SUGGESTION -> tandemPalette.accent
    }

private fun fieldList(fields: List<String>): UiText {
    val names = fields.map(::ruleFieldNoun)
    if (names.size < 2) return names.firstOrNull() ?: "".asUiText()
    val leading = names.dropLast(1).reduce { joined, next -> uiText(Res.string.session_list_comma, joined, next) }
    return uiText(Res.string.session_list_and, leading, names.last())
}

internal fun RuleFinding.title(): UiText =
    when (kind) {
        RuleFindingKind.MISSING_REFERENCE -> {
            uiText(Res.string.checkup_rule_points_to_deleted)
        }

        RuleFindingKind.CONTRADICTORY, RuleFindingKind.NO_CONDITIONS -> {
            uiText(Res.string.checkup_rule_never_runs)
        }

        RuleFindingKind.NO_ACTIONS -> {
            uiText(Res.string.checkup_rule_does_nothing)
        }

        RuleFindingKind.NO_OP_ACTIONS -> {
            val warning = severity == RuleSeverity.WARNING
            uiText(if (warning) Res.string.checkup_rule_changes_nothing else Res.string.checkup_rule_step_changes_nothing)
        }

        RuleFindingKind.SHADOWED -> {
            uiText(Res.string.checkup_rule_always_overridden)
        }

        RuleFindingKind.DUPLICATE -> {
            if (related.size == 1) {
                uiText(Res.string.checkup_rule_duplicate)
            } else {
                pluralUiText(Res.plurals.checkup_rule_identical, related.size + 1, related.size + 1)
            }
        }

        RuleFindingKind.NEAR_DUPLICATE -> {
            uiText(Res.string.checkup_rule_could_be_one)
        }

        RuleFindingKind.BROAD -> {
            uiText(Res.string.checkup_rule_matches_most)
        }
    }

internal fun RuleFinding.explanation(): UiText =
    when (kind) {
        RuleFindingKind.MISSING_REFERENCE -> {
            if (severity == RuleSeverity.PROBLEM) {
                uiText(Res.string.checkup_rule_missing_action, fieldList(fields))
            } else {
                uiText(Res.string.checkup_rule_missing_condition, fieldList(fields))
            }
        }

        RuleFindingKind.CONTRADICTORY -> {
            uiText(Res.string.checkup_rule_contradictory_detail)
        }

        RuleFindingKind.NO_CONDITIONS -> {
            uiText(Res.string.checkup_rule_no_conditions_detail)
        }

        RuleFindingKind.NO_ACTIONS -> {
            uiText(Res.string.checkup_rule_no_actions_detail)
        }

        RuleFindingKind.NO_OP_ACTIONS -> {
            uiText(Res.string.checkup_rule_no_op_detail, fieldList(fields))
        }

        RuleFindingKind.SHADOWED -> {
            uiText(Res.string.checkup_rule_shadowed_detail, fieldList(fields))
        }

        RuleFindingKind.DUPLICATE -> {
            uiText(Res.string.checkup_rule_duplicate_detail)
        }

        RuleFindingKind.NEAR_DUPLICATE -> {
            uiText(Res.string.checkup_rule_near_duplicate_detail, fieldList(fields))
        }

        RuleFindingKind.BROAD -> {
            pluralUiText(Res.plurals.checkup_rule_broad_detail, checked, matched, checked, matched * PERCENT / checked.coerceAtLeast(1))
        }
    }

/** What merging a duplicate group does, or null when the finding has nothing to merge. */
internal fun RuleFinding.mergeLabel(): Pair<UiText, UiText>? =
    when (kind) {
        RuleFindingKind.DUPLICATE -> {
            uiText(Res.string.checkup_rule_keep_one) to
                if (related.size == 1) {
                    uiText(Res.string.checkup_rule_deletes_copy)
                } else {
                    pluralUiText(Res.plurals.checkup_rule_deletes_others, related.size, related.size)
                }
        }

        RuleFindingKind.NEAR_DUPLICATE -> {
            uiText(Res.string.checkup_rule_merge) to pluralUiText(Res.plurals.checkup_rule_merge_detail, related.size, related.size)
        }

        else -> {
            null
        }
    }

/** The rule checks, worst first, opening like the other checks to list them; each opens its explanation. */
@Composable
internal fun RuleFindingsSection(
    findings: List<RuleFinding>,
    rules: Map<String, RuleText>,
    open: Boolean,
    onToggle: () -> Unit,
    onOpen: (RuleFinding) -> Unit,
) {
    val problems = findings.count { it.severity == RuleSeverity.PROBLEM }
    SectionCard(
        pluralStringResource(Res.plurals.checkup_rules_to_check, findings.size, findings.size),
        if (problems > 0) {
            pluralStringResource(Res.plurals.checkup_rules_wont_work, problems, problems)
        } else {
            stringResource(Res.string.checkup_rules_may_not_do_what_you_meant)
        },
        onClick = onToggle,
        actionContent = { CheckupRevealToggle(open, "rules") },
    ) {
        val missingRule = stringResource(Res.string.checkup_rule_missing)
        AnimatedReveal(visible = open) {
            Column {
                findings.forEachIndexed { index, finding ->
                    if (index > 0) DividerLine()
                    val rule = rules[finding.ruleId]
                    val summary =
                        rule?.let { stringResource(Res.string.checkup_rule_summary, it.conditions.resolve(), it.actions.resolve()) }
                    ListRow(
                        finding.title().resolve(),
                        summary ?: missingRule,
                        stringResource(finding.severity.label()),
                        leading = RowLeading.Icon(finding.severity.icon()),
                        options = ListRowOptions(trailingColor = finding.severity.color()),
                        onClick = { onOpen(finding) },
                    )
                }
            }
        }
    }
}

/** One finding: why it matters, the rules as the rule editor lists them, and what to do about it. */
@Composable
internal fun RuleFindingDialog(
    finding: RuleFinding?,
    rules: Map<String, RuleText>,
    canEdit: Boolean,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit,
    onMerge: (RuleFinding) -> Unit,
    onIgnore: (RuleFinding) -> Unit,
) {
    var confirmingMerge by remember(finding) { mutableStateOf(false) }
    TandemChoiceDialog(visible = finding != null && !confirmingMerge, onDismissRequest = onDismiss) {
        val shown = finding ?: return@TandemChoiceDialog
        SheetCard(
            maxWidth = 520.dp,
            spacing = TandemSpacing.small,
            header = { TandemModalHeader(shown.title().resolve(), onClose = onDismiss, leadingIcon = shown.severity.icon()) },
        ) {
            SeverityLabel(shown.severity)
            Text(shown.explanation().resolve(), color = tandemPalette.text, fontSize = TandemTypography.compactBody)
            (listOf(shown.ruleId) + shown.related).forEachIndexed { index, id ->
                val label =
                    when {
                        shown.related.isEmpty() -> null
                        index == 0 -> stringResource(Res.string.checkup_rule_first)
                        else -> stringResource(Res.string.checkup_rule_number, index + 1)
                    }
                RuleCard(rules[id], label = label) {
                    onEdit(id)
                }
            }
            shown.mergeLabel()?.takeIf { canEdit && rules.keys.containsAll(listOf(shown.ruleId) + shown.related) }?.let { (title, detail) ->
                ListRow(
                    title.resolve(),
                    detail.resolve(),
                    leading = RowLeading.Icon(Lucide.GitMerge),
                    options = ListRowOptions(showChevron = false),
                    onClick = { confirmingMerge = true },
                )
            }
            ListRow(
                stringResource(Res.string.checkup_ignore),
                stringResource(Res.string.checkup_rule_stop_listing),
                leading = RowLeading.Icon(Lucide.EyeOff),
                options = ListRowOptions(showChevron = false),
                onClick = { onIgnore(shown) },
            )
        }
    }
    if (confirmingMerge && finding != null) {
        finding.mergeLabel()?.let { (title, detail) ->
            DestructiveConfirmationDialog(
                title = title.resolve(),
                message = detail.resolve(),
                confirmLabel = title.resolve(),
                dismissLabel = stringResource(Res.string.accounts_cancel),
                onDismissRequest = { confirmingMerge = false },
            ) {
                if (confirmingMerge) {
                    confirmingMerge = false
                    onMerge(finding)
                }
            }
        }
    }
}

@Composable
private fun SeverityLabel(severity: RuleSeverity) {
    val color = severity.color()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Icon(severity.icon(), contentDescription = null, Modifier.size(TandemIconSize.small), tint = color)
        Text(stringResource(severity.label()), color = color, fontSize = TandemTypography.caption, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RuleCard(
    rule: RuleText?,
    label: String?,
    onEdit: () -> Unit,
) {
    val palette = tandemPalette
    SurfaceCard {
        ListRow(
            rule?.conditions?.resolve() ?: stringResource(Res.string.checkup_rule_missing),
            rule?.actions?.resolve(),
            listOfNotNull(label, rule?.stage?.resolve()).joinToString(" · ").ifBlank { null },
            leading = RowLeading.Icon(Lucide.Pencil),
            options = ListRowOptions(trailingColor = palette.muted, dense = true),
            onClick = if (rule != null) onEdit else null,
        )
    }
}
